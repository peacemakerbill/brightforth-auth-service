package com.brightforth.auth.repositories;

import com.brightforth.auth.services.LoginThrottle;
import com.mongodb.client.model.IndexOptions;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

public final class MongoThrottleStore implements LoginThrottle.Store {
    private static final String COLLECTION = "login_throttle";
    private final MongoTemplate mongo;

    public MongoThrottleStore(MongoTemplate mongo) {
        this.mongo = mongo;
        mongo.getCollection(COLLECTION).createIndex(new Document("expiresAt", 1),
                new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
    }

    @Override
    public long increment(String id, Instant expiresAt) {
        Document d = mongo.findAndModify(Query.query(Criteria.where("_id").is(id)),
                new Update().inc("n", 1L).setOnInsert("expiresAt", Date.from(expiresAt)),
                FindAndModifyOptions.options().upsert(true).returnNew(true), Document.class, COLLECTION);
        if (d == null) throw new IllegalStateException("Could not count the login attempt");
        return ((Number) d.get("n")).longValue();
    }

    @Override
    public void decrement(String id) {
        mongo.updateFirst(Query.query(Criteria.where("_id").is(id).and("n").gt(0)), new Update().inc("n", -1L), COLLECTION);
    }

    @Override
    public void delete(String id) {
        mongo.remove(Query.query(Criteria.where("_id").is(id)), COLLECTION);
    }
}
