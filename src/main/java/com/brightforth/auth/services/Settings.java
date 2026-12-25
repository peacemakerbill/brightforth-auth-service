package com.brightforth.auth.services;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Platform settings an admin can change while the service is running. Stored in the "settings" collection. */
@Component
public class Settings {
    public record Def(String key, String type, String label, Object fallback, List<String> options) {}

    public static final List<Def> ALL = defs();

    private static List<Def> defs() {
        List<Def> d = new ArrayList<>();
        d.add(new Def("registration.enabled", "boolean", "New people can create accounts", true, List.of()));
        d.add(new Def("kyc.enabled", "boolean", "People can submit identity documents", true, List.of()));
        d.add(new Def("sponsors.enabled", "boolean", "People can apply to become sponsors", true, List.of()));
        d.add(new Def("otp.default-channel", "choice", "Send one-time codes by", "EMAIL", List.of("EMAIL", "SMS")));
        d.add(new Def("login.code.required", "boolean", "Everyone needs a one-time code when signing in with a password", false, List.of()));
        d.add(new Def("staff.2fa.required", "boolean", "Staff need a second step to sign in: their authenticator app, or a code by email", true, List.of()));
        d.add(new Def("security.authenticator.new", "boolean", "Let accounts without one set up an authenticator app", false, List.of()));
        d.add(new Def("alerts.new-device", "boolean", "Email people when their account is used from a new device", true, List.of()));
        for (String p : List.of("google", "facebook", "github")) {
            d.add(new Def("social." + p + ".enabled", "boolean", "Show sign in with " + p.substring(0, 1).toUpperCase() + p.substring(1) + " (needs its keys in .env)", true, List.of()));
        }
        d.add(new Def("privacy.deletion-grace-days", "number", "Days before a requested account deletion happens", 14, List.of()));
        d.add(new Def("privacy.kyc-retention-years", "number", "Years to keep verified identity records after an account is deleted", 7, List.of()));
        d.add(new Def("activation.required", "boolean", "New people must activate their account by email before they can post, fundraise or withdraw", true, List.of()));
        // settings:end
        return List.copyOf(d);
    }

    private final MongoTemplate mongo;

    public Settings(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    private static Def def(String key) {
        for (Def d : ALL) if (d.key().equals(key)) return d;
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "There is no setting called " + key);
    }

    public Object get(String key) {
        Def d = def(key);
        Document stored = mongo.findById(key, Document.class, "settings");
        return stored == null ? d.fallback() : stored.get("value");
    }

    public boolean on(String key) {
        return Boolean.TRUE.equals(get(key));
    }

    public String text(String key) {
        return String.valueOf(get(key));
    }

    public int number(String key) {
        return ((Number) get(key)).intValue();
    }

    public void require(String key, String message) {
        if (!on(key)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, message);
    }

    public void set(String key, Object value) {
        Def d = def(key);
        boolean ok = switch (d.type()) {
            case "boolean" -> value instanceof Boolean;
            case "number" -> value instanceof Integer i && i >= 0 && i <= 100000;
            case "choice" -> value instanceof String s && d.options().contains(s);
            default -> value instanceof String s && s.length() <= 500;
        };
        if (!ok) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That is not a valid value for " + key);
        mongo.upsert(Query.query(Criteria.where("_id").is(key)), Update.update("value", value), "settings");
    }

    public void reset(String key) {
        def(key);
        mongo.remove(Query.query(Criteria.where("_id").is(key)), "settings");
    }

    public List<Map<String, Object>> describe() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Def d : ALL) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", d.key()); m.put("type", d.type()); m.put("label", d.label());
            m.put("value", get(d.key())); m.put("default", d.fallback()); m.put("options", d.options());
            out.add(m);
        }
        return out;
    }
}
