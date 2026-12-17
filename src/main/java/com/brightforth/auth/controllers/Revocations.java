package com.brightforth.auth.controllers;

import com.mongodb.client.model.IndexOptions;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Sessions that ended recently. Access tokens carry their session id, so every service can refuse them straight away. */
@RestController
public class Revocations {
    private static final String COLLECTION = "revoked_sessions";
    private final MongoTemplate mongo;

    public Revocations(MongoTemplate mongo) {
        this.mongo = mongo;
        mongo.getCollection(COLLECTION).createIndex(new Document("expiresAt", 1),
                new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
    }

    /** Kept a little longer than an access token lives. */
    public static void add(MongoTemplate mongo, String sessionId) {
        mongo.upsert(Query.query(Criteria.where("_id").is(sessionId)),
                Update.update("expiresAt", Date.from(Instant.now().plusSeconds(1200))), COLLECTION);
    }

    public static boolean is(MongoTemplate mongo, String sessionId) {
        return sessionId != null && mongo.exists(Query.query(Criteria.where("_id").is(sessionId)), COLLECTION);
    }

    @GetMapping(value = "/internal/revocations", produces = MediaType.TEXT_PLAIN_VALUE)
    public String list() {
        StringBuilder out = new StringBuilder();
        for (Document d : mongo.findAll(Document.class, COLLECTION)) out.append(d.getString("_id")).append('\n');
        return out.toString();
    }
}
