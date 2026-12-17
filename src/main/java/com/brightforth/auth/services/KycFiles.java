package com.brightforth.auth.services;

import com.mongodb.client.gridfs.GridFSBucket;
import com.mongodb.client.gridfs.GridFSBuckets;
import com.mongodb.client.gridfs.model.GridFSFile;
import com.mongodb.client.gridfs.model.GridFSUploadOptions;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Identity documents, kept in GridFS. They are only reachable through links that expire after five minutes. */
@Component
public class KycFiles {
    public record Stored(byte[] data, String contentType) {}

    private final MongoTemplate mongo;
    private final byte[] key = new byte[32];

    public KycFiles(MongoTemplate mongo) {
        this.mongo = mongo;
        new SecureRandom().nextBytes(key);
    }

    private GridFSBucket bucket() {
        return GridFSBuckets.create(mongo.getDb(), "kyc_files");
    }

    public String save(String userId, byte[] data) {
        String type = sniff(data);
        if (type == null) throw bad("Upload a JPG, PNG or PDF file");
        if (data.length > 8 * 1024 * 1024) throw bad("The file must be 8 MB or smaller");
        long recent = mongo.getCollection("kyc_files.files").countDocuments(new Document("metadata.owner", userId)
                .append("uploadDate", new Document("$gt", Date.from(Instant.now().minusSeconds(3600)))));
        if (recent >= 20) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many uploads. Try again in an hour");
        ObjectId id = bucket().uploadFromStream("kyc", new ByteArrayInputStream(data), new GridFSUploadOptions()
                .metadata(new Document("owner", userId).append("contentType", type)));
        return "file:" + id.toHexString();
    }

    public void requireOwned(String userId, String ref) {
        GridFSFile f = ref != null && ref.matches("file:[a-f0-9]{24}") ? find(ref.substring(5)) : null;
        if (f == null || !userId.equals(f.getMetadata().getString("owner"))) throw bad("Upload your document and selfie first");
    }

    private GridFSFile find(String id) {
        return bucket().find(new Document("_id", new ObjectId(id))).first();
    }

    public Stored read(String id) {
        GridFSFile f = id.matches("[a-f0-9]{24}") ? find(id) : null;
        if (f == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "File not found");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bucket().downloadToStream(f.getObjectId(), out);
        return new Stored(out.toByteArray(), f.getMetadata().getString("contentType"));
    }

    public void deleteAllOf(String userId) {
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
