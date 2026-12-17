package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import com.brightforth.auth.services.Audit;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Staff decisions on identity checks and sponsor applications, and the audit log. */
@RestController
@RequestMapping("/api/v1/admin")
public class ReviewController {
    public record Decision(boolean approve) {}

    private final MongoTemplate mongo;
    private final AuthController accounts;
    private final Audit audit;

    public ReviewController(MongoTemplate mongo, AuthController accounts) {
        this.mongo = mongo; this.accounts = accounts; this.audit = new Audit(mongo);
    }

    @GetMapping("/audit")
    public List<Map<String, Object>> auditLog() {
        return audit.latest();
    }

    @GetMapping("/kyc")
    public List<User> kycQueue() {
        Query q = Query.query(Criteria.where("kycStatus").is("PENDING")).limit(200);
        q.fields().exclude("passwordHash", "idHash", "totpSecret", "totpPending", "backupCodes");
        return mongo.find(q, User.class);
    }

    @PostMapping("/kyc/{id}/decision")
    public Map<String, Object> decideKyc(Principal me, @PathVariable String id, @RequestBody Decision d, HttpServletRequest http) {
        User u = load(id);
        if (!"PENDING".equals(u.kycStatus)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Nothing pending for this user");
        u.kycStatus = d.approve() ? "VERIFIED" : "REJECTED";
        if (!d.approve()) u.idHash = null;
        audit.record(me.getName(), d.approve() ? "kyc.approve" : "kyc.reject", id, http.getRemoteAddr());
        return accounts.view(mongo.save(u));
    }

    @PostMapping("/sponsors/{id}/decision")
    public Map<String, Object> decideSponsor(Principal me, @PathVariable String id, @RequestBody Decision d, HttpServletRequest http) {
        User u = load(id);
        if (!"PENDING".equals(u.sponsorStatus)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Nothing pending for this user");
        u.sponsorStatus = d.approve() ? "APPROVED" : "REJECTED";
        if (d.approve() && "USER".equals(u.role)) u.role = "SPONSOR";
        audit.record(me.getName(), d.approve() ? "sponsor.approve" : "sponsor.reject", id, http.getRemoteAddr());
        return accounts.view(mongo.save(u));
    }

    private User load(String id) {
        User u = mongo.findById(id, User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        return u;
    }
}
