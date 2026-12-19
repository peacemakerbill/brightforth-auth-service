package com.brightforth.auth.controllers;

import com.brightforth.auth.clients.HttpClients;
import com.brightforth.auth.clients.SocialClient;
import com.brightforth.auth.models.User;
import com.brightforth.auth.services.Emails;
import com.brightforth.auth.services.Mailer;
import com.brightforth.auth.services.Pictures;
import java.security.Principal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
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
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Who a person is, as the other services see them: id, username, names and the pictures they chose. An email address
 * or role is included only when people ask about themselves. A search also finds people by the start of their email
 * address, and shows the address only for people who have not hidden it from their profile.
 */
@RestController
public class Directory {
    public record EmailRequest(String userId, String subject, String title, String message) {}

    private static final String BASE = "/api/v1/directory";
    private final MongoTemplate mongo;
    private final Mailer mailer;
    private final SocialClient social;
    private final Pictures pictures;

    public Directory(MongoTemplate mongo, Pictures pictures,
                     @Value("${mail.host:}") String mailHost, @Value("${mail.port:587}") int mailPort,
                     @Value("${mail.username:}") String mailUser, @Value("${mail.password:}") String mailPassword,
                     @Value("${mail.from:no-reply@brightforth.local}") String mailFrom,
                     @Value("${mail.log-codes:false}") boolean logCodes,
                     @Value("${SOCIAL_SERVICE_URL:http://localhost:9102}") String social) {
        this.mongo = mongo;
        this.pictures = pictures;
        this.mailer = new Mailer(mailHost, mailPort, mailUser, mailPassword, mailFrom, logCodes);
        this.social = HttpClients.asUser(SocialClient.class, social, Duration.ofSeconds(5));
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

    private static boolean hides(User u, String part) {
        return u.hidden != null && u.hidden.contains(part);
    }

    private List<Map<String, Object>> summaries(List<User> users, boolean withEmail) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (User u : users) {
            Map<String, Object> m = summary(u);
            if (withEmail && !hides(u, "email")) m.put("email", u.email);
            out.add(m);
        }
        pictures.addTo(out);
        return out;
    }

    @GetMapping(BASE + "/me")
    public Map<String, Object> me(Principal who) {
        User u = mongo.findById(who.getName(), User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in again");
        Map<String, Object> m = summary(u);
        m.put("email", u.email);
        m.put("role", u.role);
        pictures.addTo(List.of(m));
        return m;
    }

    @GetMapping(BASE + "/users/{id}")
    public Map<String, Object> user(@PathVariable String id) {
        User u = mongo.findById(id, User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Person not found");
        Map<String, Object> m = summary(u);
        pictures.addTo(List.of(m));
        return m;
    }

    @GetMapping(BASE + "/search")
    public List<Map<String, Object>> search(@RequestParam String query) {
        String q = query.trim();
        if (q.length() < 2 || q.length() > 80) return List.of();
        String like = Pattern.quote(q);
        Criteria byEmail = new Criteria().andOperator(
                Criteria.where("email").regex("^" + like, "i"), Criteria.where("hidden").ne("email"));
        Criteria match = new Criteria().orOperator(
                Criteria.where("username").regex(like, "i"), Criteria.where("name").regex(like, "i"), byEmail);
        return summaries(mongo.find(Query.query(new Criteria().andOperator(visible(), match)).limit(20), User.class), true);
    }

    @GetMapping(BASE + "/users")
    public List<Map<String, Object>> users() {
        return summaries(mongo.find(Query.query(visible()).limit(50), User.class), false);
    }

    @GetMapping(BASE + "/me/following")
    public List<Map<String, Object>> following(@RequestHeader("Authorization") String token) {
        return people(ask(() -> social.following(token)));
    }

    @GetMapping(BASE + "/me/followers")
    public List<Map<String, Object>> followers(@RequestHeader("Authorization") String token) {
        return people(ask(() -> social.followers(token)));
    }

    @GetMapping(BASE + "/follows/{id}")
    public Map<String, Object> follows(@PathVariable String id, @RequestHeader("Authorization") String token) {
        Map<String, Object> answer = ask(() -> social.status(id, token));
        return Map.of("following", answer != null && Boolean.TRUE.equals(answer.get("following")));
    }

    private List<Map<String, Object>> people(List<String> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        return summaries(mongo.find(Query.query(new Criteria().andOperator(visible(), Criteria.where("id").in(ids))), User.class), false);
    }

    private <T> T ask(Supplier<T> call) {
        try {
            return call.get();
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The social service did not answer");
        }
    }

    @PostMapping("/internal/notifications/email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void email(@RequestBody EmailRequest req) {
        if (req.userId() == null || req.subject() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId and subject are required");
        User u = mongo.findById(req.userId(), User.class);
        if (u == null || u.email == null || !mailer.configured()) return;
        String subject = req.subject().replaceAll("[\\r\\n]+", " ");
        mailer.send(u.email, subject, Emails.message(req.title() == null || req.title().isBlank() ? subject : req.title(), req.message()));
    }
}
