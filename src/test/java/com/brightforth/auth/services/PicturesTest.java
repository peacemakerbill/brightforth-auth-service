package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class PicturesTest {
    private final AtomicLong clock = new AtomicLong(1_000);
    private final AtomicInteger calls = new AtomicInteger();
    private final List<List<String>> asked = new ArrayList<>();
    private final Map<String, Map<String, String>> social = new HashMap<>(Map.of(
            "u1", Map.of("avatarUrl", "/api/v1/media/aaaaaaaaaaaaaaaaaaaaaaaa", "coverUrl", "/api/v1/media/bbbbbbbbbbbbbbbbbbbbbbbb"),
            "u2", Map.of("avatarUrl", "https://example.invalid/me.png")));
    private boolean down;

    private Pictures pictures() {
        return new Pictures(ids -> {
            calls.incrementAndGet();
            asked.add(ids);
            if (down) throw new IllegalStateException("social service unavailable");
            Map<String, Map<String, String>> out = new HashMap<>();
            for (String id : ids) if (social.containsKey(id)) out.put(id, social.get(id));
            return out;
        }, clock::get);
    }

    private static Map<String, Object> person(String id) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", id);
        return m;
    }

    @Test
    void addsThePictureAndTheCoverToEveryoneWhoHasThem() {
        Map<String, Object> a = person("u1"), b = person("u2"), c = person("u3");
        pictures().addTo(List.of(a, b, c));
        assertEquals("/api/v1/media/aaaaaaaaaaaaaaaaaaaaaaaa", a.get("profilePictureUrl"));
        assertEquals("/api/v1/media/bbbbbbbbbbbbbbbbbbbbbbbb", a.get("coverUrl"));
        assertEquals("https://example.invalid/me.png", b.get("profilePictureUrl"));
        assertFalse(b.containsKey("coverUrl"));
        assertFalse(c.containsKey("profilePictureUrl"));
        assertEquals(1, calls.get());
    }

    @Test
    void remembersAnAnswerForThirtySecondsAndAsksOnceForManyPeople() {
        Pictures p = pictures();
        p.addTo(List.of(person("u1"), person("u1"), person("u2")));
        assertEquals(List.of("u1", "u2"), asked.get(0));
        clock.addAndGet(29_000);
        p.addTo(List.of(person("u1")));
        assertEquals(1, calls.get());
        clock.addAndGet(2_000);
        p.addTo(List.of(person("u1")));
        assertEquals(2, calls.get());
    }

    @Test
    void aNewPictureShowsOnceTheOldAnswerHasExpired() {
        Pictures p = pictures();
        Map<String, Object> first = person("u2");
        p.addTo(List.of(first));
        social.put("u2", Map.of("avatarUrl", "https://example.invalid/new.png"));
        clock.addAndGet(31_000);
        Map<String, Object> second = person("u2");
        p.addTo(List.of(second));
        assertEquals("https://example.invalid/new.png", second.get("profilePictureUrl"));
    }

    @Test
    void whenTheSocialServiceIsDownPeopleAreStillReturnedAndNothingIsRemembered() {
        Pictures p = pictures();
        down = true;
        Map<String, Object> a = person("u1");
        p.addTo(List.of(a));
        assertNull(a.get("profilePictureUrl"));
        down = false;
        Map<String, Object> again = person("u1");
        p.addTo(List.of(again));
        assertEquals("/api/v1/media/aaaaaaaaaaaaaaaaaaaaaaaa", again.get("profilePictureUrl"));
    }

    @Test
    void anOlderAnswerIsStillUsedWhenTheSocialServiceGoesDown() {
        Pictures p = pictures();
        p.addTo(List.of(person("u1")));
        clock.addAndGet(60_000);
        down = true;
        Map<String, Object> a = person("u1");
        p.addTo(List.of(a));
        assertEquals("/api/v1/media/aaaaaaaaaaaaaaaaaaaaaaaa", a.get("profilePictureUrl"));
    }

    @Test
    void peopleWithoutAnIdAreLeftAlone() {
        Map<String, Object> nobody = new HashMap<>();
        pictures().addTo(List.of(nobody));
        assertEquals(0, calls.get());
        assertFalse(nobody.containsKey("profilePictureUrl"));
    }
}
