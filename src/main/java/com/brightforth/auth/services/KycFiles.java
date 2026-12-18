package com.brightforth.auth.services;

import com.brightforth.auth.storage.Storage;
import com.brightforth.auth.storage.StoredFile;
import com.mongodb.client.gridfs.GridFSBucket;
import com.mongodb.client.gridfs.GridFSBuckets;
import com.mongodb.client.gridfs.model.GridFSFile;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Date;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Identity documents. They are only reachable through links that expire after five minutes.
 *
 * New documents are files in the storage folder (see the Storage tab of the console), with a record in the database of who
 * uploaded each one and where it is. Documents uploaded before that are still in GridFS and are still served and erased.
 */
@Component
public class KycFiles {
    public record Stored(byte[] data, String contentType) {}

    static final String FILES = "kyc_stored";
    private static final java.util.regex.Pattern LEGACY_ID = java.util.regex.Pattern.compile("[a-f0-9]{24}");
    private static final java.util.regex.Pattern FILE_ID = java.util.regex.Pattern.compile("[a-f0-9]{32}");

    private final MongoTemplate mongo;
    private final Storage storage;
    private final byte[] key = new byte[32];

    public KycFiles(MongoTemplate mongo, Storage storage) {
        this.mongo = mongo;
        this.storage = storage;
        new SecureRandom().nextBytes(key);
    }

    private GridFSBucket bucket() {
        return GridFSBuckets.create(mongo.getDb(), "kyc_files");
    }

    public String save(String userId, byte[] data) {
        String type = sniff(data);
        if (type == null) throw bad("Upload a JPG, PNG or PDF file");
        if (data.length > 8 * 1024 * 1024) throw bad("The file must be 8 MB or smaller");
        long recent = mongo.count(Query.query(Criteria.where("owner").is(userId)
                .and("createdAt").gt(Date.from(Instant.now().minusSeconds(3600)))), FILES);
        if (recent >= 20) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many uploads. Try again in an hour");
        byte[] raw = new byte[16];
        new SecureRandom().nextBytes(raw);
        String id = HexFormat.of().formatHex(raw);
        StoredFile saved = storage.store(data, "kyc/" + YearMonth.now(), id + "." + extension(type));
        try {
            mongo.insert(new Document("_id", id).append("owner", userId).append("contentType", type).append("size", data.length)
                    .append("path", saved.relativePath()).append("sha256", saved.sha256()).append("createdAt", new Date()), FILES);
        } catch (RuntimeException e) {
            storage.delete(saved.relativePath());
            throw e;
        }
        return "file:" + id;
    }

    public void requireOwned(String userId, String ref) {
        if (ref != null && ref.matches("file:[a-f0-9]{32}")) {
            Document d = mongo.findById(ref.substring(5), Document.class, FILES);
            if (d != null && userId.equals(d.getString("owner"))) return;
        } else {
            GridFSFile f = ref != null && ref.matches("file:[a-f0-9]{24}") ? find(ref.substring(5)) : null;
            if (f != null && userId.equals(f.getMetadata().getString("owner"))) return;
        }
        throw bad("Upload your document and selfie first");
    }

    private GridFSFile find(String id) {
        return bucket().find(new Document("_id", new ObjectId(id))).first();
    }

    public Stored read(String id) {
        if (FILE_ID.matcher(id).matches()) {
            Document d = mongo.findById(id, Document.class, FILES);
            Path file = d == null ? null : storage.open(d.getString("path"));
            if (file == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
            try {
                return new Stored(Files.readAllBytes(file), d.getString("contentType"));
            } catch (IOException e) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "File storage is not available right now");
            }
        }
        GridFSFile f = LEGACY_ID.matcher(id).matches() ? find(id) : null;
        if (f == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bucket().downloadToStream(f.getObjectId(), out);
        return new Stored(out.toByteArray(), f.getMetadata().getString("contentType"));
    }

    public void deleteAllOf(String userId) {
        for (Document d : mongo.find(Query.query(Criteria.where("owner").is(userId)), Document.class, FILES)) {
            storage.delete(d.getString("path"));
            mongo.remove(Query.query(Criteria.where("_id").is(d.get("_id"))), FILES);
        }
        GridFSBucket b = bucket();
        for (GridFSFile f : b.find(new Document("metadata.owner", userId))) b.delete(f.getObjectId());
    }

    public String link(String id) {
        long exp = Instant.now().getEpochSecond() + 300;
        return "/api/v1/kyc-files/" + id + "?exp=" + exp + "&sig=" + sign(id, exp);
    }

    public boolean valid(String id, long exp, String sig) {
        return exp >= Instant.now().getEpochSecond()
                && MessageDigest.isEqual(sign(id, exp).getBytes(StandardCharsets.UTF_8), sig.getBytes(StandardCharsets.UTF_8));
    }

    private String sign(String id, long exp) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((id + ":" + exp).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String extension(String type) {
        return switch (type) {
            case "image/jpeg" -> "jpg";
            case "image/png" -> "png";
            default -> "pdf";
        };
    }

    public static String sniff(byte[] d) {
        if (d == null || d.length < 8) return null;
        if ((d[0] & 0xff) == 0xff && (d[1] & 0xff) == 0xd8 && (d[2] & 0xff) == 0xff) return "image/jpeg";
        if ((d[0] & 0xff) == 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        if (d[0] == '%' && d[1] == 'P' && d[2] == 'D' && d[3] == 'F') return "application/pdf";
        return null;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
