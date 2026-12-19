package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import com.brightforth.auth.repositories.MongoThrottleStore;
import com.brightforth.auth.services.LoginThrottle;
import com.brightforth.auth.services.Emails;
import com.brightforth.auth.services.Mailer;
import com.brightforth.auth.services.SecondStep;
import com.brightforth.auth.services.Settings;
import com.mongodb.client.model.IndexOptions;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import jakarta.servlet.http.HttpServletRequest;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Account activation by emailed link. Links work for 24 hours; opening one shows a button, so mail scanners do not use it up. */
@RestController
@RequestMapping("/api/v1/auth")
public class Activation {
    public record Resend(String email) {}

    private static final String COLLECTION = "activation_links";
    private static final java.util.regex.Pattern TOKEN = java.util.regex.Pattern.compile("[A-Za-z0-9_-]{20,100}");
    private static final SecureRandom RANDOM = new SecureRandom();
    private final MongoTemplate mongo;
    private final Settings settings;
    private final Mailer mailer;
    private final boolean logCodes;
    private final String publicUrl;
    private final String webUrl;
    private final LoginThrottle throttle;

    public Activation(MongoTemplate mongo, Settings settings,
                      @Value("${mail.host:}") String mailHost, @Value("${mail.port:587}") int mailPort,
                      @Value("${mail.username:}") String mailUser, @Value("${mail.password:}") String mailPassword,
                      @Value("${mail.from:no-reply@brightforth.local}") String mailFrom,
                      @Value("${mail.log-codes:false}") boolean logCodes,
                      @Value("${AUTH_PUBLIC_URL:http://localhost:9101}") String publicUrl,
                      @Value("${app.web-url:http://localhost:2000}") String webUrl) {
        this.mongo = mongo;
        this.settings = settings;
        this.mailer = new Mailer(mailHost, mailPort, mailUser, mailPassword, mailFrom, logCodes);
        this.logCodes = logCodes;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
        this.webUrl = webUrl.replaceAll("/+$", "");
        this.throttle = new LoginThrottle(new MongoThrottleStore(mongo), java.time.Clock.systemUTC());
        mongo.getCollection(COLLECTION).createIndex(new Document("expiresAt", 1),
                new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
    }

    public boolean pending(User u) {
        return u.activationRequired && !u.emailVerified && settings.on("activation.required");
    }

    public void send(User u) {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        mongo.insert(new Document("_id", SecondStep.hash(token)).append("userId", u.id).append("email", u.email)
                .append("sentAt", new Date()).append("expiresAt", Date.from(Instant.now().plus(Duration.ofHours(24)))), COLLECTION);
        String link = publicUrl + "/api/v1/auth/activate?token=" + token;
        if (mailer.configured()) {
            mailer.send(u.email, "Activate your Brightforth account", Emails.activation(link));
        } else if (logCodes) {
            System.out.println("ACTIVATION LINK for " + u.email + ": " + link);
        } else {
            System.err.println("An activation link was needed but MAIL_HOST is not set");
        }
    }

    /** Sends a fresh link, unless one went out in the last 30 seconds. */
    public void remind(User u) {
        boolean recent = mongo.exists(Query.query(Criteria.where("userId").is(u.id)
                .and("sentAt").gt(Date.from(Instant.now().minusSeconds(30)))), COLLECTION);
        if (!recent) send(u);
    }

    @PostMapping("/activation/resend")
    public Map<String, String> resend(@RequestBody Resend req, HttpServletRequest http) {
        String typed = req.email() == null ? "" : req.email().trim().toLowerCase(Locale.ROOT);
        if (typed.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter your email or username");
        try {
            throttle.begin("activate:" + typed, http.getRemoteAddr());
        } catch (LoginThrottle.TooMany e) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again later");
        }
        User u = mongo.findOne(Query.query(Criteria.where(typed.contains("@") ? "email" : "username").is(typed)), User.class);
        if (u != null && pending(u) && (u.status == null || "ACTIVE".equals(u.status))
                && !mongo.exists(Query.query(Criteria.where("userId").is(u.id).and("sentAt").gt(Date.from(Instant.now().minusSeconds(30)))), COLLECTION)) {
            send(u);
        }
        return Map.of("message", "If that account is waiting to be activated, a new link is on its way");
    }

    @GetMapping("/activate")
    public ResponseEntity<String> show(@RequestParam String token) {
        if (!TOKEN.matcher(token).matches()) return page("bad", "", "That link is not valid.");
        return page("confirm", token, "");
    }

    /** The page confirms with format=json and stays where it is. A plain form post still works and gets a page back. */
    @PostMapping("/activate")
    public ResponseEntity<?> activate(@RequestParam String token, @RequestParam(required = false) String format) {
        String problem = redeem(token);
        if ("json".equals(format)) {
            return (problem == null ? ResponseEntity.ok() : ResponseEntity.badRequest()).header("Cache-Control", "no-store")
                    .body(Map.of("message", problem == null ? "Your account is active" : problem));
        }
        return problem == null ? page("done", "", "") : page("bad", "", problem);
    }

    /** Null when the link worked, otherwise what to tell the person. */
    private String redeem(String token) {
        if (!TOKEN.matcher(token).matches()) return "That link is not valid.";
        Document d = mongo.findAndRemove(Query.query(Criteria.where("_id").is(SecondStep.hash(token)).and("expiresAt").gt(new Date())), Document.class, COLLECTION);
        if (d == null || mongo.updateFirst(Query.query(Criteria.where("_id").is(d.getString("userId")).and("email").is(d.getString("email"))),
                Update.update("emailVerified", true), User.class).getMatchedCount() != 1) {
            return "That link has expired or was already used.";
        }
        mongo.remove(Query.query(Criteria.where("userId").is(d.getString("userId"))), COLLECTION);
        return null;
    }

    private ResponseEntity<String> page(String state, String token, String message) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").header("Referrer-Policy", "same-origin").contentType(MediaType.TEXT_HTML)
                .body(ActivationPage.render(state, token, webUrl, message));
    }
}
