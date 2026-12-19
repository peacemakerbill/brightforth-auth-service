package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import java.security.Principal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/**
 * What people can see about each other, and what each person has chosen to hide. Everything shows until the
 * person switches a part off. Street address, postal code and date of birth are never part of this.
 */
@RestController
public class ProfileDetails {
    /** The parts of a profile a person can hide. */
    static final List<String> SECTIONS = List.of("email", "phone", "location");

    private final MongoTemplate mongo;

    public ProfileDetails(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    /** Which parts of my profile other people can see. */
    @GetMapping("/api/v1/auth/visibility")
    public Map<String, Boolean> mine(Principal me) {
        return shown(load(me.getName()));
    }

    /** Switch parts on or off. Send only the parts to change, for example {"phone": false}. */
    @PutMapping("/api/v1/auth/visibility")
    public Map<String, Boolean> change(Principal me, @RequestBody Map<String, Boolean> body) {
        User u = load(me.getName());
        Set<String> hide = new LinkedHashSet<>(u.hidden == null ? List.of() : u.hidden);
        for (String section : SECTIONS) {
            Boolean show = body.get(section);
            if (show == null) continue;
            if (show) hide.remove(section);
            else hide.add(section);
        }
        u.hidden = new ArrayList<>(hide);
        mongo.updateFirst(Query.query(Criteria.where("_id").is(u.id)), new Update().set("hidden", u.hidden), User.class);
        return shown(u);
    }

    /** What anyone signed in may see of one person: the username, and each part they have not hidden. */
    @GetMapping("/api/v1/auth/people/{id}")
    public Map<String, Object> person(Principal me, @PathVariable String id) {
        User u = mongo.findById(id, User.class);
        if (u == null || !listed(u)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Person not found");
        Set<String> hide = u.id.equals(me.getName()) || u.hidden == null ? Set.of() : new LinkedHashSet<>(u.hidden);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", u.id);
        add(out, "username", u.username);
        if (!hide.contains("email")) {
            add(out, "email", u.email);
            out.put("emailVerified", u.emailVerified);
        }
        if (!hide.contains("phone")) {
            add(out, "phone", u.phone);
            out.put("phoneVerified", u.phoneVerified);
        }
        if (!hide.contains("location")) {
            add(out, "country", u.country);
            add(out, "region", u.region);
            add(out, "city", u.city);
        }
        return out;
    }

    private static Map<String, Boolean> shown(User u) {
        Map<String, Boolean> out = new LinkedHashMap<>();
        for (String section : SECTIONS) out.put(section, u.hidden == null || !u.hidden.contains(section));
        return out;
    }

    private static boolean listed(User u) {
        boolean active = u.status == null || "ACTIVE".equals(u.status);
        return active && (u.email == null || !u.email.endsWith("@deleted.invalid"));
    }

    private static void add(Map<String, Object> out, String key, String value) {
        if (value != null && !value.isBlank()) out.put(key, value);
    }

    private User load(String id) {
        User u = mongo.findById(id, User.class);
        if (u == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found");
        return u;
    }
}
