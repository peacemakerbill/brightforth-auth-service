package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import com.brightforth.auth.services.Audit;
import com.brightforth.auth.services.Otp;
import com.brightforth.auth.utils.UsernameRules;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.time.Duration;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Lets a signed-in person pick a new username, and tells them whether a name is free before they try it. */
@RestController
@RequestMapping("/api/v1/auth/username")
public class UsernameController {
    public record Wanted(String username) {}

    private record Refusal(HttpStatus status, String message) {}

    /** A username is also a way to sign in and to be found, so it cannot be swapped again and again. */
    private static final Duration WAIT = Duration.ofHours(24);

    private final MongoTemplate mongo;
    private final AuthController auth;
    private final Otp otp;
    private final Audit audit;

    public UsernameController(MongoTemplate mongo, AuthController auth, Otp otp) {
        this.mongo = mongo;
        this.auth = auth;
        this.otp = otp;
        this.audit = new Audit(mongo);
    }

    /** Is this name allowed and free? The app asks while the person types. */
    @GetMapping("/check")
    public Map<String, Object> check(Principal me, @RequestParam(defaultValue = "") String name) {
        User u = load(me);
        String wanted = UsernameRules.clean(name);
        Refusal no = refusal(u, wanted);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", wanted);
        out.put("available", no == null);
        if (no != null) out.put("reason", no.message());
        return out;
    }

    @PutMapping
    public Map<String, Object> change(Principal me, @RequestBody Wanted body, HttpServletRequest http) {
        User u = load(me);
        AuthController.requireActive(u);
        String wanted = UsernameRules.clean(body == null ? null : body.username());
        Refusal no = refusal(u, wanted);
        if (no != null) throw new ResponseStatusException(no.status(), no.message());
        try {
            mongo.updateFirst(Query.query(Criteria.where("_id").is(u.id)),
                    new Update().set("username", wanted).set("usernameChangedAt", new Date()), User.class);
        } catch (DuplicateKeyException e) {
            // Someone else took it in the moment between the check and the save.
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That username is taken");
        }
        audit.record(u.id, "username.change", u.id, http.getRemoteAddr());
        otp.notice(u, "Your username was changed", "Your Brightforth username is now @" + wanted
                + ". You can sign in with it or with your email address. If this was not you, change your password now.");
        return auth.view(load(me));
    }

    private Refusal refusal(User u, String wanted) {
        String problem = UsernameRules.problem(wanted);
        if (problem != null) return new Refusal(HttpStatus.BAD_REQUEST, problem);
        if (wanted.equals(u.username)) return new Refusal(HttpStatus.BAD_REQUEST, "That is already your username");
        if (mongo.exists(Query.query(Criteria.where("username").is(wanted)), User.class)) {
            return new Refusal(HttpStatus.CONFLICT, "That username is taken");
        }
        if (u.usernameChangedAt != null) {
            Duration left = WAIT.minus(Duration.between(u.usernameChangedAt.toInstant(), java.time.Instant.now()));
            if (!left.isNegative() && !left.isZero()) {
                long hours = (left.toMinutes() + 59) / 60;
                return new Refusal(HttpStatus.TOO_MANY_REQUESTS, "You changed your username recently. You can change it again in "
                        + (hours <= 1 ? "about an hour" : hours + " hours"));
            }
        }
        return null;
    }

    private User load(Principal me) {
        User u = mongo.findById(me.getName(), User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        return u;
    }
}
