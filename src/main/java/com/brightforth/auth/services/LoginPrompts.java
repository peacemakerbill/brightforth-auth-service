package com.brightforth.auth.services;

import com.brightforth.auth.controllers.Push;
import com.brightforth.auth.models.User;
import com.mongodb.client.model.IndexOptions;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Sign-in prompts with number matching. The sign-in screen shows a two-digit number, and the owner types it
 * on a device where they are already signed in. One try per prompt, and a prompt lives for two minutes.
 */
@Component
public class LoginPrompts {
    private static final String COLLECTION = "login_prompts";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final MongoTemplate mongo;
    private final Push push;

    public LoginPrompts(MongoTemplate mongo, Push push) {
        this.mongo = mongo;
        this.push = push;
        mongo.getCollection(COLLECTION).createIndex(new Document("expiresAt", 1),
                new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
    }

    public Map<String, Object> start(User u, String agent, String ip) {
        Instant now = Instant.now();
        if (mongo.count(Query.query(Criteria.where("userId").is(u.id).and("expiresAt").gt(Date.from(now))), COLLECTION) >= 5) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many sign-in prompts. Use another way, or try again in a few minutes");
        }
        mongo.updateMulti(Query.query(Criteria.where("userId").is(u.id).and("status").is("PENDING")),
                Update.update("status", "REPLACED"), COLLECTION);
        String id = random(16), secret = random(32);
        int number = 10 + RANDOM.nextInt(90);
        // Kept for ten minutes so the limit above can count it; it can only be answered for two.
        mongo.insert(new Document("_id", id).append("userId", u.id).append("secret", SecondStep.hash(secret))
                .append("number", number).append("status", "PENDING")
                .append("device", agent == null ? "Unknown device" : agent.substring(0, Math.min(agent.length(), 300)))
                .append("ip", ip).append("validUntil", Date.from(now.plusSeconds(120)))
                .append("expiresAt", Date.from(now.plusSeconds(600))), COLLECTION);
        push.notify(u.id, "Is it you trying to sign in?", "Open Brightforth and enter the number shown on the sign-in screen.");
        return Map.of("promptId", id, "promptSecret", secret, "number", number);
    }

    public List<Map<String, Object>> pending(String userId) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Document d : mongo.find(Query.query(Criteria.where("userId").is(userId).and("status").is("PENDING")
                .and("validUntil").gt(new Date())), Document.class, COLLECTION)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getString("_id"));
            m.put("device", d.getString("device"));
            m.put("ip", d.getString("ip"));
            out.add(m);
        }
        return out;
    }

    public void answer(String userId, String id, Integer number, boolean deny) {
        Criteria open = Criteria.where("_id").is(id).and("userId").is(userId).and("status").is("PENDING").and("validUntil").gt(new Date());
        Document d = mongo.findAndModify(Query.query(open), Update.update("status", "ANSWERING"), Document.class, COLLECTION);
        if (d == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "That sign-in request has expired or was already answered");
        boolean right = !deny && number != null && number.equals(d.getInteger("number"));
        mongo.updateFirst(Query.query(Criteria.where("_id").is(id)), Update.update("status", right ? "APPROVED" : "DENIED"), COLLECTION);
        if (!right && !deny) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That is not the right number, so the sign-in was blocked");
    }

    /** The user id once approved (exactly once), or null while still waiting. */
    public String claim(String id, String secret) {
        if (id == null || secret == null) throw ended();
        Criteria mine = Criteria.where("_id").is(id).and("secret").is(SecondStep.hash(secret)).and("validUntil").gt(new Date());
        Document d = mongo.findOne(Query.query(mine), Document.class, COLLECTION);
        if (d == null) throw ended();
        String status = d.getString("status");
        if ("PENDING".equals(status) || "ANSWERING".equals(status)) return null;
        if (!"APPROVED".equals(status)) throw ended();
        if (mongo.updateFirst(Query.query(Criteria.where("_id").is(id).and("status").is("APPROVED")),
                Update.update("status", "USED"), COLLECTION).getModifiedCount() != 1) throw ended();
        return d.getString("userId");
    }

    private static ResponseStatusException ended() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "That sign-in request was declined or has expired");
    }

    private static String random(int bytes) {
        byte[] b = new byte[bytes];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}
