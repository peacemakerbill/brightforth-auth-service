package com.brightforth.auth.storage;

import jakarta.annotation.PostConstruct;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Where this service keeps files, and the only class that touches them on disk.
 *
 * Where files go is the .env values until an administrator saves something from the dashboard, and from then on the saved
 * value, until it is reset. Folders can only be chosen inside STORAGE_ALLOWED_ROOTS, and every change is tried before it is
 * saved: the folder is created, written to and, for a network share, checked to be really mounted. Folders used before a
 * change are remembered, so files saved earlier are still found.
 *
 * Rules for files: names are made by this class and never from user input, every path is resolved against the storage
 * folder and refused if it escapes it, and a write goes to a temporary file that is renamed into place, so a reader never
 * sees half a file. In NETWORK mode with require-mount nothing is written unless the share is really mounted, otherwise a
 * dropped share would quietly fill the local disk under the empty mount folder.
 */
@Service
public class Storage {

    /** Where the saved settings live. A class of its own so the rules here can be tested without a database. */
    public interface Store {
        StorageSettings load();

        void save(StorageSettings settings);
    }

    private static final Logger log = LoggerFactory.getLogger(Storage.class);
    private static final long CACHE_MILLIS = 5_000;
    private static final long MOUNT_CACHE_MILLIS = 10_000;
    private static final int MAX_PREVIOUS_FOLDERS = 20;
    private static final int HEAD_BYTES = 16;
    private static final Pattern DIR = Pattern.compile("^[a-z0-9_-]{1,32}(/[a-z0-9_-]{1,32}){0,3}$");
    private static final Pattern NAME = Pattern.compile("^[A-Za-z0-9_.-]{1,96}$");

    private final StorageProperties props;
    private final Store store;

    private volatile StorageSettings cached;
    private volatile long cachedAt;
    private volatile Path mountChecked;
    private volatile long mountCheckedAt;
    private volatile boolean mountOk;

    @Autowired
    public Storage(MongoTemplate mongo, StorageProperties props) {
        this(props, new Store() {
            @Override
            public StorageSettings load() {
                StorageSettings s = mongo.findById(StorageSettings.ID, StorageSettings.class);
                return s == null ? new StorageSettings() : s;
            }

            @Override
            public void save(StorageSettings settings) {
                mongo.save(settings);
            }
        });
    }

    Storage(StorageProperties props, Store store) {
        this.props = props;
        this.store = store;
    }

    /** Makes the folder in use ready when the service starts. A folder that cannot be used is reported, and uploads then say so. */
    @PostConstruct
    void init() {
        try {
            StorageLocation now = location();
            if (now.mustBeMounted() && !MountCheck.isOnNetworkShare(now.mountPath())) {
                log.warn("File storage: {} is not on a mounted {} share, so uploads are refused until it is mounted",
                        now.mountPath(), props.getNetwork().getProtocol());
                return;
            }
            Files.createDirectories(now.base());
            log.info("File storage ready: mode={} dir={} source={}", now.mode(), now.base(), now.fromDashboard() ? "dashboard" : ".env");
        } catch (IOException | RuntimeException e) {
            log.warn("File storage is not usable yet: {}", e.getMessage());
        }
    }

    // ================================================================ what applies now

    private StorageSettings settings() {
        long now = System.currentTimeMillis();
        StorageSettings s = cached;
        if (s != null && now - cachedAt < CACHE_MILLIS) return s;
        s = store.load();
        cached = s;
        cachedAt = now;
        return s;
    }

    private void forget() {
        cached = null;
        cachedAt = 0;
    }

    /** The folders the administrators may choose from. .env lists them, and by default they are the .env folders themselves. */
    public List<Path> allowedRoots() {
        List<Path> roots = StoragePaths.parseRoots(props.getAllowedRoots());
        if (!roots.isEmpty()) return roots;
        List<Path> fallback = new ArrayList<>();
        addIfPresent(fallback, props.getRoot());
        addIfPresent(fallback, props.getNetwork().getMountPath());
        return fallback;
    }

    private static void addIfPresent(List<Path> out, String value) {
        if (value == null || value.isBlank()) return;
        Path p = Paths.get(StoragePaths.fromEnvironment(value)).toAbsolutePath().normalize();
        if (!out.contains(p)) out.add(p);
    }

    /** The storage that the .env values describe. */
    public StorageLocation environment() {
        StorageLocation.Mode mode;
        try {
            mode = StorageLocation.Mode.parse(props.getMode());
        } catch (IllegalArgumentException e) {
            log.warn("STORAGE_MODE is not LOCAL or NETWORK, so LOCAL is used");
            mode = StorageLocation.Mode.LOCAL;
        }
        StorageProperties.Network n = props.getNetwork();
        return build(mode, StoragePaths.fromEnvironment(props.getRoot()), StoragePaths.fromEnvironment(n.getMountPath()),
                n.getDirectory(), n.isRequireMount(), false, false);
    }

    /**
     * The storage in use now: what an administrator saved, or the .env values. A saved folder that is no longer inside the
     * allowed roots (because .env changed) is ignored with a warning instead of being used.
     */
    public StorageLocation location() {
        StorageSettings.Saved saved = settings().saved;
        if (saved == null) return environment();
        try {
            return build(StorageLocation.Mode.parse(saved.mode), saved.root, saved.networkMountPath, saved.networkDirectory,
                    saved.networkRequireMount, true, true);
        } catch (IllegalArgumentException | IllegalStateException e) {
            log.warn("Ignoring the storage folder saved from the dashboard: {}", e.getMessage());
            return environment();
        }
    }

    /** Folders that held files before they were moved, and the .env folder. They are searched when a file is not in the current one. */
    List<Path> fallbackBases(Path current) {
        List<Path> out = new ArrayList<>();
        for (String s : settings().previousBases) {
            try {
                Path p = StoragePaths.absolute(s, "A saved folder");
                if (!p.equals(current) && !out.contains(p)) out.add(p);
            } catch (IllegalArgumentException ignored) {
                // a damaged entry is skipped
            }
        }
        try {
            Path env = environment().base();
            if (!env.equals(current) && !out.contains(env)) out.add(env);
        } catch (IllegalStateException | IllegalArgumentException ignored) {
            // .env describes nothing usable
        }
        return out;
    }

    /** Works out the folder for a set of values and checks the rules (allowed roots, folder names). Writes nothing. */
    private StorageLocation build(StorageLocation.Mode mode, String root, String mountPath, String directory, boolean requireMount,
                                  boolean fromDashboard, boolean enforceAllowedRoots) {
        List<Path> roots = allowedRoots();
        if (mode == StorageLocation.Mode.NETWORK) {
            if (mountPath == null || mountPath.isBlank()) throw new IllegalStateException("NETWORK storage needs the mount path of the share");
            Path mount = StoragePaths.absolute(mountPath, "The mount path");
            if (enforceAllowedRoots && !StoragePaths.isInside(mount, roots)) {
                throw new IllegalArgumentException("The mount path " + mount + " is not inside an allowed folder. "
                        + "Add it to STORAGE_ALLOWED_ROOTS in .env first");
            }
            String dir = StoragePaths.folderName(directory, "The folder inside the share");
            Path base = dir.isEmpty() ? mount : mount.resolve(dir).normalize();
            return new StorageLocation(mode, base, mount, requireMount, fromDashboard);
        }
        if (root == null || root.isBlank()) throw new IllegalStateException("LOCAL storage needs a folder");
        Path base = StoragePaths.absolute(root, "The storage folder");
        if (enforceAllowedRoots && !StoragePaths.isInside(base, roots)) {
            throw new IllegalArgumentException("The folder " + base + " is not inside an allowed folder. "
                    + "Add its parent to STORAGE_ALLOWED_ROOTS in .env first");
        }
        return new StorageLocation(mode, base, null, false, fromDashboard);
    }

    // ================================================================ the administrators' screen

    public StorageView.View view() {
        StorageLocation location = location();
        StorageView.Check status = status(location);
        StorageProperties.Network n = props.getNetwork();
        StorageView.Env env = new StorageView.Env(props.getMode() == null ? "LOCAL" : props.getMode().trim().toUpperCase(java.util.Locale.ROOT),
                orEmpty(StoragePaths.fromEnvironment(props.getRoot())), orEmpty(StoragePaths.fromEnvironment(n.getMountPath())),
                orEmpty(n.getDirectory()), n.isRequireMount());
        StorageSettings.Saved saved = settings().saved;
        boolean dashboard = location.fromDashboard() && saved != null;
        StorageView.Attachments a = new StorageView.Attachments(
                dashboard ? "DASHBOARD" : "ENV",
                location.mode().name(),
                dashboard ? orEmpty(saved.root) : env.root(),
                dashboard ? orEmpty(saved.networkMountPath) : env.networkMountPath(),
                dashboard ? orEmpty(saved.networkDirectory) : env.networkDirectory(),
                dashboard ? saved.networkRequireMount : env.networkRequireMount(),
                location.base().toString(), status.ok(), status.problem(), status.freeMb(), env);
        return new StorageView.View(allowedRoots().stream().map(Path::toString).toList(), a);
    }

    /** Tries a setting without saving it: the folder is created, written to and, for a share, checked to be mounted. */
    public StorageView.Check check(StorageView.Request request) {
        StorageLocation location;
        try {
            location = fromRequest(request);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return new StorageView.Check(false, e.getMessage(), null, null);
        }
        return probe(location);
    }

    /** Saves new storage after trying it. The folder in use until now is remembered, so older files are still found. */
    public StorageView.View save(StorageView.Request request, String adminId) {
        StorageLocation location;
        try {
            location = fromRequest(request);
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw bad(e.getMessage());
        }
        StorageView.Check result = probe(location);
        if (!result.ok()) throw bad(result.problem());

        StorageSettings settings = store.load();
        remember(settings, location().base(), location.base());
        StorageSettings.Saved saved = new StorageSettings.Saved();
        saved.mode = location.mode().name();
        if (location.mode() == StorageLocation.Mode.NETWORK) {
            saved.networkMountPath = location.mountPath().toString();
            saved.networkDirectory = location.mountPath().relativize(location.base()).toString();
            saved.networkRequireMount = location.requireMount();
        } else {
            saved.root = location.base().toString();
        }
        settings.saved = saved;
        touch(settings, adminId);
        store.save(settings);
        forget();
        log.info("File storage set from the dashboard by {}: {} {}", adminId, location.mode(), location.base());
        return view();
    }

    /** Goes back to the .env values. The folder in use until now is remembered. */
    public StorageView.View reset(String adminId) {
        StorageSettings settings = store.load();
        if (settings.saved != null) {
            remember(settings, location().base(), environment().base());
            settings.saved = null;
            touch(settings, adminId);
            store.save(settings);
            forget();
            log.info("File storage reset to .env by {}", adminId);
        }
        return view();
    }

    public FolderBrowser.Listing browse(String path) {
        try {
            return FolderBrowser.list(path, allowedRoots());
        } catch (IllegalArgumentException e) {
            throw bad(e.getMessage());
        }
    }

    public FolderBrowser.Listing createFolder(String parent, String name) {
        try {
            return FolderBrowser.create(parent, name, allowedRoots());
        } catch (IllegalArgumentException e) {
            throw bad(e.getMessage());
        }
    }

    private StorageLocation fromRequest(StorageView.Request r) {
        if (r == null) throw new IllegalArgumentException("Send the storage settings");
        StorageLocation.Mode mode = StorageLocation.Mode.parse(r.mode());
        boolean requireMount = r.networkRequireMount() == null || r.networkRequireMount();
        return build(mode, r.root(), r.networkMountPath(), r.networkDirectory(), requireMount, true, true);
    }

    /** The state of a folder without changing anything: mounted, readable, writable, and how much is free. */
    StorageView.Check status(StorageLocation location) {
        Path base = location.base();
        try {
            if (location.mustBeMounted() && !MountCheck.isOnNetworkShare(location.mountPath())) {
                return new StorageView.Check(false, "The network share is not mounted at " + location.mountPath(), base.toString(), null);
            }
            if (!Files.isDirectory(base)) {
                return new StorageView.Check(false, "The folder " + base + " does not exist yet. It is created with the first file, or press Test", base.toString(), null);
            }
            if (!Files.isWritable(base)) {
                return new StorageView.Check(false, "The service cannot write to " + base, base.toString(), null);
            }
            return new StorageView.Check(true, null, base.toString(), freeMb(base));
        } catch (RuntimeException e) {
            return new StorageView.Check(false, "The folder is not usable: " + e.getMessage(), base.toString(), null);
        }
    }

    /** Keeps the folder inside the allowed roots even through links, then creates it, and writes and deletes a small file. */
    private StorageView.Check probe(StorageLocation location) {
        Path base = location.base();
        try {
            if (location.mustBeMounted() && !MountCheck.isOnNetworkShare(location.mountPath())) {
                return new StorageView.Check(false, "The network share is not mounted at " + location.mountPath()
                        + ". Mount it first, or switch the mount check off", base.toString(), null);
            }
            if (!StoragePaths.isReallyInside(base, allowedRoots())) {
                return new StorageView.Check(false, "The folder " + base + " leads outside the allowed folders through a link", base.toString(), null);
            }
            Files.createDirectories(base);
            Path test = base.resolve(".write-test-" + UUID.randomUUID());
            Files.writeString(test, "ok");
            Files.deleteIfExists(test);
            return new StorageView.Check(true, null, base.toString(), freeMb(base));
        } catch (IOException | RuntimeException e) {
            return new StorageView.Check(false, "The service cannot write to " + base + ": " + e.getMessage(), base.toString(), null);
        }
    }

    // ================================================================ files

    public StoredFile store(byte[] data, String dir, String fileName) {
        return store(new ByteArrayInputStream(data), dir, fileName, data.length);
    }

    /**
     * Writes one file under {@code dir} (lower case folders joined by slashes, such as "media/2026-12") with the name the
     * caller made. Larger than {@code maxBytes} or empty is refused.
     */
    public StoredFile store(InputStream in, String dir, String fileName, long maxBytes) {
        if (dir == null || !DIR.matcher(dir).matches()) throw new IllegalArgumentException("Invalid storage folder");
        if (fileName == null || !NAME.matcher(fileName).matches() || fileName.startsWith(".")) throw new IllegalArgumentException("Invalid file name");
        StorageLocation location = location();
        ensureAvailable(location);
        Path folder = resolve(location.base(), dir);
        Path tmp = folder.resolve(".upload-" + UUID.randomUUID() + ".tmp");
        Path target = folder.resolve(fileName);
        try {
            Files.createDirectories(folder);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long total = 0;
            byte[] head = new byte[0];
            byte[] buf = new byte[64 * 1024];
            try (var out = Files.newOutputStream(tmp)) {
                int n;
                while ((n = in.read(buf)) != -1) {
                    total += n;
                    if (total > maxBytes) {
                        throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "The file must be " + Math.max(1, maxBytes / (1024 * 1024)) + " MB or smaller");
                    }
                    if (head.length < HEAD_BYTES) head = Arrays.copyOf(buf, Math.min(n, HEAD_BYTES));
                    digest.update(buf, 0, n);
                    out.write(buf, 0, n);
                }
            }
            if (total == 0) throw bad("The file is empty");
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target);
            }
            return new StoredFile(dir + "/" + fileName, total, HexFormat.of().formatHex(digest.digest()), head);
        } catch (IOException e) {
            log.error("Could not write a file to {}: {}", folder, e.getMessage());
            throw unavailable();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        } finally {
            try {
                Files.deleteIfExists(tmp);
            } catch (IOException ignored) {
                // the temporary file was moved or is gone
            }
        }
    }

    /** The file for a stored path. Looks in the current folder first, then in the folders used before. Null when it is nowhere. */
    public Path open(String relativePath) {
        StorageLocation location = location();
        ResponseStatusException down = null;
        try {
            ensureAvailable(location);
            Path p = resolve(location.base(), relativePath);
            if (Files.isRegularFile(p)) return p;
        } catch (ResponseStatusException e) {
            // The current storage is down. The file may still be in a folder used before.
            down = e;
        }
        for (Path old : fallbackBases(location.base())) {
            Path p = resolve(old, relativePath);
            if (Files.isRegularFile(p)) return p;
        }
        if (down != null) throw down;
        return null;
    }

    public void delete(String relativePath) {
        if (relativePath == null) return;
        try {
            StorageLocation location = location();
            if (Files.deleteIfExists(resolve(location.base(), relativePath))) return;
            for (Path old : fallbackBases(location.base())) {
                if (Files.deleteIfExists(resolve(old, relativePath))) return;
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Could not delete the stored file {}: {}", relativePath, e.getMessage());
        }
    }

    private static Path resolve(Path baseDir, String relativePath) {
        Path p = baseDir.resolve(relativePath).normalize();
        if (!p.startsWith(baseDir)) throw new IllegalArgumentException("Path escapes the storage folder");
        return p;
    }

    private void ensureAvailable(StorageLocation location) {
        if (!location.mustBeMounted()) return;
        long now = System.currentTimeMillis();
        if (!location.mountPath().equals(mountChecked) || now - mountCheckedAt > MOUNT_CACHE_MILLIS) {
            mountOk = MountCheck.isOnNetworkShare(location.mountPath());
            mountChecked = location.mountPath();
            mountCheckedAt = now;
        }
        if (!mountOk) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The network storage is not mounted");
    }

    // ================================================================ small helpers

    private static void remember(StorageSettings settings, Path leaving, Path arriving) {
        if (leaving == null || leaving.equals(arriving)) return;
        List<String> list = new ArrayList<>(settings.previousBases);
        list.remove(leaving.toString());
        list.add(0, leaving.toString());
        list.remove(arriving.toString());
        while (list.size() > MAX_PREVIOUS_FOLDERS) list.remove(list.size() - 1);
        settings.previousBases = list;
    }

    private static void touch(StorageSettings settings, String adminId) {
        settings.updatedBy = adminId;
        settings.updatedAt = Instant.now();
    }

    private static Long freeMb(Path folder) {
        try {
            return Files.getFileStore(folder).getUsableSpace() / (1024 * 1024);
        } catch (IOException e) {
            return null;
        }
    }

    private static String orEmpty(String s) {
        return s == null ? "" : s;
    }

    private static ResponseStatusException bad(String why) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, why);
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "File storage is not available right now");
    }
}
