package com.brightforth.auth.services;

import com.brightforth.auth.controllers.Revocations;
import com.mongodb.client.model.IndexOptions;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Refresh tokens. A token is "sessionId.secret" and only a hash of the secret is stored. Every use replaces
 * the secret. If a secret that was already used comes back later, somebody copied it, so the session ends.
 */
public final class Sessions {
    public record Renewed(String userId, String refreshToken) {}

    private static final String COLLECTION = "sessions";
    private static final Duration LIFETIME = Duration.ofDays(30);
    private static final Duration GRACE = Duration.ofSeconds(20);
    private static final SecureRandom RANDOM = new SecureRandom();
    private final MongoTemplate mongo;

    public Sessions(MongoTemplate mongo) {
        this.mongo = mongo;
        mongo.getCollection(COLLECTION).createIndex(new Document("expiresAt", 1),
                new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
        mongo.getCollection(COLLECTION).createIndex(new Document("userId", 1));
    }

    public String start(String userId) {
        String id = random(16), secret = random(32);
        mongo.insert(new Document("_id", id).append("userId", userId).append("hash", hash(secret))
                .append("used", List.of()).append("createdAt", new Date()).append("agent", header()).append("ip", address())
                .append("expiresAt", Date.from(Instant.now().plus(LIFETIME))), COLLECTION);
        return id + "." + secret;
    }

    public Renewed renew(String token) {
        String[] parts = split(token);
        String id = parts[0], old = hash(parts[1]), secret = random(32);
        Instant now = Instant.now();
        Document before = mongo.findAndModify(
                Query.query(Criteria.where("_id").is(id).and("hash").is(old).and("expiresAt").gt(Date.from(now))),
                new Update().set("hash", hash(secret)).set("rotatedAt", Date.from(now))
                        .set("expiresAt", Date.from(now.plus(LIFETIME))).push("used").slice(-50).each(old),
                Document.class, COLLECTION);
        if (before != null) return new Renewed(before.getString("userId"), id + "." + secret);

        Document found = mongo.findById(id, Document.class, COLLECTION);
        if (found != null) {
            List<String> used = found.getList("used", String.class, List.of());
            if (used.contains(old)) {
                Date rotatedAt = found.getDate("rotatedAt");
                boolean justNow = old.equals(used.get(used.size() - 1))
                        && rotatedAt != null && rotatedAt.toInstant().plus(GRACE).isAfter(now);
                if (justNow) throw new ResponseStatusException(HttpStatus.CONFLICT, "This session was just refreshed, try again");
                mongo.remove(Query.query(Criteria.where("_id").is(id)), COLLECTION);
                Revocations.add(mongo, id);
            }
        }
        throw invalid();
    }

    public void end(String token) {
        String[] parts = split(token);
        String h = hash(parts[1]);
        if (mongo.remove(Query.query(Criteria.where("_id").is(parts[0])
                .orOperator(Criteria.where("hash").is(h), Criteria.where("used").is(h))), COLLECTION).getDeletedCount() == 1) Revocations.add(mongo, parts[0]);
    }

    public List<java.util.Map<String, Object>> list(String userId) {
        List<java.util.Map<String, Object>> out = new java.util.ArrayList<>();
        for (Document d : mongo.find(Query.query(Criteria.where("userId").is(userId).and("expiresAt").gt(new Date())), Document.class, COLLECTION)) {
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id", d.getString("_id"));
            m.put("device", d.get("agent", "Unknown device"));
            m.put("ip", d.get("ip", ""));
            m.put("createdAt", d.get("createdAt"));
            m.put("lastSeen", d.get("rotatedAt") == null ? d.get("createdAt") : d.get("rotatedAt"));
            out.add(m);
        }
        return out;
    }

    public boolean revoke(String userId, String id) {
        boolean removed = mongo.remove(Query.query(Criteria.where("_id").is(id).and("userId").is(userId)), COLLECTION).getDeletedCount() == 1;
        if (removed) Revocations.add(mongo, id);
        return removed;
    }

    private static jakarta.servlet.http.HttpServletRequest request() {
        return org.springframework.web.context.request.RequestContextHolder.getRequestAttributes()
                instanceof org.springframework.web.context.request.ServletRequestAttributes a ? a.getRequest() : null;
    }

    private static String header() {
        String ua = request() == null ? null : request().getHeader("User-Agent");
        return ua == null ? "Unknown device" : ua.substring(0, Math.min(ua.length(), 300));
    }

    private static String address() {
        return request() == null ? "" : request().getRemoteAddr();
    }

    public void endAll(String userId) {
        for (Document d : mongo.find(Query.query(Criteria.where("userId").is(userId)), Document.class, COLLECTION)) {
            Revocations.add(mongo, d.getString("_id"));
        }
        mongo.remove(Query.query(Criteria.where("userId").is(userId)), COLLECTION);
    }

    private static String[] split(String token) {
        String[] parts = token == null ? new String[0] : token.split("\\.");
        if (parts.length != 2) throw invalid();
        return parts;
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Your session has ended. Sign in again");
    }

    private static String random(int bytes) {
        byte[] b = new byte[bytes];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static String hash(String secret) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
