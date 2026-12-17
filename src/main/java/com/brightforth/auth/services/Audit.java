package com.brightforth.auth.services;

import java.util.Date;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

/** Append-only record of sensitive actions. */
public final class Audit {
    private static final String COLLECTION = "audit_log";
    private final MongoTemplate mongo;

    public Audit(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public void record(String actor, String action, String target, String ip) {
        mongo.insert(new Document("actor", actor).append("action", action).append("target", target)
                .append("ip", ip).append("at", new Date()), COLLECTION);
    }

    /** What happened to one person's account, newest first. Addresses are shown only for their own actions. */
    public List<Map<String, Object>> forUser(String userId) {
        Query q = Query.query(org.springframework.data.mongodb.core.query.Criteria.where("target").is(userId))
                .with(Sort.by(Sort.Direction.DESC, "at")).limit(100);
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        for (Document d : mongo.find(q, Document.class, COLLECTION)) {
            String action = String.valueOf(d.get("action"));
            if (action.startsWith("kyc.view")) continue;
            boolean own = userId.equals(d.get("actor"));
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("event", describe(action));
            m.put("at", d.get("at"));
            m.put("ip", own ? String.valueOf(d.get("ip")) : "");
            m.put("by", own ? "You" : "Brightforth staff");
            out.add(m);
        }
        return out;
    }

    private static String describe(String action) {
        return switch (action) {
            case "sign-in" -> "Signed in";
            case "password.change" -> "Password changed";
            case "password.reset" -> "Password reset";
            case "2fa.enable" -> "Authenticator app added";
            case "2fa.disable" -> "Authenticator app removed";
            case "email.change" -> "Email address changed";
            case "privacy.deletion.request" -> "Account deletion requested";
            case "privacy.deletion.cancel" -> "Account deletion cancelled";
            default -> "Account updated (" + action + ")";
        };
    }

    public List<Map<String, Object>> latest() {
        Query q = new Query().with(Sort.by(Sort.Direction.DESC, "at")).limit(200);
        q.fields().exclude("_id");
        return mongo.find(q, Document.class, COLLECTION).stream().<Map<String, Object>>map(d -> d).toList();
    }
}
