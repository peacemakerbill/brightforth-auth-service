package com.brightforth.auth.user;

import io.jsonwebtoken.Jwts;
import com.brightforth.auth.config.JwtKeys;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.annotation.PostConstruct;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.security.PrivateKey;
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
    public record Register(@NotBlank @Size(max = 60) String firstName, @Size(max = 60) String middleName,
                           @NotBlank @Size(max = 60) String lastName,
                           @NotBlank @Email String email,
                           @NotBlank @Pattern(regexp = "\\+?\\d{9,15}", message = "must be a phone number") String phone,
                           @NotBlank @Size(min = 10, max = 72) String password,
                           @NotBlank @Pattern(regexp = "[A-Z]{2}", message = "must be a country code") String country,
                           @NotBlank @Size(max = 160) String address1, @Size(max = 160) String address2,
                           @NotBlank @Size(max = 80) String city, @Size(max = 80) String region,
                           @Size(max = 20) String postalCode,
                           @NotBlank @Pattern(regexp = "\\d{4}-\\d{2}-\\d{2}", message = "must look like 1998-07-24") String dateOfBirth) {}
    public record Details(@NotBlank @Size(max = 60) String firstName, @Size(max = 60) String middleName,
                          @NotBlank @Size(max = 60) String lastName,
                          @NotBlank @Pattern(regexp = "\\+?\\d{9,15}", message = "must be a phone number") String phone,
                          @NotBlank @Pattern(regexp = "[A-Z]{2}", message = "must be a country code") String country,
                          @NotBlank @Size(max = 160) String address1, @Size(max = 160) String address2,
                          @NotBlank @Size(max = 80) String city, @Size(max = 80) String region,
                          @Size(max = 20) String postalCode,
                          @Pattern(regexp = "|\\d{4}-\\d{2}-\\d{2}", message = "must look like 1998-07-24") String dateOfBirth) {}
    public record Login(@NotBlank String email, @NotBlank String password, String code) {}
    public record Kyc(@NotBlank @Pattern(regexp = "NATIONAL_ID|PASSPORT|DRIVING_LICENCE") String idType,
                      @NotBlank String idNumber, @NotBlank String country,
                      @NotBlank String documentUrl, @NotBlank String selfieUrl) {}
    public record Decision(boolean approve) {}
    public record RefreshRequest(@NotBlank String refreshToken) {}
    public record ChangePassword(@NotBlank String currentPassword, @NotBlank @Size(min = 10, max = 72) String newPassword) {}
    public record ForgotPassword(@NotBlank @Email String email) {}
    public record ResetPassword(@NotBlank @Email String email,
                                @NotBlank @Pattern(regexp = "\\d{6}", message = "must be 6 digits") String code,
                                @NotBlank @Size(min = 10, max = 72) String newPassword) {}

    private final MongoTemplate mongo;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(12);
    private final PrivateKey jwtKey;
    private final LoginThrottle throttle;
    private final String adminEmail, adminPassword;
    private final KycHasher kycHasher;
    private boolean kycReady;
    private final Sessions sessions;
    private final PasswordResets resets;
    private final Audit audit;
    private final Mailer mailer;
    private final Settings settings;
    private final SecondStep secondStep;
    private final KycFiles kycFiles;
    private final Confirm confirm;

    public AuthController(MongoTemplate mongo, Settings settings, SecondStep secondStep, KycFiles kycFiles, Confirm confirm, @Value("${jwt.private-key}") String privateKey,
                          @Value("${kyc.hash-pepper}") String pepper,
                          @Value("${kyc.hash-pepper-previous:}") String previousPeppers,
                          @Value("${kyc.keyring-file:.kyc-keyring}") String keyringFile,
                          @Value("${mail.host:}") String mailHost, @Value("${mail.port:587}") int mailPort,
                          @Value("${mail.username:}") String mailUser, @Value("${mail.password:}") String mailPassword,
                          @Value("${mail.from:no-reply@brightforth.local}") String mailFrom,
                          @Value("${mail.log-codes:true}") boolean mailLogCodes,
                          @Value("${admin.email}") String adminEmail, @Value("${admin.password}") String adminPassword) {
        this.mongo = mongo;
        this.settings = settings;
        this.secondStep = secondStep;
        this.kycFiles = kycFiles;
        this.confirm = confirm;
        this.jwtKey = JwtKeys.privateKey(privateKey);
        this.throttle = new LoginThrottle(new MongoThrottleStore(mongo), java.time.Clock.systemUTC());
        this.kycHasher = new KycHasher(pepper, previousPeppers, java.nio.file.Path.of(keyringFile));
        this.adminEmail = adminEmail; this.adminPassword = adminPassword;
        this.sessions = new Sessions(mongo);
        this.resets = new PasswordResets(mongo);
        this.audit = new Audit(mongo);
        this.mailer = new Mailer(mailHost, mailPort, mailUser, mailPassword, mailFrom, mailLogCodes);
    }

    @PostConstruct
    void init() {
        firstAdmin();
        kycReady = checkPeppers();
        normalizeStoredPhones();
        // Accounts created before usernames existed get one now.
        for (User u : mongo.find(Query.query(Criteria.where("username").exists(false)), User.class)) {
            if (u.firstName == null && u.name != null) {
                String[] words = u.name.trim().split("\\s+");
                u.firstName = words[0];
                if (words.length > 1) u.lastName = words[words.length - 1];
                if (words.length > 2) u.middleName = String.join(" ", java.util.Arrays.copyOfRange(words, 1, words.length - 1));
            }
            u.username = newUsername(u);
            mongo.save(u);
        }
    }

    /** Numbers saved before E.164 was enforced. Anything that cannot be converted safely is left alone and logged. */
    private void normalizeStoredPhones() {
        for (User u : mongo.find(Query.query(Criteria.where("phone").regex("^[^+]")), User.class)) {
            if ("admin".equals(u.phone)) continue;
            String e164 = Phones.normalize(u.phone, u.country == null ? "KE" : u.country);
            if (e164 == null || mongo.exists(Query.query(Criteria.where("phone").is(e164)), User.class)) {
                System.err.println("Phone number of user " + u.id + " needs a manual look: invalid, or already used by another account");
                continue;
            }
            mongo.updateFirst(Query.query(Criteria.where("_id").is(u.id)),
                    org.springframework.data.mongodb.core.query.Update.update("phone", e164), User.class);
        }
    }

    private static String phone(String raw, String country) {
        String e164 = Phones.normalize(raw, country);
        if (e164 == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That phone number is not valid. Include the country code, like +254712345678");
        return e164;
    }

    private static void requireAdult(String dateOfBirth) {
        if (!Ages.oldEnough(java.time.LocalDate.parse(dateOfBirth), java.time.LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You must be 18 or older to use Brightforth");
        }
    }

    /** False if ID numbers were hashed with a pepper we no longer have. KYC pauses, everything else keeps working. */
    private boolean checkPeppers() {
        List<String> have = kycHasher.fingerprints();
        for (org.bson.Document d : mongo.findAll(org.bson.Document.class, "kyc_peppers")) {
            if (!have.contains(d.getString("_id"))) {
                System.err.println("KYC IS PAUSED: an earlier KYC_HASH_PEPPER is missing. Put the old value in KYC_HASH_PEPPER_PREVIOUS and restart.");
                return false;
            }
        }
        for (String f : have) {
            mongo.upsert(Query.query(Criteria.where("_id").is(f)),
                    new org.springframework.data.mongodb.core.query.Update().setOnInsert("addedAt", new Date()), "kyc_peppers");
        }
        return true;
    }

    private String newUsername(User u) {
        for (int i = 0; i < 20; i++) {
            String candidate = Usernames.generate(u.firstName, u.middleName, u.lastName);
            if (!mongo.exists(Query.query(Criteria.where("username").is(candidate)), User.class)) return candidate;
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Could not create a username, try again");
    }

    private void firstAdmin() {
        if (adminEmail.isBlank() || adminPassword.isBlank()) return;
        if (mongo.exists(Query.query(Criteria.where("role").is("ADMIN")), User.class)) return;
        User u = new User();
        u.email = adminEmail.toLowerCase(Locale.ROOT); u.phone = "admin"; u.name = "Administrator";
        u.passwordHash = bcrypt.encode(adminPassword); u.role = "ADMIN"; u.kycStatus = "VERIFIED";
        mongo.insert(u);
    }

    @PostMapping("/api/v1/auth/register")
    public Map<String, Object> register(@Valid @RequestBody Register req) {
        settings.require("registration.enabled", "New registrations are closed at the moment");
        User u = new User();
        u.email = req.email().toLowerCase(Locale.ROOT); u.phone = phone(req.phone(), req.country());
        if (mongo.exists(Query.query(Criteria.where("email").is(u.email)), User.class)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That email is already registered");
        }
        if (mongo.exists(Query.query(Criteria.where("phone").is(u.phone)), User.class)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That phone number is already registered");
        }
        apply(u, req.firstName(), req.middleName(), req.lastName(), req.country(), req.address1(),
                req.address2(), req.city(), req.region(), req.postalCode(), req.dateOfBirth());
        requireAdult(u.dateOfBirth);
        u.username = newUsername(u);
        u.passwordHash = bcrypt.encode(req.password());
        return session(mongo.insert(u));
    }

    @PutMapping("/api/v1/auth/me")
    public Map<String, Object> update(Principal me, @Valid @RequestBody Details req,
                                      @RequestHeader(value = "X-Confirm-Token", required = false) String proof) {
        User u = load(me.getName());
        boolean namesLocked = "VERIFIED".equals(u.kycStatus) || "PENDING".equals(u.kycStatus);
        if (namesLocked && !"ADMIN".equals(u.role)
                && !(same(u.firstName, req.firstName()) && same(u.middleName, req.middleName())
                     && same(u.lastName, req.lastName())
                     && (u.dateOfBirth == null || same(u.dateOfBirth, req.dateOfBirth())))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Your name and date of birth are locked while your identity is under review or verified");
        }
        String newPhone = req.phone().equals(u.phone) ? u.phone : phone(req.phone(), req.country());
        String oldBirthDate = u.dateOfBirth;
        if (!newPhone.equals(u.phone)
                && mongo.exists(Query.query(Criteria.where("phone").is(newPhone)), User.class)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That phone number is already registered");
        }
        if (!newPhone.equals(u.phone)) {
            confirm.require(u.id, proof);
            u.phoneVerified = false;
        }
        u.phone = newPhone;
        apply(u, req.firstName(), req.middleName(), req.lastName(), req.country(), req.address1(),
                req.address2(), req.city(), req.region(), req.postalCode(), req.dateOfBirth());
        if (u.dateOfBirth == null && oldBirthDate != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date of birth cannot be removed");
        }
        if (u.dateOfBirth != null && !u.dateOfBirth.equals(oldBirthDate)) requireAdult(u.dateOfBirth);
        return view(mongo.save(u));
    }

    private void apply(User u, String first, String middle, String last, String country, String address1,
                       String address2, String city, String region, String postalCode, String dateOfBirth) {
        u.firstName = trim(first); u.middleName = trim(middle); u.lastName = trim(last);
        u.name = java.util.stream.Stream.of(u.firstName, u.middleName, u.lastName)
                .filter(s -> s != null).collect(java.util.stream.Collectors.joining(" "));
        u.country = country; u.address1 = trim(address1); u.address2 = trim(address2);
        u.city = trim(city); u.region = trim(region); u.postalCode = trim(postalCode);
        u.dateOfBirth = trim(dateOfBirth);
        if (u.dateOfBirth != null) {
            try {
                if (java.time.LocalDate.parse(u.dateOfBirth).isAfter(java.time.LocalDate.now())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date of birth cannot be in the future");
                }
            } catch (java.time.format.DateTimeParseException e) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That date of birth is not a real date");
            }
        }
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static boolean same(String stored, String sent) {
        return java.util.Objects.equals(trim(stored), trim(sent));
    }

    @PostMapping("/api/v1/auth/login")
    public Map<String, Object> login(@Valid @RequestBody Login req, HttpServletRequest http) {
        String email = req.email().toLowerCase(Locale.ROOT);
        Runnable succeeded;
        try {
            succeeded = throttle.begin(email, http.getRemoteAddr());
        } catch (LoginThrottle.TooMany e) {
            String wait = e.seconds < 120 ? e.seconds + " seconds" : (e.seconds + 59) / 60 + " minutes";
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again in " + wait);
        }
        User u = mongo.findOne(Query.query(Criteria.where("email").is(email)), User.class);
        if (u == null || !bcrypt.matches(req.password(), u.passwordHash)) throw bad();
        requireActive(u);
        secondStep.check(u, req.code());
        succeeded.run();
        secondStep.signedIn(u, http.getHeader("User-Agent"), http.getRemoteAddr());
        return session(u);
    }

    @PostMapping("/api/v1/auth/refresh")
    public Map<String, Object> refresh(@Valid @RequestBody RefreshRequest req) {
        Sessions.Renewed r = sessions.renew(req.refreshToken());
        User u = mongo.findById(r.userId(), User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Your session has ended. Sign in again");
        requireActive(u);
        return tokens(u, r.refreshToken());
    }

    @PostMapping("/api/v1/auth/logout")
    public Map<String, String> logout(@Valid @RequestBody RefreshRequest req) {
        sessions.end(req.refreshToken());
        return Map.of("message", "Signed out");
    }

    @PostMapping("/api/v1/auth/password/change")
    public Map<String, Object> changePassword(Principal me, @Valid @RequestBody ChangePassword req, HttpServletRequest http) {
        User u = load(me.getName());
        Runnable succeeded = limited(u.email, http);
        if (!bcrypt.matches(req.currentPassword(), u.passwordHash)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Your current password is wrong");
        }
        succeeded.run();
        setPassword(u, req.newPassword());
        audit.record(u.id, "password.change", u.id, http.getRemoteAddr());
        return session(u);
    }

    @PostMapping("/api/v1/auth/password/forgot")
    public Map<String, String> forgotPassword(@Valid @RequestBody ForgotPassword req, HttpServletRequest http) {
        String email = req.email().toLowerCase(Locale.ROOT);
        limited("forgot:" + email, http);
        User u = mongo.findOne(Query.query(Criteria.where("email").is(email)), User.class);
        if (u != null) mailer.passwordReset(email, resets.create(u.id));
        return Map.of("message", "If that email has an account, a code is on its way");
    }

    @PostMapping("/api/v1/auth/password/reset")
    public Map<String, String> resetPassword(@Valid @RequestBody ResetPassword req, HttpServletRequest http) {
        String email = req.email().toLowerCase(Locale.ROOT);
        Runnable succeeded = limited("reset:" + email, http);
        User u = mongo.findOne(Query.query(Criteria.where("email").is(email)), User.class);
        if (u == null || !resets.redeem(u.id, req.code())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That code is wrong or has expired");
        }
        succeeded.run();
        setPassword(u, req.newPassword());
        audit.record(u.id, "password.reset", u.id, http.getRemoteAddr());
        return Map.of("message", "Password changed");
    }

    @GetMapping("/api/v1/admin/audit")
    public List<Map<String, Object>> auditLog() {
        return audit.latest();
    }

    private Runnable limited(String key, HttpServletRequest http) {
        try {
            return throttle.begin(key, http.getRemoteAddr());
        } catch (LoginThrottle.TooMany e) {
            String wait = e.seconds < 120 ? e.seconds + " seconds" : (e.seconds + 59) / 60 + " minutes";
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again in " + wait);
        }
    }

    private void setPassword(User u, String password) {
        u.passwordHash = bcrypt.encode(password);
        mongo.updateFirst(Query.query(Criteria.where("_id").is(u.id)),
                org.springframework.data.mongodb.core.query.Update.update("passwordHash", u.passwordHash), User.class);
        sessions.endAll(u.id);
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
        settings.require("kyc.enabled", "Identity verification is paused at the moment");
        kycFiles.requireOwned(u.id, req.documentUrl());
        kycFiles.requireOwned(u.id, req.selfieUrl());
        if (!kycReady) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Identity verification is temporarily unavailable");
        List<String> hashes = kycHasher.hashes(req.country() + ":" + req.idType() + ":" + req.idNumber().replaceAll("[^A-Za-z0-9]", ""));
        if (mongo.exists(Query.query(Criteria.where("idHash").in(hashes).and("_id").ne(u.id)), User.class)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That ID document is already registered to another account");
        }
        u.idType = req.idType();
        u.idHash = hashes.get(0);
        u.documentUrl = req.documentUrl(); u.selfieUrl = req.selfieUrl(); u.kycStatus = "PENDING";
        // The unique index on idHash rejects a second account using the same document.
        return view(mongo.save(u));
    }

    @PostMapping("/api/v1/sponsor-applications")
    public Map<String, Object> applySponsor(Principal me) {
        User u = load(me.getName());
        if (!"VERIFIED".equals(u.kycStatus)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Verify your identity first");
        if ("APPROVED".equals(u.sponsorStatus)) return view(u);
        settings.require("sponsors.enabled", "Sponsor applications are closed at the moment");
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
    public Map<String, Object> decideKyc(Principal me, @PathVariable String id, @RequestBody Decision d, HttpServletRequest http) {
        User u = load(id);
        if (!"PENDING".equals(u.kycStatus)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Nothing pending for this user");
        u.kycStatus = d.approve() ? "VERIFIED" : "REJECTED";
        if (!d.approve()) u.idHash = null;
        audit.record(me.getName(), d.approve() ? "kyc.approve" : "kyc.reject", id, http.getRemoteAddr());
        return view(mongo.save(u));
    }

    @PostMapping("/api/v1/admin/sponsors/{id}/decision")
    public Map<String, Object> decideSponsor(Principal me, @PathVariable String id, @RequestBody Decision d, HttpServletRequest http) {
        User u = load(id);
        if (!"PENDING".equals(u.sponsorStatus)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Nothing pending for this user");
        u.sponsorStatus = d.approve() ? "APPROVED" : "REJECTED";
        audit.record(me.getName(), d.approve() ? "sponsor.approve" : "sponsor.reject", id, http.getRemoteAddr());
        return view(mongo.save(u));
    }

    @GetMapping("/internal/users/{id}")
    public Map<String, Object> internalUser(@PathVariable String id) {
        // Other services get only what they need. No address, phone or date of birth.
        User u = load(id);
        return Map.of("id", u.id, "name", u.name, "role", u.role,
                "kycStatus", u.kycStatus, "sponsorStatus", u.sponsorStatus);
    }

    static void requireActive(User u) {
        String s = u.status == null ? "ACTIVE" : u.status;
        if ("ACTIVE".equals(s)) return;
        if ("SUSPENDED".equals(s) && u.suspendedUntil != null && u.suspendedUntil.before(new Date())) return;
        String why = u.statusReason == null ? "" : ": " + u.statusReason;
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, switch (s) {
            case "SUSPENDED" -> "Your account is suspended" + why;
            case "BANNED" -> "Your account has been banned" + why;
            default -> "Your account is not active. Contact support" + why;
        });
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
        Map<String, Object> v = new java.util.LinkedHashMap<>();
        v.put("id", u.id); v.put("name", u.name); v.put("username", u.username);
        v.put("firstName", u.firstName); v.put("middleName", u.middleName); v.put("lastName", u.lastName);
        v.put("email", u.email); v.put("phone", u.phone);
        v.put("country", u.country); v.put("address1", u.address1); v.put("address2", u.address2);
        v.put("city", u.city); v.put("region", u.region); v.put("postalCode", u.postalCode);
        v.put("dateOfBirth", u.dateOfBirth);
        v.put("deleteAt", u.deleteAt);
        v.put("emailVerified", u.emailVerified); v.put("phoneVerified", u.phoneVerified);
        v.put("otpChannel", u.otpChannel); v.put("loginCode", u.loginCode);
        v.put("totpEnabled", u.totpEnabled); v.put("mfaSetupRequired", secondStep.setupRequired(u));
        v.put("role", u.role); v.put("kycStatus", u.kycStatus); v.put("sponsorStatus", u.sponsorStatus);
        return v;
    }

    Map<String, Object> session(User u) {
        return tokens(u, sessions.start(u.id));
    }

    private Map<String, Object> tokens(User u, String refreshToken) {
        String token = Jwts.builder().subject(u.id).claim("role", secondStep.effectiveRole(u)).issuedAt(new Date())
                .expiration(Date.from(Instant.now().plus(Duration.ofMinutes(15)))).signWith(jwtKey, Jwts.SIG.RS256).compact();
        return Map.of("token", token, "refreshToken", refreshToken, "expiresIn", 900, "user", view(u));
    }
}
