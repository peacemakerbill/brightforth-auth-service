package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import com.brightforth.auth.security.Confirm;
import com.brightforth.auth.services.Audit;
import com.brightforth.auth.services.Privacy;
import com.brightforth.auth.services.Sessions;
import com.brightforth.auth.services.Settings;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class PrivacyController {
    private final MongoTemplate mongo;
    private final Settings settings;
    private final Privacy privacy;
    private final Confirm confirm;
    private final Sessions sessions;
    private final Audit audit;

    public PrivacyController(MongoTemplate mongo, Settings settings, Privacy privacy, Confirm confirm) {
        this.mongo = mongo; this.settings = settings; this.privacy = privacy; this.confirm = confirm;
        this.sessions = new Sessions(mongo);
        this.audit = new Audit(mongo);
    }

    @GetMapping("/api/v1/privacy/export")
    public Map<String, Object> export(Principal me) {
        String id = me.getName();
        Document raw = mongo.findById(id, Document.class, "users");
        if (raw == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        for (String secret : List.of("_class", "passwordHash", "idHash", "totpSecret", "totpPending", "totpLastStep", "backupCodes")) raw.remove(secret);
        raw.put("_id", id);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("account", raw);
        out.put("sessions", sessions.list(id));
        out.put("passkeys", mongo.find(Query.query(Criteria.where("userId").is(id)), Document.class, "passkeys").stream()
                .map(d -> Map.of("name", String.valueOf(d.get("name")), "createdAt", String.valueOf(d.get("createdAt")))).toList());
        return out;
    }

    @PostMapping("/api/v1/privacy/deletion")
    public Map<String, Object> request(Principal me, @RequestHeader(value = "X-Confirm-Token", required = false) String proof, HttpServletRequest http) {
        confirm.require(me.getName(), proof);
        int days = settings.number("privacy.deletion-grace-days");
        Date at = Date.from(Instant.now().plus(Duration.ofDays(days)));
        User u = mongo.findById(me.getName(), User.class);
        if (u != null && "ADMIN".equals(u.role)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Ask another admin to change your role before you delete your account");
        mongo.updateFirst(Query.query(Criteria.where("_id").is(me.getName())), Update.update("deleteAt", at), User.class);
        audit.record(me.getName(), "privacy.deletion.request", me.getName(), http.getRemoteAddr());
        return Map.of("deleteAt", at, "days", days);
    }

    @DeleteMapping("/api/v1/privacy/deletion")
    public Map<String, String> cancel(Principal me, HttpServletRequest http) {
        mongo.updateFirst(Query.query(Criteria.where("_id").is(me.getName())), new Update().unset("deleteAt"), User.class);
        audit.record(me.getName(), "privacy.deletion.cancel", me.getName(), http.getRemoteAddr());
        return Map.of("message", "Your account will not be deleted");
    }

    @PostMapping("/api/v1/admin/privacy/run")
    public Map<String, Integer> runNow(Principal me, HttpServletRequest http) {
        audit.record(me.getName(), "privacy.run", "due", http.getRemoteAddr());
        return Map.of("erased", privacy.runDue());
    }
}
