package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * For the social service: everyone who can be followed, with the people closest to the person asking first. Closeness comes
 * from the address on the account: the same city, then the same region, then the same country, then everyone else.
 * Only the id, name, username and how close they are leave here. The address itself never does.
 */
@RestController
public class People {
    public record Nearby(String viewerId, List<String> exclude, Integer limit, Integer offset) {}

    private final MongoTemplate mongo;

    public People(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    @PostMapping("/internal/people/nearby")
    public List<Map<String, Object>> nearby(@RequestBody Nearby req) {
        int limit = Math.max(1, Math.min(req.limit() == null ? 40 : req.limit(), 100));
        int skip = Math.max(0, req.offset() == null ? 0 : req.offset());
        User me = req.viewerId() == null ? null : mongo.findById(req.viewerId(), User.class);

        Set<String> leave = new HashSet<>();
        if (req.exclude() != null) leave.addAll(req.exclude());
        if (req.viewerId() != null) leave.add(req.viewerId());
        Criteria base = new Criteria().andOperator(
                Criteria.where("status").in(null, "ACTIVE"),
                Criteria.where("role").in("USER", "SPONSOR"),
                new Criteria().orOperator(Criteria.where("activationRequired").ne(true), Criteria.where("emailVerified").is(true)),
                Criteria.where("email").not().regex("@deleted\\.invalid$"),
                Criteria.where("id").nin(leave));

        List<String> labels = new ArrayList<>();
        List<Criteria> matches = new ArrayList<>();
        String country = clean(me == null ? null : me.country);
        String region = clean(me == null ? null : me.region);
        String city = clean(me == null ? null : me.city);
        Criteria shown = Criteria.where("hidden").ne("location");
        if (country != null) {
            if (city != null) {
                labels.add("In your city");
                matches.add(new Criteria().andOperator(Criteria.where("country").is(country), same("city", city), shown));
            }
            if (region != null) {
                labels.add("In your region");
                matches.add(new Criteria().andOperator(Criteria.where("country").is(country), same("region", region), shown));
            }
            labels.add("In your country");
            matches.add(new Criteria().andOperator(Criteria.where("country").is(country), shown));
        }

        List<Map<String, Object>> out = new ArrayList<>();
        int remaining = limit;
        for (int tier = 0; tier <= matches.size() && remaining > 0; tier++) {
            List<Criteria> parts = new ArrayList<>();
            parts.add(base);
            if (tier < matches.size()) parts.add(matches.get(tier));
            if (tier > 0) parts.add(new Criteria().norOperator(matches.subList(0, tier).toArray(new Criteria[0])));
            Criteria here = new Criteria().andOperator(parts.toArray(new Criteria[0]));
            long count = mongo.count(Query.query(here), User.class);
            if (skip >= count) {
                skip -= (int) count;
                continue;
            }
            Query page = Query.query(here).with(Sort.by(Sort.Direction.DESC, "id")).skip(skip).limit(remaining);
            List<User> found = mongo.find(page, User.class);
            String label = tier < labels.size() ? labels.get(tier) : null;
            for (User u : found) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", u.id);
                m.put("name", u.name == null || u.name.isBlank() ? "Brightforth member" : u.name);
                m.put("username", u.username);
                if (label != null) m.put("place", label);
                out.add(m);
            }
            remaining -= found.size();
            skip = 0;
        }
        return out;
    }

    private static Criteria same(String field, String value) {
        return Criteria.where(field).regex("^" + Pattern.quote(value) + "$", "i");
    }

    private static String clean(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
