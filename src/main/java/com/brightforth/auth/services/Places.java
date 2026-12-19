package com.brightforth.auth.services;

import com.brightforth.auth.clients.HttpClients;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Finds addresses as a person types. Google Places is used when GOOGLE_MAPS_API_KEY is set in this service's .env, and
 * the key never leaves this service. Without it, or when Google cannot answer, OpenStreetMap data comes from Photon.
 */
@Service
public class Places {
    private static final Logger log = LoggerFactory.getLogger(Places.class);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(4);
    private static final String GOOGLE = "Google";
    private static final String OPEN_STREET_MAP = "OpenStreetMap";
    private static final int PER_MINUTE = 60;
    private static final int SHOWN = 6;

    /** One place. For Google the address fields are empty until details() is asked for the same id. */
    public record Suggestion(String id, String title, String subtitle, String address1, String address2, String city,
                             String region, String postalCode, String country, Double lat, Double lon) {}

    public record Result(String source, String attribution, List<Suggestion> items) {}

    public static class TooMany extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public TooMany() { super("Too many place searches", null, false, false); }
    }

    private final String googleKey;
    private final RestClient google;
    private final RestClient osm;
    private final Map<String, ConcurrentLinkedDeque<Long>> seen = new ConcurrentHashMap<>();
    private final Map<String, Result> cache = Collections.synchronizedMap(new LinkedHashMap<String, Result>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Result> eldest) { return size() > 400; }
    });

    public Places(@Value("${places.google-key:}") String googleKey,
                  @Value("${places.osm-url:https://photon.komoot.io}") String osmUrl) {
        this.googleKey = googleKey == null ? "" : googleKey.trim();
        this.google = HttpClients.outside("https://places.googleapis.com", READ_TIMEOUT);
        this.osm = HttpClients.outside(osmUrl, READ_TIMEOUT);
    }

    /** Lets each caller search {@value #PER_MINUTE} times a minute, so the form cannot be used to drain the provider. */
    public void allow(String caller) {
        long now = System.currentTimeMillis();
        ConcurrentLinkedDeque<Long> times = seen.computeIfAbsent(caller == null ? "" : caller, k -> new ConcurrentLinkedDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && now - times.peekFirst() > 60_000) times.pollFirst();
            if (times.size() >= PER_MINUTE) throw new TooMany();
            times.addLast(now);
        }
        if (seen.size() > 5000) {
            seen.entrySet().removeIf(e -> {
                Long last = e.getValue().peekLast();
                return last == null || now - last > 60_000;
            });
        }
    }

    public Result search(String query, String country, String session) {
        String q = query == null ? "" : query.trim();
        if (q.length() < 3) return new Result("", "", List.of());
        if (q.length() > 120) q = q.substring(0, 120);
        String cc = country == null ? "" : country.trim().toUpperCase(Locale.ROOT);
        if (!cc.matches("[A-Z]{2}")) cc = "";
        String key = cc + "|" + q.toLowerCase(Locale.ROOT);
        Result known = cache.get(key);
        if (known != null) return known;

        Result found = googleKey.isEmpty() ? null : searchGoogle(q, cc, session);
        if (found != null && !found.items().isEmpty()) return found;
        Result open = searchOpenStreetMap(q, cc);
        if (open != null && !open.items().isEmpty()) {
            cache.put(key, open);
            return open;
        }
        return new Result("", "", List.of());
    }

    /** The full address of a Google suggestion. OpenStreetMap suggestions already carry theirs. */
    public Suggestion details(String id, String session) {
        if (googleKey.isEmpty() || id == null || !id.startsWith("google:")) return null;
        String placeId = id.substring("google:".length());
        if (!placeId.matches("[A-Za-z0-9_-]{5,300}")) return null;
        String token = validSession(session);
        try {
            Map<String, Object> place = google.get()
                    .uri("/v1/places/" + placeId + "?languageCode=en" + (token == null ? "" : "&sessionToken=" + token))
                    .header("X-Goog-Api-Key", googleKey)
                    .header("X-Goog-FieldMask", "id,displayName,formattedAddress,addressComponents,location")
                    .retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {});
            return place == null ? null : fromGoogle(placeId, place);
        } catch (RuntimeException e) {
            log.warn("Google place details failed: {}", why(e));
            return null;
        }
    }

    // ----------------------------------------------------------------- Google

    private Result searchGoogle(String q, String cc, String session) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("input", q);
            body.put("languageCode", "en");
            if (!cc.isEmpty()) body.put("includedRegionCodes", List.of(cc.toLowerCase(Locale.ROOT)));
            String token = validSession(session);
            if (token != null) body.put("sessionToken", token);
            Map<String, Object> res = google.post().uri("/v1/places:autocomplete")
                    .header("X-Goog-Api-Key", googleKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {});
            List<Suggestion> items = new ArrayList<>();
            for (Object s : list(res == null ? null : res.get("suggestions"))) {
                Map<String, Object> p = map(map(s).get("placePrediction"));
                String placeId = text(p.get("placeId"));
                if (placeId == null) continue;
                Map<String, Object> format = map(p.get("structuredFormat"));
                String main = text(map(format.get("mainText")).get("text"));
                String full = text(map(p.get("text")).get("text"));
                String second = text(map(format.get("secondaryText")).get("text"));
                items.add(new Suggestion("google:" + placeId, main != null ? main : full, second == null ? "" : second,
                        null, null, null, null, null, null, null, null));
                if (items.size() >= SHOWN) break;
            }
            return new Result(GOOGLE, "Powered by Google", items);
        } catch (RuntimeException e) {
            log.warn("Google place search failed: {}", why(e));
            return null;
        }
    }

    static Suggestion fromGoogle(String placeId, Map<String, Object> place) {
        List<Object> parts = list(place.get("addressComponents"));
        String number = component(parts, false, "street_number");
        String route = component(parts, false, "route");
        String name = text(map(place.get("displayName")).get("text"));
        String formatted = text(place.get("formattedAddress"));
        String line = route != null ? (number != null ? number + " " + route : route) : name;
        Map<String, Object> at = map(place.get("location"));
        return new Suggestion("google:" + placeId,
                name != null ? name : line,
                formatted == null ? "" : formatted,
                line,
                component(parts, false, "sublocality_level_1", "sublocality", "neighborhood"),
                component(parts, false, "locality", "postal_town", "administrative_area_level_2", "sublocality_level_1"),
                component(parts, false, "administrative_area_level_1"),
                component(parts, false, "postal_code"),
                component(parts, true, "country"),
                number(at.get("latitude")), number(at.get("longitude")));
    }

    private static String component(List<Object> parts, boolean shortName, String... types) {
        for (String type : types) {
            for (Object part : parts) {
                Map<String, Object> m = map(part);
                if (!list(m.get("types")).contains(type)) continue;
                String v = text(m.get(shortName ? "shortText" : "longText"));
                if (v != null) return v;
            }
        }
        return null;
    }

    // ----------------------------------------------------------------- OpenStreetMap through Photon

    private Result searchOpenStreetMap(String q, String cc) {
        try {
            String near = cc.isEmpty() ? "" : Locale.of("", cc).getDisplayCountry(Locale.ENGLISH);
            String asked = near.isEmpty() ? q : q + ", " + near;
            Map<String, Object> res = osm.get().uri("/api/?q={q}&limit=15&lang=en", asked)
                    .retrieve().body(new ParameterizedTypeReference<Map<String, Object>>() {});
            List<Suggestion> items = new ArrayList<>();
            for (Object f : list(res == null ? null : res.get("features"))) {
                Suggestion s = fromPhoton(map(f));
                if (s == null) continue;
                if (!cc.isEmpty() && !cc.equals(s.country())) continue;
                items.add(s);
                if (items.size() >= SHOWN) break;
            }
            return new Result(OPEN_STREET_MAP, "Results from OpenStreetMap contributors", items);
        } catch (RuntimeException e) {
            log.warn("OpenStreetMap place search failed: {}", why(e));
            return null;
        }
    }

    static Suggestion fromPhoton(Map<String, Object> feature) {
        Map<String, Object> p = map(feature.get("properties"));
        String name = text(p.get("name"));
        String street = text(p.get("street"));
        String number = text(p.get("housenumber"));
        String streetLine = street == null ? null : (number != null ? number + " " + street : street);
        String line = streetLine != null ? streetLine : name;
        if (line == null) return null;
        String district = text(p.get("district"));
        String city = first(text(p.get("city")), text(p.get("locality")), district, text(p.get("county")));
        if (city == null && "place".equals(text(p.get("osm_key")))) city = name;
        String state = text(p.get("state"));
        String country = text(p.get("country"));
        String code = text(p.get("countrycode"));
        List<Object> at = list(map(feature.get("geometry")).get("coordinates"));
        List<String> where = new ArrayList<>();
        for (String s : new String[] {name != null ? streetLine : null, district, city, state, country}) {
            if (s != null && !where.contains(s)) where.add(s);
        }
        String kind = text(p.get("osm_type"));
        String osmId = text(p.get("osm_id"));
        String id = "osm:" + (kind == null ? "" : kind) + (osmId == null ? "" : osmId);
        return new Suggestion(id, name != null ? name : line, String.join(", ", where), line,
                district != null && !district.equals(city) ? district : null, city, state, text(p.get("postcode")),
                code == null ? null : code.toUpperCase(Locale.ROOT),
                at.size() == 2 ? number(at.get(1)) : null, at.size() == 2 ? number(at.get(0)) : null);
    }

    // ----------------------------------------------------------------- reading answers

    /** A Google session token groups the typing and the final pick into one billed session. */
    private static String validSession(String session) {
        return session != null && session.matches("[A-Za-z0-9_-]{8,36}") ? session : null;
    }

    private static String why(RuntimeException e) {
        return e instanceof RestClientResponseException r ? "HTTP " + r.getStatusCode().value() : e.getClass().getSimpleName();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(Object o) {
        return o instanceof List<?> l ? (List<Object>) l : List.of();
    }

    private static String text(Object o) {
        if (o == null) return null;
        String s = o.toString().trim();
        return s.isEmpty() ? null : s;
    }

    private static Double number(Object o) {
        return o instanceof Number n ? n.doubleValue() : null;
    }

    private static String first(String... values) {
        for (String v : values) if (v != null) return v;
        return null;
    }
}
