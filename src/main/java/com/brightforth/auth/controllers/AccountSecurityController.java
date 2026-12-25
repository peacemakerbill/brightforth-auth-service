package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import com.brightforth.auth.repositories.MongoThrottleStore;
import com.brightforth.auth.security.Confirm;
import com.brightforth.auth.services.Audit;
import com.brightforth.auth.services.LoginThrottle;
import com.brightforth.auth.services.Otp;
import com.brightforth.auth.services.SecondStep;
import com.brightforth.auth.services.Sessions;
import com.brightforth.auth.utils.Totp;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** What a signed-in person can do about their own verification and two-factor settings. */
@RestController
@RequestMapping("/api/v1/auth/security")
public class AccountSecurityController {
    public record Code(String code) {}
    public record NewEmail(String newEmail, String code) {}
    public record Proof(String password, String code) {}
    public record Preferences(String otpChannel, Boolean loginCode) {}

    private final MongoTemplate mongo;
    private final Otp otp;
    private final SecondStep secondStep;
    private final Audit audit;
    private final LoginThrottle throttle;
    private final Confirm confirm;
    private final Sessions sessions;
    private final org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder bcrypt = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(12);

    public AccountSecurityController(MongoTemplate mongo, Otp otp, SecondStep secondStep, Confirm confirm) {
        this.confirm = confirm;
        this.sessions = new Sessions(mongo);
        this.mongo = mongo; this.otp = otp; this.secondStep = secondStep;
        this.audit = new Audit(mongo);
        this.throttle = new LoginThrottle(new MongoThrottleStore(mongo), java.time.Clock.systemUTC());
    }

    @PostMapping("/verify/{what}/send")
    public Map<String, String> send(Principal me, @PathVariable String what) {
        otp.send(load(me), "verify-" + channel(what), channel(what));
        return Map.of("message", "A code is on its way to your " + what);
    }

    @PostMapping("/verify/{what}/confirm")
    public Map<String, String> confirm(Principal me, @PathVariable String what, @RequestBody Code body) {
        User u = load(me);
        String ch = channel(what);
        boolean sms = "SMS".equals(ch);
        if (!otp.redeem(u, "verify-" + ch, body.code(), sms ? u.phone : u.email)) throw bad("That code is wrong or has expired");
        set(u, new Update().set(sms ? "phoneVerified" : "emailVerified", true));
        return Map.of("message", sms ? "Phone number verified" : "Email verified");
    }

    @PutMapping
    public Map<String, String> preferences(Principal me, @RequestBody Preferences p,
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Confirm-Token", required = false) String proof) {
        User u = load(me);
        boolean turningOff = Boolean.FALSE.equals(p.loginCode()) && u.loginCode;
        if (turningOff) confirm.require(u.id, proof);
        Update up = new Update();
        if (p.otpChannel() != null) {
            if (p.otpChannel().isEmpty()) up.unset("otpChannel");
            else {
                if (!List.of("EMAIL", "SMS").contains(p.otpChannel())) throw bad("Choose EMAIL or SMS");
                if ("SMS".equals(p.otpChannel()) && !u.phoneVerified) throw bad("Verify your phone number first");
                up.set("otpChannel", p.otpChannel());
            }
        }
        if (p.loginCode() != null) up.set("loginCode", p.loginCode());
        if (!up.getUpdateObject().isEmpty()) set(u, up);
        if (turningOff) otp.alert(u, "OTP at sign-in was turned off", "Signing in to your Brightforth account with your password no longer asks for a one-time code. If this was not you, change your password now.");
        return Map.of("message", "Saved");
    }

    @PostMapping("/2fa/setup")
    public Map<String, String> setup(Principal me) {
        User u = load(me);
        if (u.totpEnabled) throw new ResponseStatusException(HttpStatus.CONFLICT, "Two-factor is already on");
        if (!secondStep.authenticatorAvailable(u)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Codes are sent to your email. Authenticator apps are not offered");
        String secret = Totp.newSecret();
        set(u, new Update().set("totpPending", secret));
        String uri = "otpauth://totp/Brightforth:" + URLEncoder.encode(u.email, StandardCharsets.UTF_8) + "?secret=" + secret + "&issuer=Brightforth";
        return Map.of("secret", secret, "uri", uri);
    }

    @PostMapping("/2fa/enable")
    public Map<String, Object> enable(Principal me, @RequestBody Code body, HttpServletRequest http) {
        User u = load(me);
        Runnable ok = limited(u, http);
        if (!secondStep.authenticatorAvailable(u)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Codes are sent to your email. Authenticator apps are not offered");
        if (u.totpEnabled || u.totpPending == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "Start the setup first");
        long step = Totp.match(u.totpPending, body.code(), System.currentTimeMillis() / 1000, 0);
        if (step < 0) throw bad("That code is wrong. Check the time on your phone and try again");
        ok.run();
        List<String> plain = new ArrayList<>(), hashed = new ArrayList<>();
        SecureRandom random = new SecureRandom();
        for (int i = 0; i < 8; i++) {
            byte[] b = new byte[6];
            random.nextBytes(b);
            String c = HexFormat.of().formatHex(b);
            plain.add(c); hashed.add(SecondStep.hash(c));
        }
        set(u, new Update().set("totpSecret", u.totpPending).set("totpEnabled", true).set("totpLastStep", step)
                .set("backupCodes", hashed).unset("totpPending"));
        audit.record(u.id, "2fa.enable", u.id, http.getRemoteAddr());
        otp.alert(u, "An authenticator app was added", "An authenticator app was just set up on your Brightforth account. If this was not you, change your password now.");
        return Map.of("backupCodes", plain);
    }

    @PostMapping("/2fa/disable")
    public Map<String, String> disable(Principal me, @RequestBody Code body, HttpServletRequest http) {
        User u = load(me);
        Runnable ok = limited(u, http);
        if (!u.totpEnabled) throw new ResponseStatusException(HttpStatus.CONFLICT, "Two-factor is not on");
        if (body.code() == null || !secondStep.authenticator(u, body.code().trim())) throw bad("That code is wrong");
        ok.run();
        set(u, new Update().set("totpEnabled", false).unset("totpSecret").unset("backupCodes"));
        audit.record(u.id, "2fa.disable", u.id, http.getRemoteAddr());
        otp.alert(u, "Your authenticator app was removed", "Two-factor sign-in was just turned off on your Brightforth account. If this was not you, change your password now.");
        return Map.of("message", "Two-factor is off");
    }

    @GetMapping("/activity")
    public List<Map<String, Object>> activity(Principal me) {
        return audit.forUser(me.getName());
    }

    @PostMapping("/email/start")
    public Map<String, String> emailStart(Principal me, @RequestBody NewEmail body,
            @org.springframework.web.bind.annotation.RequestHeader(value = "X-Confirm-Token", required = false) String proof) {
        User u = load(me);
        String email = address(body);
        confirm.require(u.id, proof);
        if (email.equals(u.email)) throw bad("That is already your email address");
        if (mongo.exists(Query.query(Criteria.where("email").is(email)), User.class)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That email is already used by another account");
        }
        otp.send(to(u, email), "email-change", "EMAIL");
        return Map.of("message", "We sent a code to " + email);
    }

    @PostMapping("/email/confirm")
    public Map<String, String> emailConfirm(Principal me, @RequestBody NewEmail body, HttpServletRequest http) {
        User u = load(me);
        String email = address(body);
        if (body.code() == null || !otp.redeem(to(u, email), "email-change", body.code().trim(), email)) throw bad("That code is wrong or has expired");
        set(u, new Update().set("email", email).set("emailVerified", true));
        audit.record(u.id, "email.change", u.id, http.getRemoteAddr());
        otp.alert(u, "Your Brightforth email address was changed", "The email on your Brightforth account was changed to " + email + ". If this was not you, contact support now.");
        return Map.of("message", "Your email address is now " + email);
    }

    private static String address(NewEmail body) {
        String email = body.newEmail() == null ? "" : body.newEmail().trim().toLowerCase(java.util.Locale.ROOT);
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) throw bad("Enter a valid email address");
        return email;
    }

    private static User to(User u, String email) {
        User t = new User();
        t.id = u.id;
        t.email = email;
        return t;
    }

    @GetMapping("/sessions")
    public List<Map<String, Object>> sessions(Principal me) {
        return sessions.list(me.getName());
    }

    @DeleteMapping("/sessions/{id}")
    public Map<String, String> revoke(Principal me, @PathVariable String id) {
        if (!sessions.revoke(me.getName(), id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "That session has already ended");
        return Map.of("message", "Signed out on that device");
    }

    @PostMapping("/confirm")
    public Map<String, String> confirm(Principal me, @RequestBody Proof body, HttpServletRequest http) {
        User u = load(me);
        Runnable ok = limited(u, http);
        verifyProof(u, body);
        ok.run();
        return Map.of("token", confirm.issue(u.id));
    }

    private void verifyProof(User u, Proof body) {
        // proof:start
        if (body.password() == null || !bcrypt.matches(body.password(), u.passwordHash)) throw bad("That password is wrong");
        if (u.totpEnabled && (body.code() == null || !secondStep.authenticator(u, body.code().trim()))) throw bad("Enter a valid code from your authenticator app");
        // proof:end
    }

    private Runnable limited(User u, HttpServletRequest http) {
        try {
            return throttle.begin("2fa:" + u.id, http.getRemoteAddr());
        } catch (LoginThrottle.TooMany e) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again later");
        }
    }

    private void set(User u, Update up) {
        mongo.updateFirst(Query.query(Criteria.where("_id").is(u.id)), up, User.class);
    }

    private static String channel(String what) {
        return switch (what) {
            case "email" -> "EMAIL";
            case "phone" -> "SMS";
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
    }

    private User load(Principal me) {
        User u = mongo.findById(me.getName(), User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        return u;
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
