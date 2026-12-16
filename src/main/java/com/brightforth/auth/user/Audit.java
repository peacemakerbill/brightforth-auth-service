package com.brightforth.auth.user;

import java.util.Date;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

/** Append-only record of sensitive actions. */
final class Audit {
    private static final String COLLECTION = "audit_log";
    private final MongoTemplate mongo;

    Audit(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    void record(String actor, String action, String target, String ip) {
        mongo.insert(new Document("actor", actor).append("action", action).append("target", target)
                .append("ip", ip).append("at", new Date()), COLLECTION);
    }

    List<Map<String, Object>> latest() {
        Query q = new Query().with(Sort.by(Sort.Direction.DESC, "at")).limit(200);
        q.fields().exclude("_id");
        return mongo.find(q, Document.class, COLLECTION).stream().<Map<String, Object>>map(d -> d).toList();
    }
}
