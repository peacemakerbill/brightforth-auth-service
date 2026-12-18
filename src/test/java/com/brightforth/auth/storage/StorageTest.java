package com.brightforth.auth.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.server.ResponseStatusException;

class StorageTest {

    private static final class Memory implements Storage.Store {
        StorageSettings settings = new StorageSettings();

        @Override
        public StorageSettings load() {
            return settings;
        }

        @Override
        public void save(StorageSettings next) {
            settings = next;
        }
    }

    private static StorageProperties props(Path root, Path... allowed) {
        StorageProperties p = new StorageProperties();
        p.setMode("LOCAL");
        p.setRoot(root.toString());
        StringBuilder roots = new StringBuilder();
        for (Path a : allowed) roots.append(roots.length() == 0 ? "" : ",").append(a);
        p.setAllowedRoots(roots.toString());
        return p;
    }

    private static StorageView.Request local(Path root) {
        return new StorageView.Request("LOCAL", root.toString(), null, null, null);
    }

    @Test
    void writesAndReadsAFileUnderTheEnvFolder(@TempDir Path dir) throws IOException {
        Path root = dir.resolve("BrightForth/social");
        Storage storage = new Storage(props(root, dir), new Memory());
        StoredFile saved = storage.store("hello".getBytes(StandardCharsets.UTF_8), "media/2026-12", "abc123.png");
        assertEquals("media/2026-12/abc123.png", saved.relativePath());
        assertEquals(5, saved.size());
        assertEquals(64, saved.sha256().length());
        Path found = storage.open(saved.relativePath());
        assertNotNull(found);
        assertEquals(root.resolve("media/2026-12/abc123.png"), found);
        assertEquals("hello", Files.readString(found));
        assertFalse(Files.exists(root.resolve("media/2026-12/.upload-x.tmp")));
        storage.delete(saved.relativePath());
        assertNull(storage.open(saved.relativePath()));
    }

    @Test
    void refusesNamesAndFoldersThatCouldSteerAPath(@TempDir Path dir) {
        Storage storage = new Storage(props(dir.resolve("s"), dir), new Memory());
        byte[] one = {1};
        assertThrows(IllegalArgumentException.class, () -> storage.store(one, "../media", "a.png"));
        assertThrows(IllegalArgumentException.class, () -> storage.store(one, "/media", "a.png"));
        assertThrows(IllegalArgumentException.class, () -> storage.store(one, "Media", "a.png"));
        assertThrows(IllegalArgumentException.class, () -> storage.store(one, "media", "../a.png"));
        assertThrows(IllegalArgumentException.class, () -> storage.store(one, "media", ".hidden"));
        assertThrows(IllegalArgumentException.class, () -> storage.open("../outside"));
    }

    @Test
    void refusesEmptyAndOversizedFiles(@TempDir Path dir) {
        Storage storage = new Storage(props(dir.resolve("s"), dir), new Memory());
        assertThrows(ResponseStatusException.class, () -> storage.store(new byte[0], "media", "a.png"));
        ResponseStatusException big = assertThrows(ResponseStatusException.class,
                () -> storage.store(new ByteArrayInputStream(new byte[2048]), "media", "b.png", 1024));
        assertEquals(413, big.getStatusCode().value());
        assertNull(storage.open("media/b.png"));
    }

    @Test
    void anAdministratorCanMoveStorageAndOlderFilesStayReadable(@TempDir Path dir) throws IOException {
        Path first = dir.resolve("local/social");
        Path second = dir.resolve("nas/social");
        Memory memory = new Memory();
        Storage storage = new Storage(props(first, dir), memory);
        StoredFile before = storage.store("one".getBytes(StandardCharsets.UTF_8), "media", "one.png");

        StorageView.Check check = storage.check(local(second));
        assertTrue(check.ok(), check.problem());
        StorageView.View view = storage.save(local(second), "admin-1");
        assertEquals("DASHBOARD", view.attachments().source());
        assertEquals(second.toString(), view.attachments().location());
        assertEquals("admin-1", memory.settings.updatedBy);

        StoredFile after = storage.store("two".getBytes(StandardCharsets.UTF_8), "media", "two.png");
        assertTrue(Files.exists(second.resolve(after.relativePath())));
        assertFalse(Files.exists(first.resolve(after.relativePath())));
        assertNotNull(storage.open(before.relativePath()), "a file saved before the move is still found");

        StorageView.View back = storage.reset("admin-1");
        assertEquals("ENV", back.attachments().source());
        assertEquals(first.toString(), back.attachments().location());
        assertNotNull(storage.open(after.relativePath()), "a file saved in the dashboard folder is still found after a reset");
    }

    @Test
    void refusesAFolderOutsideTheAllowedRoots(@TempDir Path dir) throws IOException {
        Path allowed = dir.resolve("allowed");
        Files.createDirectories(allowed);
        Path outside = dir.resolve("elsewhere/social");
        Storage storage = new Storage(props(allowed.resolve("social"), allowed), new Memory());
        StorageView.Check check = storage.check(local(outside));
        assertFalse(check.ok());
        assertTrue(check.problem().contains("not inside an allowed folder"));
        assertThrows(ResponseStatusException.class, () -> storage.save(local(outside), "admin-1"));
        assertFalse(Files.exists(outside), "nothing is created for a refused folder");
    }

    @Test
    void refusesAFolderThatLeadsOutThroughALink(@TempDir Path dir) throws IOException {
        Path allowed = dir.resolve("allowed");
        Path elsewhere = dir.resolve("elsewhere");
        Files.createDirectories(allowed);
        Files.createDirectories(elsewhere);
        try {
            Files.createSymbolicLink(allowed.resolve("link"), elsewhere);
        } catch (UnsupportedOperationException | IOException e) {
            return; // this system does not allow links
        }
        Storage storage = new Storage(props(allowed.resolve("social"), allowed), new Memory());
        StorageView.Check check = storage.check(local(allowed.resolve("link/social")));
        assertFalse(check.ok());
        assertTrue(check.problem().contains("link"));
    }

    @Test
    void aNetworkShareMustReallyBeMountedUnlessTheCheckIsOff(@TempDir Path dir) {
        Path mount = dir.resolve("nas");
        StorageProperties p = props(dir.resolve("local"), dir);
        Storage storage = new Storage(p, new Memory());

        StorageView.Check strict = storage.check(new StorageView.Request("NETWORK", null, mount.toString(), "BrightForth/social", true));
        assertFalse(strict.ok());
        assertTrue(strict.problem().contains("not mounted"));

        StorageView.Check relaxed = storage.check(new StorageView.Request("NETWORK", null, mount.toString(), "BrightForth/social", false));
        assertTrue(relaxed.ok(), relaxed.problem());
        assertEquals(mount.resolve("BrightForth/social").toString(), relaxed.location());
    }

    @Test
    void networkSettingsAreSavedAsMountPathAndDirectory(@TempDir Path dir) {
        Path mount = dir.resolve("nas");
        Memory memory = new Memory();
        Storage storage = new Storage(props(dir.resolve("local"), dir), memory);
        StorageView.View view = storage.save(new StorageView.Request("NETWORK", null, mount.toString(), "BrightForth/social", false), "admin-1");
        assertEquals("NETWORK", view.attachments().mode());
        assertEquals(mount.toString(), view.attachments().networkMountPath());
        assertEquals("BrightForth/social", view.attachments().networkDirectory());
        assertFalse(view.attachments().networkRequireMount());
        assertEquals(mount.resolve("BrightForth/social").toString(), view.attachments().location());
    }

    @Test
    void theEnvValuesAreShownSoTheyCanBeRestored(@TempDir Path dir) {
        Storage storage = new Storage(props(dir.resolve("local"), dir), new Memory());
        StorageView.View view = storage.view();
        assertEquals("ENV", view.attachments().source());
        assertEquals("LOCAL", view.attachments().env().mode());
        assertEquals(dir.resolve("local").toString(), view.attachments().env().root());
        assertEquals(List.of(dir.toString()), view.allowedRoots());
    }

    @Test
    void theFolderPickerOnlyShowsAllowedFolders(@TempDir Path dir) throws IOException {
        Files.createDirectories(dir.resolve("a/b"));
        Storage storage = new Storage(props(dir.resolve("a"), dir.resolve("a")), new Memory());
        FolderBrowser.Listing top = storage.browse(null);
        assertTrue(top.top());
        assertEquals(1, top.folders().size());
        FolderBrowser.Listing inside = storage.browse(dir.resolve("a").toString());
        assertEquals("b", inside.folders().get(0).name());
        assertThrows(ResponseStatusException.class, () -> storage.browse(dir.toString()));
        FolderBrowser.Listing made = storage.createFolder(dir.resolve("a").toString(), "social");
        assertTrue(Files.isDirectory(dir.resolve("a/social")));
        assertEquals(dir.resolve("a/social").toString(), made.path());
        assertThrows(ResponseStatusException.class, () -> storage.createFolder(dir.resolve("a").toString(), ".."));
    }
}
