package com.brightforth.auth.user;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class AuthController {
    public record Register(@NotBlank String name, @NotBlank @Email String email,
                           @NotBlank @Pattern(regexp = "\\+?\\d{9,15}", message = "must be a phone number") String phone,
                           @NotBlank @Size(min = 10, max = 72) String password) {}
    public record Login(@NotBlank String email, @NotBlank String password) {}
    public record Kyc(@NotBlank @Pattern(regexp = "NATIONAL_ID|PASSPORT|DRIVING_LICENCE") String idType,
                      @NotBlank String idNumber, @NotBlank String country,
                      @NotBlank String documentUrl, @NotBlank String selfieUrl) {}
    public record Decision(boolean approve) {}

    private final MongoTemplate mongo;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(12);
    private final SecretKey jwtKey;
    private final String pepper, adminEmail, adminPassword;

    public AuthController(MongoTemplate mongo, @Value("${jwt.secret}") String secret,
                          @Value("${kyc.hash-pepper}") String pepper,
                          @Value("${admin.email}") String adminEmail, @Value("${admin.password}") String adminPassword) {
        if (pepper.length() < 32) throw new IllegalStateException("KYC_HASH_PEPPER must be at least 32 characters");
        this.mongo = mongo;
        this.jwtKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret.trim()));
        this.pepper = pepper; this.adminEmail = adminEmail; this.adminPassword = adminPassword;
    }

    @PostConstruct
    void firstAdmin() {
        if (adminEmail.isBlank() || adminPassword.isBlank()) return;
        if (mongo.exists(Query.query(Criteria.where("role").is("ADMIN")), User.class)) return;
        User u = new User();
        u.email = adminEmail.toLowerCase(Locale.ROOT); u.phone = "admin"; u.name = "Administrator";
        u.passwordHash = bcrypt.encode(adminPassword); u.role = "ADMIN"; u.kycStatus = "VERIFIED";
        mongo.insert(u);
    }

    @PostMapping("/api/v1/auth/register")
    public Map<String, Object> register(@Valid @RequestBody Register req) {
        User u = new User();
        u.name = req.name(); u.email = req.email().toLowerCase(Locale.ROOT); u.phone = req.phone();
        u.passwordHash = bcrypt.encode(req.password());
        return session(mongo.insert(u));
    }

    @PostMapping("/api/v1/auth/login")
    public Map<String, Object> login(@Valid @RequestBody Login req) {
        User u = mongo.findOne(Query.query(Criteria.where("email").is(req.email().toLowerCase(Locale.ROOT))), User.class);
        if (u == null) throw bad();
        if (u.lockedUntil != null && u.lockedUntil.isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again in 15 minutes");
        }
        if (!bcrypt.matches(req.password(), u.passwordHash)) {
            if (++u.failedLogins >= 5) {
                u.failedLogins = 0;
                u.lockedUntil = Instant.now().plus(Duration.ofMinutes(15));
            }
            mongo.save(u);
            throw bad();
        }
        u.failedLogins = 0; u.lockedUntil = null;
        return session(mongo.save(u));
    }

    @GetMapping("/api/v1/auth/me")
    public Map<String, Object> me(Principal me) {
        return view(load(me.getName()));
    }

    @PostMapping("/api/v1/kyc")
    public Map<String, Object> kyc(Principal me, @Valid @RequestBody Kyc req) {
        User u = load(me.getName());
        if ("VERIFIED".equals(u.kycStatus) || "PENDING".equals(u.kycStatus)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Your verification is already " + u.kycStatus.toLowerCase(Locale.ROOT));
        }
        u.idType = req.idType();
        u.idHash = hash(req.country() + ":" + req.idType() + ":" + req.idNumber().replaceAll("[^A-Za-z0-9]", ""));
        u.documentUrl = req.documentUrl(); u.selfieUrl = req.selfieUrl(); u.kycStatus = "PENDING";
        // The unique index on idHash rejects a second account using the same document.
        return view(mongo.save(u));
    }

    @PostMapping("/api/v1/sponsor-applications")
    public Map<String, Object> applySponsor(Principal me) {
        User u = load(me.getName());
        if (!"VERIFIED".equals(u.kycStatus)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Verify your identity first");
        if ("APPROVED".equals(u.sponsorStatus)) return view(u);
        u.sponsorStatus = "PENDING";
        return view(mongo.save(u));
    }

    @GetMapping("/api/v1/admin/kyc")
    public List<User> kycQueue() {
        Query q = Query.query(Criteria.where("kycStatus").is("PENDING")).limit(200);
        q.fields().exclude("passwordHash", "idHash");
        return mongo.find(q, User.class);
    }

    @PostMapping("/api/v1/admin/kyc/{id}/decision")
    public Map<String, Object> decideKyc(@PathVariable String id, @RequestBody Decision d) {
        User u = load(id);
        if (!"PENDING".equals(u.kycStatus)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Nothing pending for this user");
        u.kycStatus = d.approve() ? "VERIFIED" : "REJECTED";
        if (!d.approve()) u.idHash = null;
        return view(mongo.save(u));
    }

    @PostMapping("/api/v1/admin/sponsors/{id}/decision")
    public Map<String, Object> decideSponsor(@PathVariable String id, @RequestBody Decision d) {
        User u = load(id);
        if (!"PENDING".equals(u.sponsorStatus)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Nothing pending for this user");
        u.sponsorStatus = d.approve() ? "APPROVED" : "REJECTED";
        return view(mongo.save(u));
    }

    @GetMapping("/internal/users/{id}")
    public Map<String, Object> internalUser(@PathVariable String id) {
        return view(load(id));
    }

    private User load(String id) {
        User u = mongo.findById(id, User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        return u;
    }

    private ResponseStatusException bad() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong email or password");
    }

    private Map<String, Object> view(User u) {
        return Map.of("id", u.id, "name", u.name, "email", u.email, "role", u.role,
                "kycStatus", u.kycStatus, "sponsorStatus", u.sponsorStatus);
    }

    private Map<String, Object> session(User u) {
        String token = Jwts.builder().subject(u.id).claim("role", u.role).issuedAt(new Date())
                .expiration(Date.from(Instant.now().plus(Duration.ofHours(2)))).signWith(jwtKey).compact();
        return Map.of("token", token, "user", view(u));
    }

    private String hash(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(pepper.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.toUpperCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
