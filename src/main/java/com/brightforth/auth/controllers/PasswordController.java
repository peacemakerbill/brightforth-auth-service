package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import com.brightforth.auth.repositories.MongoThrottleStore;
import com.brightforth.auth.services.Audit;
import com.brightforth.auth.services.LoginThrottle;
import com.brightforth.auth.services.Mailer;
import com.brightforth.auth.services.Otp;
import com.brightforth.auth.services.PasswordResets;
import com.brightforth.auth.services.Passwords;
import com.brightforth.auth.services.Sessions;
import com.brightforth.auth.utils.Phones;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Changing a known password, and resetting a forgotten one with an emailed code. */
@RestController
@RequestMapping("/api/v1/auth/password")
public class PasswordController {
    public record ChangePassword(@NotBlank String currentPassword, @NotBlank @Size(min = 10, max = 72) String newPassword) {}
    public record ForgotPassword(@NotBlank String email, String channel) {}
    public record ResetPassword(@NotBlank String email,
                                @NotBlank @Pattern(regexp = "\\d{6}", message = "must be 6 digits") String code,
                                @NotBlank @Size(min = 10, max = 72) String newPassword) {}

    private final MongoTemplate mongo;
    private final AuthController accounts;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(12);
    private final LoginThrottle throttle;
    private final Sessions sessions;
    private final PasswordResets resets;
    private final Audit audit;
    private final Mailer mailer;
    private final Otp otp;

    public PasswordController(MongoTemplate mongo, AuthController accounts, Otp otp,
                              @Value("${mail.host:}") String mailHost, @Value("${mail.port:587}") int mailPort,
                              @Value("${mail.username:}") String mailUser, @Value("${mail.password:}") String mailPassword,
                              @Value("${mail.from:no-reply@brightforth.local}") String mailFrom,
                              @Value("${mail.log-codes:false}") boolean mailLogCodes) {
        this.mongo = mongo; this.accounts = accounts; this.otp = otp;
        this.throttle = new LoginThrottle(new MongoThrottleStore(mongo), java.time.Clock.systemUTC());
        this.sessions = new Sessions(mongo);
        this.resets = new PasswordResets(mongo);
        this.audit = new Audit(mongo);
        this.mailer = new Mailer(mailHost, mailPort, mailUser, mailPassword, mailFrom, mailLogCodes);
    }

    @PostMapping("/change")
    public Map<String, Object> change(Principal me, @Valid @RequestBody ChangePassword req, HttpServletRequest http) {
        User u = mongo.findById(me.getName(), User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        Runnable succeeded = limited(u.email, http);
        if (!bcrypt.matches(req.currentPassword(), u.passwordHash)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Your current password is wrong");
        }
        succeeded.run();
        Passwords.check(req.newPassword());
        set(u, req.newPassword());
        audit.record(u.id, "password.change", u.id, http.getRemoteAddr());
        return accounts.session(u);
    }

    @PostMapping("/forgot")
    public Map<String, String> forgot(@Valid @RequestBody ForgotPassword req, HttpServletRequest http) {
        String typed = req.email().trim().toLowerCase(Locale.ROOT);
        User u = find(typed);
        limited("forgot:" + (u == null ? typed : u.email), http);
        if (u != null) {
            String code = resets.create(u.id);
            if ("SMS".equals(req.channel()) && u.phoneVerified) otp.text(u.phone, code);
            else mailer.passwordReset(u.email, code);
        }
        return Map.of("message", "If that account exists, a code is on its way");
    }

    @PostMapping("/reset")
    public Map<String, String> reset(@Valid @RequestBody ResetPassword req, HttpServletRequest http) {
        String typed = req.email().trim().toLowerCase(Locale.ROOT);
        User u = find(typed);
        Runnable succeeded = limited("reset:" + (u == null ? typed : u.email), http);
        // Checked before the code, so a weak choice does not use the code up.
        Passwords.check(req.newPassword());
        if (u == null || !resets.redeem(u.id, req.code())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That code is wrong or has expired");
        }
        succeeded.run();
        set(u, req.newPassword());
        audit.record(u.id, "password.reset", u.id, http.getRemoteAddr());
        return Map.of("message", "Password changed");
    }

    /** An email address, a phone number or a username. */
    private User find(String typed) {
        String field = "username", value = typed;
        if (typed.contains("@")) field = "email";
        else if (typed.matches("\\+?[0-9 ]{9,17}")) {
            field = "phone";
            value = Phones.normalize(typed, "KE");
            if (value == null) return null;
        }
        return mongo.findOne(Query.query(Criteria.where(field).is(value)), User.class);
    }

    private Runnable limited(String key, HttpServletRequest http) {
        try {
            return throttle.begin(key, http.getRemoteAddr());
        } catch (LoginThrottle.TooMany e) {
            String wait = e.seconds < 120 ? e.seconds + " seconds" : (e.seconds + 59) / 60 + " minutes";
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again in " + wait);
        }
    }

    private void set(User u, String password) {
        u.passwordHash = bcrypt.encode(password);
        mongo.updateFirst(Query.query(Criteria.where("_id").is(u.id)), Update.update("passwordHash", u.passwordHash), User.class);
        sessions.endAll(u.id);
        otp.notice(u, "Your Brightforth password was changed", "The password on your Brightforth account was just changed. If this was not you, reset it now from the sign-in screen.");
    }
}
