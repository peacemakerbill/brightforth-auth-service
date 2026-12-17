package com.brightforth.auth.controllers;

import io.jsonwebtoken.Jwts;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Principal;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.bson.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Push notifications through Firebase Cloud Messaging. Does nothing until FIREBASE_CREDENTIALS_FILE points at a service account key. */
@RestController
public class Push {
    public record Device(String token) {}
    public record Fanout(java.util.List<String> userIds, String title, String body) {}

    private static final String COLLECTION = "push_tokens";
    private final MongoTemplate mongo;
    private final String credentialsFile;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private String accessToken;
    private Instant accessExpires = Instant.EPOCH;

    public Push(MongoTemplate mongo, @Value("${FIREBASE_CREDENTIALS_FILE:}") String credentialsFile) {
        this.mongo = mongo;
        this.credentialsFile = credentialsFile.trim();
    }

    @PutMapping("/api/v1/auth/security/push")
    public Map<String, String> register(Principal me, @RequestBody Device body) {
        String token = body.token() == null ? "" : body.token().trim();
        if (token.isEmpty() || token.length() > 4096) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That device token is not valid");
        mongo.upsert(Query.query(Criteria.where("_id").is(token)), Update.update("userId", me.getName()).set("at", new Date()), COLLECTION);
        return Map.of("message", "Saved");
    }

    @org.springframework.web.bind.annotation.DeleteMapping("/api/v1/auth/security/push")
    public Map<String, String> unregister(Principal me, @RequestBody Device body) {
        mongo.remove(Query.query(Criteria.where("_id").is(String.valueOf(body.token())).and("userId").is(me.getName())), COLLECTION);
        return Map.of("message", "Removed");
    }

    /** For the other services, for example a new message or an incoming call. */
    @org.springframework.web.bind.annotation.PostMapping("/internal/push")
    public Map<String, Integer> fanout(@RequestBody Fanout req) {
        if (req.userIds() == null || req.title() == null || req.body() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userIds, title and body are required");
        for (String id : req.userIds()) notify(id, req.title(), req.body());
        return Map.of("accepted", req.userIds().size());
    }

    /** Sends in the background. A failure here never stops a sign-in. */
    public void notify(String userId, String title, String text) {
        if (credentialsFile.isEmpty()) {
            System.out.println("PUSH skipped for " + userId + ": Firebase is not set up");
            return;
        }
        CompletableFuture.runAsync(() -> {
            try {
                Document key = Document.parse(Files.readString(Path.of(credentialsFile)));
                String bearer = bearer(key);
                URI uri = URI.create("https://fcm.googleapis.com/v1/projects/" + key.getString("project_id") + "/messages:send");
                for (Document d : mongo.find(Query.query(Criteria.where("userId").is(userId)), Document.class, COLLECTION)) {
                    String body = new Document("message", new Document("token", d.getString("_id"))
                            .append("notification", new Document("title", title).append("body", text))
                            .append("android", new Document("priority", "HIGH"))).toJson();
                    HttpResponse<String> r = http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(15))
                            .header("Authorization", "Bearer " + bearer).header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
                    if (r.statusCode() == 404) mongo.remove(Query.query(Criteria.where("_id").is(d.getString("_id"))), COLLECTION);
                    else if (r.statusCode() >= 300) System.err.println("Firebase answered " + r.statusCode() + ": " + r.body());
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                System.err.println("Could not send a push notification: " + e);
            }
        });
    }

    private synchronized String bearer(Document key) throws Exception {
        if (accessToken != null && Instant.now().isBefore(accessExpires)) return accessToken;
        String pem = key.getString("private_key").replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        PrivateKey signer = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
        String tokenUri = "https://oauth2.googleapis.com/token";
        Instant now = Instant.now();
        @SuppressWarnings("deprecation")
        String assertion = Jwts.builder().issuer(key.getString("client_email"))
                .claim("scope", "https://www.googleapis.com/auth/firebase.messaging")
                .audience().single(tokenUri)
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(3600)))
                .signWith(signer, Jwts.SIG.RS256).compact();
        String form = "grant_type=" + URLEncoder.encode("urn:ietf:params:oauth:grant-type:jwt-bearer", StandardCharsets.UTF_8) + "&assertion=" + assertion;
        HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(tokenUri)).timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) throw new IllegalStateException("Google refused the service account: " + r.statusCode() + " " + r.body());
        accessToken = Document.parse(r.body()).getString("access_token");
        accessExpires = now.plusSeconds(3300);
        return accessToken;
    }
}
