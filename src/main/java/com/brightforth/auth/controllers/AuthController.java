package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import com.brightforth.auth.repositories.MongoThrottleStore;
import com.brightforth.auth.security.Confirm;
import com.brightforth.auth.services.KycFiles;
import com.brightforth.auth.services.LoginPrompts;
import com.brightforth.auth.services.LoginThrottle;
import com.brightforth.auth.services.Passwords;
import com.brightforth.auth.services.SecondStep;
import com.brightforth.auth.services.Sessions;
import com.brightforth.auth.services.Settings;
import com.brightforth.auth.utils.Ages;
import com.brightforth.auth.utils.KycHasher;
import com.brightforth.auth.utils.Phones;
import com.brightforth.auth.utils.Usernames;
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
    public record Login(@NotBlank String email, @NotBlank String password, String code, String method) {}
    public record PromptClaim(String id, String secret) {}
    public record PromptAnswer(Integer number, Boolean deny) {}
    public record Kyc(@NotBlank @Pattern(regexp = "NATIONAL_ID|PASSPORT|DRIVING_LICENCE") String idType,
                      @NotBlank String idNumber, @NotBlank String country,
                      @NotBlank String documentUrl, @NotBlank String selfieUrl) {}
    public record RefreshRequest(@NotBlank String refreshToken) {}

    private final MongoTemplate mongo;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(12);
    private final PrivateKey jwtKey;
    private final LoginThrottle throttle;
    private final String adminEmail, adminPassword;
    private final KycHasher kycHasher;
    private boolean kycReady;
    private final Sessions sessions;
    private final Settings settings;
    private final SecondStep secondStep;
    private final LoginPrompts prompts;
    private final Activation activation;
    private final KycFiles kycFiles;
    private final Confirm confirm;

    public AuthController(MongoTemplate mongo, Settings settings, SecondStep secondStep, LoginPrompts prompts, Activation activation, KycFiles kycFiles, Confirm confirm, @Value("${jwt.private-key}") String privateKey,
                          @Value("${kyc.hash-pepper}") String pepper,
                          @Value("${kyc.hash-pepper-previous:}") String previousPeppers,
                          @Value("${kyc.keyring-file:.kyc-keyring}") String keyringFile,
                          @Value("${admin.email}") String adminEmail, @Value("${admin.password}") String adminPassword) {
        this.mongo = mongo;
        this.settings = settings;
        this.secondStep = secondStep;
        this.prompts = prompts;
        this.activation = activation;
        this.kycFiles = kycFiles;
        this.confirm = confirm;
        this.jwtKey = JwtKeys.privateKey(privateKey);
        this.throttle = new LoginThrottle(new MongoThrottleStore(mongo), java.time.Clock.systemUTC());
        this.kycHasher = new KycHasher(pepper, previousPeppers, java.nio.file.Path.of(keyringFile));
        this.adminEmail = adminEmail; this.adminPassword = adminPassword;
        this.sessions = new Sessions(mongo);
    }

    @PostConstruct
    public void init() {
        firstAdmin();
        kycReady = checkPeppers();
        normalizeStoredPhones();
        // People approved as sponsors before the SPONSOR role existed.
        mongo.updateMulti(Query.query(Criteria.where("role").is("USER").and("sponsorStatus").is("APPROVED")),
                org.springframework.data.mongodb.core.query.Update.update("role", "SPONSOR"), User.class);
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
        return register(req, false);
    }

    /** emailProved is true when Google, GitHub and the like have already verified the address. */
    public Map<String, Object> register(Register req, boolean emailProved) {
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
        u.emailVerified = emailProved;
        u.activationRequired = !emailProved;
        if (!emailProved) Passwords.check(req.password());
        User saved = mongo.insert(u);
        if (!emailProved) activation.send(saved);
        if (emailProved || !activation.pending(saved)) return session(saved);
        // Nobody is signed in until they open the link we emailed.
        Map<String, Object> waiting = new java.util.LinkedHashMap<>();
        waiting.put("activationRequired", true);
        waiting.put("email", saved.email);
        waiting.put("message", "Your account is created. We sent an activation link to " + saved.email
                + ". Open it to activate your account, then sign in.");
        return waiting;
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

    /** Polled by the sign-in screen while it waits for the owner to enter the number. */
    @PostMapping("/api/v1/auth/login/prompt")
    public Map<String, Object> promptStatus(@RequestBody PromptClaim req, HttpServletRequest http) {
        String userId = prompts.claim(req.id(), req.secret());
        if (userId == null) return Map.of("status", "PENDING");
        User u = mongo.findById(userId, User.class);
        if (u == null) throw bad();
        requireActive(u);
        secondStep.signedIn(u, http.getHeader("User-Agent"), http.getRemoteAddr());
        return session(u);
    }

    @GetMapping("/api/v1/auth/security/prompts")
    public List<Map<String, Object>> pendingPrompts(Principal me) {
        return prompts.pending(me.getName());
    }

    @PostMapping("/api/v1/auth/security/prompts/{id}")
    public Map<String, Object> answerPrompt(@PathVariable String id, @RequestBody PromptAnswer req, Principal me) {
        boolean deny = Boolean.TRUE.equals(req.deny());
        prompts.answer(me.getName(), id, req.number(), deny);
        return Map.of("status", deny ? "DENIED" : "APPROVED");
    }

    @PostMapping("/api/v1/auth/login")
    public Map<String, Object> login(@Valid @RequestBody Login req, HttpServletRequest http) {
        // The "email" field takes an email address or a username. Usernames never contain @.
        String typed = req.email().trim().toLowerCase(Locale.ROOT);
        User u = mongo.findOne(Query.query(Criteria.where(typed.contains("@") ? "email" : "username").is(typed)), User.class);
        Runnable succeeded;
        try {
            // Counted against the account, so switching between email and username gives no extra guesses.
            succeeded = throttle.begin(u == null ? typed : u.email, http.getRemoteAddr());
        } catch (LoginThrottle.TooMany e) {
            String wait = e.seconds < 120 ? e.seconds + " seconds" : (e.seconds + 59) / 60 + " minutes";
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again in " + wait);
        }
        if (u == null || !bcrypt.matches(req.password(), u.passwordHash)) throw bad();
        requireActive(u);
        if (activation.pending(u)) succeeded.run();
        requireActivated(u, true);
        try {
            if ("prompt".equals(req.method()) && secondStep.required(u)) {
                throw secondStep.need(u, "prompt", "Open Brightforth on a device where you are signed in and enter this number",
                        prompts.start(u, http.getHeader("User-Agent"), http.getRemoteAddr()));
            }
            secondStep.check(u, req.code(), req.method());
        } catch (com.brightforth.auth.exceptions.StepRequired step) {
            // The password was right and no code was guessed, so this does not count against them.
            succeeded.run();
            throw step;
        }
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
        requireActivated(u, false);
        return tokens(u, r.refreshToken());
    }

    @PostMapping("/api/v1/auth/logout")
    public Map<String, String> logout(@Valid @RequestBody RefreshRequest req) {
        sessions.end(req.refreshToken());
        return Map.of("message", "Signed out");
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

    @GetMapping("/internal/users/{id}")
    public Map<String, Object> internalUser(@PathVariable String id) {
        // Other services get only what they need. No address, phone or date of birth.
        User u = load(id);
        Map<String, Object> out = new java.util.LinkedHashMap<>(Map.of("id", u.id, "name", u.name, "role", u.role,
                "kycStatus", u.kycStatus, "sponsorStatus", u.sponsorStatus));
        if (u.username != null) out.put("username", u.username);
        return out;
    }

    /**
     * For the wallet only: who owns a wallet, so a customer can pay the paybill with their phone number as the account number.
     * The status is what the account is right now, so a suspension that has run out reads as ACTIVE.
     */
    @GetMapping("/internal/users/{id}/contact")
    public Map<String, Object> internalContact(@PathVariable String id) {
        User u = load(id);
        String status = u.status == null ? "ACTIVE" : u.status;
        if ("SUSPENDED".equals(status) && u.suspendedUntil != null && u.suspendedUntil.before(new Date())) status = "ACTIVE";
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("id", u.id);
        out.put("email", u.email);
        out.put("name", u.name == null ? "" : u.name);
        out.put("phone", u.phone);
        out.put("phoneVerified", u.phoneVerified);
        out.put("status", status);
        return out;
    }

    /** For the wallet, which is keyed by email: a person's name parts and state. Answers 404 when nobody has this email. */
    @GetMapping("/internal/users/{email}/details")
    public Map<String, Object> internalDetails(@PathVariable String email) {
        User u = byEmail(email);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        out.put("id", u.id);
        out.put("email", u.email);
        out.put("role", u.role);
        out.put("active", isActive(u));
        out.put("verified", u.emailVerified);
        out.put("firstName", u.firstName);
        out.put("middleName", u.middleName);
        out.put("lastName", u.lastName);
        out.put("fullName", u.name == null ? "" : u.name);
        return out;
    }

    /** For the wallet, before it accepts a paybill payment: whether this email belongs to a live, verified account. */
    @GetMapping("/internal/users/validate-email/{email}")
    public Map<String, Object> internalValidateEmail(@PathVariable String email) {
        User u = byEmail(email);
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        String reason = u == null ? "NOT_FOUND" : !isActive(u) ? "INACTIVE" : !u.emailVerified ? "NOT_VERIFIED" : null;
        out.put("valid", reason == null);
        out.put("reason", reason == null ? "OK" : reason);
        return out;
    }

    /** For the wallet's staff clean-up: everyone who holds one of these roles. */
    @GetMapping("/internal/users/by-roles")
    public List<Map<String, Object>> internalByRoles(@RequestParam List<String> roles) {
        return mongo.find(Query.query(Criteria.where("role").in(roles)), User.class).stream().<Map<String, Object>>map(u -> {
            Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("id", u.id);
            m.put("email", u.email);
            m.put("role", u.role);
            return m;
        }).toList();
    }

    private User byEmail(String email) {
        return mongo.findOne(Query.query(Criteria.where("email").is(email.trim().toLowerCase(Locale.ROOT))), User.class);
    }

    private static boolean isActive(User u) {
        String s = u.status == null ? "ACTIVE" : u.status;
        return "ACTIVE".equals(s) || ("SUSPENDED".equals(s) && u.suspendedUntil != null && u.suspendedUntil.before(new Date()));
    }

    public static void requireActive(User u) {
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

    /** Someone who has not opened their activation link cannot sign in. Signing in sends a fresh link, at most every 30 seconds. */
    private void requireActivated(User u, boolean sendLink) {
        if (!activation.pending(u)) return;
        if (sendLink) activation.remind(u);
        throw new com.brightforth.auth.exceptions.ActivationRequired(u.email);
    }

    private User load(String id) {
        User u = mongo.findById(id, User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        return u;
    }

    private ResponseStatusException bad() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong email, username or password");
    }

    public Map<String, Object> view(User u) {
        Map<String, Object> v = new java.util.LinkedHashMap<>();
        v.put("id", u.id); v.put("name", u.name); v.put("username", u.username);
        v.put("firstName", u.firstName); v.put("middleName", u.middleName); v.put("lastName", u.lastName);
        v.put("email", u.email); v.put("phone", u.phone);
        v.put("country", u.country); v.put("address1", u.address1); v.put("address2", u.address2);
        v.put("city", u.city); v.put("region", u.region); v.put("postalCode", u.postalCode);
        v.put("dateOfBirth", u.dateOfBirth);
        v.put("deleteAt", u.deleteAt);
        v.put("emailVerified", u.emailVerified); v.put("phoneVerified", u.phoneVerified);
        v.put("activationRequired", activation.pending(u));
        v.put("otpChannel", u.otpChannel); v.put("loginCode", u.loginCode);
        v.put("totpEnabled", u.totpEnabled); v.put("mfaSetupRequired", secondStep.setupRequired(u));
        v.put("role", u.role); v.put("kycStatus", u.kycStatus); v.put("sponsorStatus", u.sponsorStatus);
        return v;
    }

    public Map<String, Object> session(User u) {
        return tokens(u, sessions.start(u.id));
    }

    private Map<String, Object> tokens(User u, String refreshToken) {
        var builder = Jwts.builder();
        builder.claim("sid", refreshToken.split("\\.")[0]);
        if (activation.pending(u)) builder.claim("unactivated", true);
        String token = builder.subject(u.id).claim("role", secondStep.effectiveRole(u)).issuedAt(new Date())
                .expiration(Date.from(Instant.now().plus(Duration.ofMinutes(15)))).signWith(jwtKey, Jwts.SIG.RS256).compact();
        return Map.of("token", token, "refreshToken", refreshToken, "expiresIn", 900, "user", view(u));
    }
}
