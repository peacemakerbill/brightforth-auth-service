package com.brightforth.auth.services;

import com.brightforth.auth.clients.HttpClients;
import com.brightforth.auth.clients.PicturesClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Adds each person's profile picture and cover picture to what the directory tells the other services, so a chat list
 * or a search shows faces and not only initials. The pictures are kept by the social service. They are remembered for
 * thirty seconds, so a chat with fifty messages does not become fifty calls. If the social service cannot be reached,
 * people simply show their initials and nothing is remembered from that failure.
 */
@Service
public class Pictures {
    private static final long KEEP_MILLIS = Duration.ofSeconds(30).toMillis();
    private static final int MOST = 5000;
    private static final int BATCH = 100;

    private record Held(String avatar, String cover, long at) {}

    private final Function<List<String>, Map<String, Map<String, String>>> lookup;
    private final LongSupplier now;
    private final ConcurrentHashMap<String, Held> held = new ConcurrentHashMap<>();

    @Autowired
    public Pictures(@Value("${SOCIAL_SERVICE_URL:http://localhost:9102}") String socialUrl,
                    @Value("${internal.api-key}") String key) {
        PicturesClient client = HttpClients.internal(PicturesClient.class, socialUrl, key, Duration.ofSeconds(3));
        this.lookup = ids -> client.pictures(Map.of("ids", ids));
        this.now = System::currentTimeMillis;
    }

    Pictures(Function<List<String>, Map<String, Map<String, String>>> lookup, LongSupplier now) {
        this.lookup = lookup;
        this.now = now;
    }

    /** Puts profilePictureUrl and coverUrl on each person who has them. The maps must be changeable. */
    public void addTo(List<Map<String, Object>> people) {
        long t = now.getAsLong();
        List<String> missing = new ArrayList<>();
        for (Map<String, Object> person : people) {
            String id = idOf(person);
            if (id == null) continue;
            Held h = held.get(id);
            if ((h == null || t - h.at() >= KEEP_MILLIS) && !missing.contains(id)) missing.add(id);
        }
        for (int i = 0; i < missing.size(); i += BATCH) {
            List<String> batch = List.copyOf(missing.subList(i, Math.min(i + BATCH, missing.size())));
            try {
                Map<String, Map<String, String>> got = lookup.apply(batch);
                if (held.size() >= MOST) held.clear();
                for (String id : batch) {
                    Map<String, String> m = got == null ? null : got.get(id);
                    held.put(id, new Held(m == null ? null : m.get("avatarUrl"), m == null ? null : m.get("coverUrl"), t));
                }
            } catch (RuntimeException e) {
                // The social service is busy. Older pictures, if there are any, are still used below.
                break;
            }
        }
        for (Map<String, Object> person : people) {
            String id = idOf(person);
            Held h = id == null ? null : held.get(id);
            if (h == null) continue;
            if (h.avatar() != null && !h.avatar().isBlank()) person.put("profilePictureUrl", h.avatar());
            if (h.cover() != null && !h.cover().isBlank()) person.put("coverUrl", h.cover());
        }
    }

    private static String idOf(Map<String, Object> person) {
        Object id = person.get("id");
        return id == null ? null : id.toString();
    }
}
