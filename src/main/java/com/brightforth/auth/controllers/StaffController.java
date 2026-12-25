package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import com.brightforth.auth.security.Roles;
import com.brightforth.auth.services.Audit;
import com.brightforth.auth.services.Mailer;
import com.brightforth.auth.services.PasswordResets;
import com.brightforth.auth.services.Pictures;
import com.brightforth.auth.services.Sessions;
import com.brightforth.auth.services.Settings;
import com.brightforth.auth.utils.Phones;
import com.brightforth.auth.utils.Usernames;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** User management and platform settings. SecurityConfig restricts these paths by role. */
@RestController
@RequestMapping("/api/v1/admin")
public class StaffController {
    public record NewUser(@NotBlank @Size(max = 60) String firstName, @NotBlank @Size(max = 60) String lastName,
                          @NotBlank @Email String email, @NotBlank String phone,
                          @NotBlank @Pattern(regexp = "[A-Z]{2}", message = "must be a country code") String country,
                          String role, String password) {}
    public record EditUser(@Size(max = 60) String firstName, @Size(max = 60) String middleName, @Size(max = 60) String lastName,
                           @Email String email, String phone,
                           @Pattern(regexp = "[A-Z]{2}", message = "must be a country code") String country,
                           @Size(max = 160) String address1, @Size(max = 160) String address2,
                           @Size(max = 80) String city, @Size(max = 80) String region,
                           @Size(max = 20) String postalCode,
                           @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}", message = "must look like 1998-07-24") String dateOfBirth) {}
    public record RoleChange(@NotBlank String role) {}
    public record StatusChange(@NotBlank String status, @Size(max = 500) String reason, Integer days) {}
    public record Verification(String kycStatus, String sponsorStatus) {}
    public record NewPassword(@NotBlank @Size(min = 10, max = 72) String password) {}
    public record Value_(Object value) {}

    private final MongoTemplate mongo;
    private final Settings settings;
    private final Sessions sessions;
    private final Audit audit;
    private final PasswordResets resets;
    private final Mailer mailer;
    private final Pictures pictures;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(12);

    public StaffController(MongoTemplate mongo, Settings settings, Pictures pictures,
                           @Value("${mail.host:}") String mailHost, @Value("${mail.port:587}") int mailPort,
                           @Value("${mail.username:}") String mailUser, @Value("${mail.password:}") String mailPassword,
                           @Value("${mail.from:no-reply@brightforth.local}") String mailFrom,
                           @Value("${mail.log-codes:false}") boolean mailLogCodes) {
        this.mongo = mongo;
        this.settings = settings;
        this.pictures = pictures;
        this.sessions = new Sessions(mongo);
        this.audit = new Audit(mongo);
        this.resets = new PasswordResets(mongo);
        this.mailer = new Mailer(mailHost, mailPort, mailUser, mailPassword, mailFrom, mailLogCodes);
    }

    @GetMapping("/users")
    public Map<String, Object> list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String role,
                                    @RequestParam(defaultValue = "") String status,
                                    @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        List<Criteria> all = new ArrayList<>();
        if (!q.isBlank()) {
            String like = java.util.regex.Pattern.quote(q.trim());
            all.add(new Criteria().orOperator(Criteria.where("name").regex(like, "i"), Criteria.where("email").regex(like, "i"),
                    Criteria.where("phone").regex(like, "i"), Criteria.where("username").regex(like, "i")));
        }
        if (!role.isBlank()) all.add(Criteria.where("role").is(role));
        if ("ACTIVE".equals(status)) all.add(Criteria.where("status").in("ACTIVE", null));
        else if (!status.isBlank()) all.add(Criteria.where("status").is(status));
        Query query = all.isEmpty() ? new Query() : Query.query(new Criteria().andOperator(all));
        long total = mongo.count(query, User.class);
        int p = Math.max(0, page), s = Math.min(100, Math.max(1, size));
        query.with(Sort.by(Sort.Direction.DESC, "_id")).skip((long) p * s).limit(s);
        List<Map<String, Object>> items = mongo.find(query, User.class).stream().map(StaffController::view).toList();
        pictures.addTo(items);
        return Map.of("items", items, "total", total, "page", p, "size", s);
    }

    @GetMapping("/users/{id}")
    public Map<String, Object> one(@PathVariable String id) {
        Map<String, Object> v = view(load(id));
        pictures.addTo(List.of(v));
        return v;
    }

    @GetMapping("/stats")
    public Map<String, Object> stats() {
        Map<String, Object> roles = new LinkedHashMap<>();
        for (String r : Roles.ALL) roles.put(r, mongo.count(Query.query(Criteria.where("role").is(r)), User.class));
        Map<String, Object> statuses = new LinkedHashMap<>();
        for (String s : Roles.STATUSES) {
            Criteria c = "ACTIVE".equals(s) ? Criteria.where("status").in("ACTIVE", null) : Criteria.where("status").is(s);
            statuses.put(s, mongo.count(Query.query(c), User.class));
        }
        return Map.of("total", mongo.count(new Query(), User.class), "roles", roles, "statuses", statuses,
                "kycPending", mongo.count(Query.query(Criteria.where("kycStatus").is("PENDING")), User.class),
                "sponsorPending", mongo.count(Query.query(Criteria.where("sponsorStatus").is("PENDING")), User.class));
    }

    @PostMapping("/users")
    public Map<String, Object> create(Principal me, @Valid @RequestBody NewUser req, HttpServletRequest http) {
        User u = new User();
        u.email = req.email().toLowerCase(Locale.ROOT);
        u.phone = phone(req.phone(), req.country());
        unique("email", u.email, null);
        unique("phone", u.phone, null);
        u.firstName = req.firstName().trim(); u.lastName = req.lastName().trim();
        u.name = u.firstName + " " + u.lastName;
        u.country = req.country();
        u.role = req.role() == null || req.role().isBlank() ? "USER" : oneOf(req.role(), Roles.ALL);
        if ("SPONSOR".equals(u.role)) u.sponsorStatus = "APPROVED";
        for (int i = 0; i < 20 && u.username == null; i++) {
            String candidate = Usernames.generate(u.firstName, null, u.lastName);
            if (!mongo.exists(Query.query(Criteria.where("username").is(candidate)), User.class)) u.username = candidate;
        }
        boolean invite = req.password() == null || req.password().isBlank();
        if (!invite && (req.password().length() < 10 || req.password().length() > 72)) {
            throw bad("The password must be 10 to 72 characters");
        }
        u.passwordHash = bcrypt.encode(invite ? randomPassword() : req.password());
        User saved = mongo.insert(u);
        if (invite) mailer.invite(saved.email, resets.create(saved.id));
        audit.record(me.getName(), "user.create:" + saved.role, saved.id, http.getRemoteAddr());
        return view(saved);
    }

    @PutMapping("/users/{id}")
    public Map<String, Object> edit(Principal me, @PathVariable String id, @Valid @RequestBody EditUser req, HttpServletRequest http) {
        User u = load(id);
        if (given(req.email())) {
            String email = req.email().toLowerCase(Locale.ROOT);
            if (!email.equals(u.email)) { unique("email", email, id); u.email = email; emailChanged(u); }
        }
        if (given(req.phone()) && !req.phone().equals(u.phone)) {
            String p = phone(req.phone(), given(req.country()) ? req.country() : u.country);
            if (!p.equals(u.phone)) { unique("phone", p, id); u.phone = p; phoneChanged(u); }
        }
        if (given(req.firstName())) u.firstName = req.firstName().trim();
        if (req.middleName() != null) u.middleName = req.middleName().isBlank() ? null : req.middleName().trim();
        if (given(req.lastName())) u.lastName = req.lastName().trim();
        if (given(req.firstName()) || req.middleName() != null || given(req.lastName())) {
            u.name = java.util.stream.Stream.of(u.firstName, u.middleName, u.lastName)
                    .filter(x -> x != null).collect(java.util.stream.Collectors.joining(" "));
        }
        if (given(req.country())) u.country = req.country();
        if (given(req.address1())) u.address1 = req.address1().trim();
        if (req.address2() != null) u.address2 = req.address2().isBlank() ? null : req.address2().trim();
        if (given(req.city())) u.city = req.city().trim();
        if (given(req.region())) u.region = req.region().trim();
        if (given(req.postalCode())) u.postalCode = req.postalCode().trim();
        if (given(req.dateOfBirth())) u.dateOfBirth = req.dateOfBirth();
        audit.record(me.getName(), "user.edit", id, http.getRemoteAddr());
        return view(mongo.save(u));
    }

    private void emailChanged(User u) {
        u.emailVerified = false;
        // hook:email-changed
    }

    private void phoneChanged(User u) {
        u.phoneVerified = false;
        // hook:phone-changed
    }

    @PutMapping("/users/{id}/role")
    public Map<String, Object> role(Principal me, @PathVariable String id, @Valid @RequestBody RoleChange req, HttpServletRequest http) {
        notSelf(me, id, "change your own role");
        User u = load(id);
        String before = u.role;
        u.role = oneOf(req.role(), Roles.ALL);
        if ("SPONSOR".equals(u.role)) u.sponsorStatus = "APPROVED";
        else if ("SPONSOR".equals(before) && "USER".equals(u.role)) u.sponsorStatus = "NONE";
        mongo.save(u);
        sessions.endAll(id);
        audit.record(me.getName(), "user.role:" + u.role, id, http.getRemoteAddr());
        return view(u);
    }

    @PutMapping("/users/{id}/status")
    public Map<String, Object> status(Principal me, @PathVariable String id, @Valid @RequestBody StatusChange req, HttpServletRequest http) {
        notSelf(me, id, "change your own account status");
        User u = load(id);
        u.status = oneOf(req.status(), Roles.STATUSES);
        u.statusReason = "ACTIVE".equals(u.status) || !given(req.reason()) ? null : req.reason().trim();
        u.suspendedUntil = "SUSPENDED".equals(u.status) && req.days() != null && req.days() > 0
                ? Date.from(Instant.now().plus(Duration.ofDays(Math.min(req.days(), 3650)))) : null;
        mongo.save(u);
        if (!"ACTIVE".equals(u.status)) sessions.endAll(id);
        audit.record(me.getName(), "user.status:" + u.status, id, http.getRemoteAddr());
        return view(u);
    }

    @PutMapping("/users/{id}/verification")
    public Map<String, Object> verification(Principal me, @PathVariable String id, @RequestBody Verification req, HttpServletRequest http) {
        User u = load(id);
        if (given(req.kycStatus())) {
            u.kycStatus = oneOf(req.kycStatus(), List.of("NONE", "PENDING", "VERIFIED", "REJECTED"));
            if ("NONE".equals(u.kycStatus) || "REJECTED".equals(u.kycStatus)) u.idHash = null;
        }
        if (given(req.sponsorStatus())) {
            u.sponsorStatus = oneOf(req.sponsorStatus(), List.of("NONE", "PENDING", "APPROVED", "REJECTED"));
            boolean approved = "APPROVED".equals(u.sponsorStatus);
            if (approved && "USER".equals(u.role)) u.role = "SPONSOR";
            else if (!approved && "SPONSOR".equals(u.role)) u.role = "USER";
        }
        audit.record(me.getName(), "user.verification:" + u.kycStatus + "/" + u.sponsorStatus, id, http.getRemoteAddr());
        return view(mongo.save(u));
    }

    @PutMapping("/users/{id}/password")
    public Map<String, String> password(Principal me, @PathVariable String id, @Valid @RequestBody NewPassword req, HttpServletRequest http) {
        User u = load(id);
        u.passwordHash = bcrypt.encode(req.password());
        mongo.save(u);
        sessions.endAll(id);
        audit.record(me.getName(), "user.password.set", id, http.getRemoteAddr());
        return Map.of("message", "Password changed and the user was signed out everywhere");
    }

    @PostMapping("/users/{id}/password-reset")
    public Map<String, String> passwordReset(Principal me, @PathVariable String id, HttpServletRequest http) {
        User u = load(id);
        mailer.passwordReset(u.email, resets.create(id));
        audit.record(me.getName(), "user.password.reset-code", id, http.getRemoteAddr());
        return Map.of("message", "A reset code was sent to " + u.email);
    }

    @PostMapping("/users/{id}/logout")
    public Map<String, String> logout(Principal me, @PathVariable String id, HttpServletRequest http) {
        load(id);
        sessions.endAll(id);
        audit.record(me.getName(), "user.logout", id, http.getRemoteAddr());
        return Map.of("message", "Signed out on every device");
    }

    @DeleteMapping("/users/{id}/2fa")
    public Map<String, String> resetTwoFactor(Principal me, @PathVariable String id, HttpServletRequest http) {
        User u = load(id);
        u.totpEnabled = false; u.totpSecret = null; u.totpPending = null; u.backupCodes = null;
        mongo.save(u);
        sessions.endAll(id);
        audit.record(me.getName(), "user.2fa.reset", id, http.getRemoteAddr());
        return Map.of("message", "Two-factor was reset. They can set it up again after signing in");
    }

    @PutMapping("/users/{id}/otp-channel")
    public Map<String, Object> otpChannel(Principal me, @PathVariable String id, @RequestBody Map<String, String> body, HttpServletRequest http) {
        User u = load(id);
        String c = body.getOrDefault("channel", "");
        u.otpChannel = c.isEmpty() ? null : oneOf(c, List.of("EMAIL", "SMS"));
        audit.record(me.getName(), "user.otp-channel:" + c, id, http.getRemoteAddr());
        return view(mongo.save(u));
    }

    @DeleteMapping("/users/{id}")
    public Map<String, String> delete(Principal me, @PathVariable String id, HttpServletRequest http) {
        notSelf(me, id, "delete your own account here");
        User u = load(id);
        mongo.remove(u);
        sessions.endAll(id);
        audit.record(me.getName(), "user.delete", id, http.getRemoteAddr());
        return Map.of("message", "Account deleted");
    }

    @GetMapping("/sponsors")
    public List<Map<String, Object>> sponsorQueue() {
        Query q = Query.query(Criteria.where("sponsorStatus").is("PENDING")).limit(200);
        List<Map<String, Object>> rows = mongo.find(q, User.class).stream().map(StaffController::view).toList();
        pictures.addTo(rows);
        return rows;
    }

    @GetMapping("/settings")
    public List<Map<String, Object>> settings() {
        return settings.describe();
    }

    @PutMapping("/settings/{key}")
    public List<Map<String, Object>> setting(Principal me, @PathVariable String key, @RequestBody Value_ body, HttpServletRequest http) {
        settings.set(key, body.value());
        audit.record(me.getName(), "setting.change", key + "=" + body.value(), http.getRemoteAddr());
        return settings.describe();
    }

    @DeleteMapping("/settings/{key}")
    public List<Map<String, Object>> resetSetting(Principal me, @PathVariable String key, HttpServletRequest http) {
        settings.reset(key);
        audit.record(me.getName(), "setting.reset", key, http.getRemoteAddr());
        return settings.describe();
    }

    private User load(String id) {
        User u = mongo.findById(id, User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        return u;
    }

    private void unique(String field, String value, String exceptId) {
        Criteria c = Criteria.where(field).is(value);
        if (exceptId != null) c = c.and("_id").ne(exceptId);
        if (mongo.exists(Query.query(c), User.class)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That " + field + " is already registered");
        }
    }

    private static String phone(String raw, String country) {
        String e164 = Phones.normalize(raw, country == null ? "KE" : country);
        if (e164 == null) throw bad("That phone number is not valid. Include the country code, like +254712345678");
        return e164;
    }

    private static void notSelf(Principal me, String id, String what) {
        if (me.getName().equals(id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "You cannot " + what + ". Ask another admin");
    }

    private static String oneOf(String value, List<String> allowed) {
        if (!allowed.contains(value)) throw bad("Choose one of: " + String.join(", ", allowed));
        return value;
    }

    private static boolean given(String s) {
        return s != null && !s.isBlank();
    }

    private static ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private static String randomPassword() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    private static Map<String, Object> view(User u) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", u.id); v.put("name", u.name); v.put("username", u.username);
        v.put("firstName", u.firstName); v.put("middleName", u.middleName); v.put("lastName", u.lastName);
        v.put("email", u.email); v.put("phone", u.phone); v.put("country", u.country);
        v.put("address1", u.address1); v.put("address2", u.address2); v.put("city", u.city);
        v.put("region", u.region); v.put("postalCode", u.postalCode); v.put("dateOfBirth", u.dateOfBirth);
        v.put("role", u.role); v.put("status", u.status == null ? "ACTIVE" : u.status);
        v.put("statusReason", u.statusReason); v.put("suspendedUntil", u.suspendedUntil);
        v.put("kycStatus", u.kycStatus); v.put("sponsorStatus", u.sponsorStatus);
        return v;
    }
}
