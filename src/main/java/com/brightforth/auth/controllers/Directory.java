package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import com.brightforth.auth.services.Mailer;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Who a person is, as the other services see them. Only public fields leave here: id, username and names. An email
 * address or role is included only when people ask about themselves.
 */
@RestController
public class Directory {
    public record EmailRequest(String userId, String subject, String title, String message) {}

    private static final String BASE = "/api/v1/directory";
    private final MongoTemplate mongo;
    private final Mailer mailer;
    private final String social;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final JsonMapper json = JsonMapper.builder().build();

    public Directory(MongoTemplate mongo,
                     @Value("${mail.host:}") String mailHost, @Value("${mail.port:587}") int mailPort,
                     @Value("${mail.username:}") String mailUser, @Value("${mail.password:}") String mailPassword,
                     @Value("${mail.from:no-reply@brightforth.local}") String mailFrom,
                     @Value("${mail.log-codes:true}") boolean logCodes,
                     @Value("${SOCIAL_SERVICE_URL:http://localhost:9102}") String social) {
        this.mongo = mongo;
        this.mailer = new Mailer(mailHost, mailPort, mailUser, mailPassword, mailFrom, logCodes);
        this.social = social.replaceAll("/+$", "");
    }

    private static Criteria visible() {
        return Criteria.where("status").in(null, "ACTIVE");
    }

    private Map<String, Object> summary(User u) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", u.id);
        m.put("username", u.username);
        m.put("firstName", u.firstName);
        m.put("lastName", u.lastName);
        m.put("displayName", u.name);
        return m;
    }

    @GetMapping(BASE + "/me")
    public Map<String, Object> me(Principal who) {
        User u = mongo.findById(who.getName(), User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in again");
        Map<String, Object> m = summary(u);
        m.put("email", u.email);
        m.put("role", u.role);
        return m;
    }

    @GetMapping(BASE + "/users/{id}")
    public Map<String, Object> user(@PathVariable String id) {
        User u = mongo.findById(id, User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Person not found");
        return summary(u);
    }

    @GetMapping(BASE + "/search")
    public List<Map<String, Object>> search(@RequestParam String query) {
        String q = query.trim();
        if (q.length() < 2 || q.length() > 80) return List.of();
        String like = Pattern.quote(q);
        Criteria match = new Criteria().orOperator(Criteria.where("username").regex(like, "i"), Criteria.where("name").regex(like, "i"));
        return mongo.find(Query.query(new Criteria().andOperator(visible(), match)).limit(20), User.class).stream().map(this::summary).toList();
    }

    @GetMapping(BASE + "/users")
    public List<Map<String, Object>> users() {
        return mongo.find(Query.query(visible()).limit(50), User.class).stream().map(this::summary).toList();
    }

    @GetMapping(BASE + "/me/following")
    public List<Map<String, Object>> following(@RequestHeader("Authorization") String token) {
        return people(ask("/api/v1/follows/me/following", token));
    }

    @GetMapping(BASE + "/me/followers")
    public List<Map<String, Object>> followers(@RequestHeader("Authorization") String token) {
        return people(ask("/api/v1/follows/me/followers", token));
    }

    @GetMapping(BASE + "/follows/{id}")
    public Map<String, Object> follows(@PathVariable String id, @RequestHeader("Authorization") String token) {
        String path = "/api/v1/follows/" + URLEncoder.encode(id, StandardCharsets.UTF_8) + "/status";
        return Map.of("following", json.readTree(ask(path, token)).path("following").asBoolean(false));
    }

    private List<Map<String, Object>> people(String idsJson) {
        List<?> ids = json.readValue(idsJson, List.class);
        if (ids.isEmpty()) return List.of();
        return mongo.find(Query.query(new Criteria().andOperator(visible(), Criteria.where("id").in(ids))), User.class)
                .stream().map(this::summary).toList();
    }

    private String ask(String path, String token) {
        try {
            HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(social + path))
                    .timeout(Duration.ofSeconds(5)).header("Authorization", token).GET().build(), HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() == 200) return res.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException e) {
            // handled below
        }
        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The social service did not answer");
    }

    @PostMapping("/internal/notifications/email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void email(@RequestBody EmailRequest req) {
        if (req.userId() == null || req.subject() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId and subject are required");
        User u = mongo.findById(req.userId(), User.class);
        if (u == null || u.email == null || !mailer.configured()) return;
        String text = (req.title() == null ? "" : req.title() + "\n\n") + (req.message() == null ? "" : req.message());
        mailer.send(u.email, req.subject().replaceAll("[\\r\\n]+", " "), text);
    }
}
