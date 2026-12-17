package com.brightforth.auth.services;

import com.mongodb.client.model.IndexOptions;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/** One-time password reset codes: valid for 15 minutes, five tries, single use. */
public final class PasswordResets {
    private static final String COLLECTION = "password_resets";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final MongoTemplate mongo;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(10);

    public PasswordResets(MongoTemplate mongo) {
        this.mongo = mongo;
        mongo.getCollection(COLLECTION).createIndex(new Document("expiresAt", 1),
                new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
    }

    public String create(String userId) {
        String code = String.format("%06d", RANDOM.nextInt(1_000_000));
        mongo.upsert(Query.query(Criteria.where("_id").is(userId)),
                new Update().set("code", bcrypt.encode(code)).set("tries", 0)
                        .set("expiresAt", Date.from(Instant.now().plus(Duration.ofMinutes(15)))), COLLECTION);
        return code;
    }

    /** True exactly once for the right code. The try is counted before the code is compared. */
    public boolean redeem(String userId, String code) {
        Document d = mongo.findAndModify(Query.query(Criteria.where("_id").is(userId)
                        .and("tries").lt(5).and("expiresAt").gt(new Date())),
                new Update().inc("tries", 1), Document.class, COLLECTION);
        if (d == null || !bcrypt.matches(code, d.getString("code"))) return false;
        return mongo.remove(Query.query(Criteria.where("_id").is(userId).and("code").is(d.getString("code"))), COLLECTION)
                .getDeletedCount() == 1;
    }
}
