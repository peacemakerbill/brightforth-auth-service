package com.brightforth.auth.user;

import java.nio.charset.StandardCharsets;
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

    /** Returns normally if the person may be signed in. 428 means "ask them for a code". */
    void check(User u, String code) {
        boolean blank = code == null || code.isBlank();
        if (u.totpEnabled) {
            if (blank) throw need("Enter the 6-digit code from your authenticator app, or a backup code");
            if (!authenticator(u, code.trim())) throw wrong();
        } else if (u.loginCode || settings.on("login.code.required")) {
            if (blank) {
                String channel = otp.send(u, "login", otp.channel(u));
                throw need("Enter the code we sent to your " + ("SMS".equals(channel) ? "phone" : "email"));
            }
            if (!otp.redeem(u, "login", code.trim(), null)) throw wrong();
        }
    }

    /** Social sign-in never asks for a one-time code. Someone who set up an authenticator app is still asked for that. */
    void checkSocial(User u, String code) {
        if (u.totpEnabled) check(u, code);
    }

    /** Remembers the device. If the account has been used before, but never from this one, tells the owner. */
    void signedIn(User u, String userAgent, String ip) {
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
