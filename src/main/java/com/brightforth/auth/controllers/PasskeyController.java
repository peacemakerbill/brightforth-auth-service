package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import com.brightforth.auth.services.Audit;
import com.brightforth.auth.services.SecondStep;
import com.mongodb.client.model.IndexOptions;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.Principal;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.server.ResponseStatusException;

/** Passkeys (WebAuthn, ES256, no attestation). The browser hands over the public key in SPKI form. */
@RestController
@RequestMapping("/api/v1/auth")
public class PasskeyController {
    public record NewPasskey(String id, String publicKey, String clientDataJSON, String name) {}
    public record Assertion(String id, String authenticatorData, String clientDataJSON, String signature) {}

    private static final String KEYS = "passkeys", CHALLENGES = "passkey_challenges";
    private static final SecureRandom RANDOM = new SecureRandom();
    private final MongoTemplate mongo;
    private final SecondStep secondStep;
    private final AuthController accounts;
    private final Audit audit;
    private final String rpId;
    private final CorsConfiguration origins = new CorsConfiguration();

    public PasskeyController(MongoTemplate mongo, SecondStep secondStep, AuthController accounts,
                             @Value("${passkey.rp-id:localhost}") String rpId,
                             @Value("${app.allowed-origins:http://localhost:*}") List<String> allowed) {
        this.mongo = mongo; this.secondStep = secondStep; this.accounts = accounts; this.rpId = rpId;
        this.audit = new Audit(mongo);
        origins.setAllowedOriginPatterns(allowed);
        mongo.getCollection(CHALLENGES).createIndex(new Document("expiresAt", 1), new IndexOptions().expireAfter(0L, TimeUnit.SECONDS));
    }

    @PostMapping("/security/passkeys/options")
    public Map<String, String> registerOptions(Principal me) {
        return Map.of("challenge", challenge("register:" + me.getName()), "rpId", rpId, "userId", me.getName());
    }

    @PostMapping("/security/passkeys")
    public Map<String, String> register(Principal me, @RequestBody NewPasskey req, HttpServletRequest http) {
        clientData(req.clientDataJSON(), "webauthn.create", "register:" + me.getName());
        try {
            key(req.publicKey());
        } catch (GeneralSecurityException | RuntimeException e) {
            throw bad("That passkey type is not supported");
        }
        if (req.id() == null || req.id().isBlank() || req.id().length() > 1400) throw bad("Invalid passkey");
        String name = req.name() == null || req.name().isBlank() ? "Passkey" : req.name();
        mongo.insert(new Document("_id", req.id()).append("userId", me.getName()).append("publicKey", req.publicKey())
                .append("name", name).append("createdAt", new Date()), KEYS);
        audit.record(me.getName(), "passkey.add", me.getName(), http.getRemoteAddr());
        return Map.of("message", "Passkey added");
    }

    @GetMapping("/security/passkeys")
    public List<Map<String, Object>> list(Principal me) {
        return mongo.find(Query.query(Criteria.where("userId").is(me.getName())), Document.class, KEYS).stream()
                .map(d -> Map.<String, Object>of("id", d.getString("_id"), "name", d.getString("name"))).toList();
    }

    @DeleteMapping("/security/passkeys/{id}")
    public Map<String, String> remove(Principal me, @PathVariable String id) {
        mongo.remove(Query.query(Criteria.where("_id").is(id).and("userId").is(me.getName())), KEYS);
        return Map.of("message", "Passkey removed");
    }

    @PostMapping("/passkey/options")
    public Map<String, String> loginOptions() {
        return Map.of("challenge", challenge("login"), "rpId", rpId);
    }

    @PostMapping("/passkey/login")
    public Map<String, Object> login(@RequestBody Assertion req, HttpServletRequest http) {
        byte[] client = clientData(req.clientDataJSON(), "webauthn.get", "login");
        Document stored = req.id() == null ? null : mongo.findById(req.id(), Document.class, KEYS);
        if (stored == null) throw refused();
        try {
            byte[] auth = decode(req.authenticatorData());
            if (auth.length < 37 || !Arrays.equals(Arrays.copyOf(auth, 32), sha256(rpId.getBytes(StandardCharsets.UTF_8)))) throw refused();
            // Bit 0: the person was present. Bit 2: they were verified with a fingerprint, face or PIN.
            if ((auth[32] & 0x05) != 0x05) throw refused();
            Signature s = Signature.getInstance("SHA256withECDSA");
            s.initVerify(key(stored.getString("publicKey")));
            s.update(auth);
            s.update(sha256(client));
            if (!s.verify(decode(req.signature()))) throw refused();
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw refused();
        }
        User u = mongo.findById(stored.getString("userId"), User.class);
        if (u == null) throw refused();
        AuthController.requireActive(u);
        secondStep.signedIn(u, http.getHeader("User-Agent"), http.getRemoteAddr());
        return accounts.session(u);
    }

    private String challenge(String purpose) {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        String c = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        mongo.insert(new Document("_id", c).append("purpose", purpose).append("expiresAt", Date.from(Instant.now().plusSeconds(300))), CHALLENGES);
        return c;
    }

    /** Checks type, origin and that the challenge is one we issued for this purpose. A challenge works once. */
    private byte[] clientData(String encoded, String type, String purpose) {
        try {
            byte[] raw = decode(encoded);
            Map<String, Object> c = JsonParserFactory.getJsonParser().parseMap(new String(raw, StandardCharsets.UTF_8));
            if (!type.equals(c.get("type")) || origins.checkOrigin(String.valueOf(c.get("origin"))) == null) throw refused();
            long used = mongo.remove(Query.query(Criteria.where("_id").is(String.valueOf(c.get("challenge")))
                    .and("purpose").is(purpose).and("expiresAt").gt(new Date())), CHALLENGES).getDeletedCount();
            if (used != 1) throw refused();
            return raw;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException e) {
            throw refused();
        }
    }

    private static PublicKey key(String spki) throws GeneralSecurityException {
        return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(decode(spki)));
    }

    private static byte[] decode(String s) {
        if (s == null) throw new IllegalArgumentException("missing");
        return Base64.getUrlDecoder().decode(s);
    }

    private static byte[] sha256(byte[] b) throws GeneralSecurityException {
        return MessageDigest.getInstance("SHA-256").digest(b);
    }

    private static ResponseStatusException refused() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "That passkey could not be verified");
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
