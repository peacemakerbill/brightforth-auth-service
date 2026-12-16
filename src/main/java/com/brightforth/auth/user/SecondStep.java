package com.brightforth.auth.user;

import com.brightforth.auth.config.StepRequired;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** The step after the password: an authenticator code if they set one up, otherwise a one-time code if asked for. */
@Component
public class SecondStep {
    private final MongoTemplate mongo;
    private final Settings settings;
    private final Otp otp;

    public SecondStep(MongoTemplate mongo, Settings settings, Otp otp) {
        this.mongo = mongo; this.settings = settings; this.otp = otp;
    }

    boolean required(User u) {
        return u.totpEnabled || u.loginCode || settings.on("login.code.required");
    }

    /**
     * Returns normally if the person may be signed in. Otherwise 428, with the ways they can finish signing in.
     * method is what they picked: "otp" or "totp". With no choice, the authenticator app comes first if they have one.
     */
    void check(User u, String code, String method) {
        if (!required(u)) return;
        boolean blank = code == null || code.isBlank();
        if (u.totpEnabled && !"otp".equals(method)) {
            if (blank) throw need(u, "totp", "Enter the 6-digit code from your authenticator app, or a backup code", Map.of());
            if (!authenticator(u, code.trim())) throw wrong();
        } else {
            if (blank) {
                String channel = otp.send(u, "login", otp.channel(u));
                throw need(u, "otp", "Enter the code we sent to your " + ("SMS".equals(channel) ? "phone" : "email"), Map.of());
            }
            if (!otp.redeem(u, "login", code.trim(), null)) throw wrong();
        }
    }

    StepRequired need(User u, String method, String message, Map<String, Object> extra) {
        List<String> methods = new ArrayList<>();
        if (u.totpEnabled) methods.add("totp");
        methods.add("otp");
        if (mongo.exists(Query.query(Criteria.where("userId").is(u.id).and("expiresAt").gt(new Date())), "sessions")) methods.add("prompt");
        Map<String, Object> body = new LinkedHashMap<>(extra);
        body.put("message", message);
        body.put("method", method);
        body.put("methods", methods);
        return new StepRequired(body);
    }

    /** Called for password sign-in only; social sign-in asks for no code. Below: remembering devices. */

    /** Remembers the device. If the account has been used before, but never from this one, tells the owner. */
    void signedIn(User u, String userAgent, String ip) {
        new Audit(mongo).record(u.id, "sign-in", u.id, ip);
        String agent = userAgent == null ? "unknown" : userAgent;
        String id = u.id + ":" + hash(agent);
        boolean known = mongo.exists(Query.query(Criteria.where("_id").is(id)), "known_devices");
        if (known) return;
        boolean any = mongo.exists(Query.query(Criteria.where("userId").is(u.id)), "known_devices");
        mongo.upsert(Query.query(Criteria.where("_id").is(id)), Update.update("userId", u.id), "known_devices");
        if (any && settings.on("alerts.new-device")) {
            otp.notice(u, "New sign-in to your Brightforth account", "Your account was just used from a new device.\n\nDevice: " + agent
                    + "\nAddress: " + ip + "\n\nIf this was not you, change your password and sign that device out from Profile, Security.");
        }
    }

    boolean authenticator(User u, String code) {
        long step = Totp.match(u.totpSecret, code, System.currentTimeMillis() / 1000, u.totpLastStep);
        if (step >= 0) {
            return mongo.updateFirst(Query.query(Criteria.where("_id").is(u.id).and("totpLastStep").lt(step)),
                    Update.update("totpLastStep", step), User.class).getModifiedCount() == 1;
        }
        String h = hash(code);
        return mongo.updateFirst(Query.query(Criteria.where("_id").is(u.id).and("backupCodes").is(h)),
                new Update().pull("backupCodes", h), User.class).getModifiedCount() == 1;
    }

    boolean setupRequired(User u) {
        return !"USER".equals(u.role) && !"SPONSOR".equals(u.role) && !u.totpEnabled && settings.on("staff.2fa.required");
    }

    /** Staff powers are withheld until two-factor is on. */
    String effectiveRole(User u) {
        return setupRequired(u) ? "USER" : u.role;
    }

    static String hash(String code) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(code.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ResponseStatusException need(String message) {
        return new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED, message);
    }

    private static ResponseStatusException wrong() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "That code is wrong or has expired");
    }
}
