package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;

class LoginThrottleTest {
    private final Map<String, Long> counts = new ConcurrentHashMap<>();
    private final LoginThrottle.Store store = new LoginThrottle.Store() {
        public long increment(String id, Instant e) { return counts.merge(id, 1L, Long::sum); }
        public void decrement(String id) { counts.merge(id, -1L, Long::sum); }
        public void delete(String id) { counts.remove(id); }
    };
    private LoginThrottle at(long second) {
        return new LoginThrottle(store, Clock.fixed(Instant.ofEpochSecond(second), ZoneOffset.UTC));
    }

    @Test void sixthGuessInAMinuteIsBlocked() {
        for (int i = 0; i < 5; i++) at(0).begin("a@b.c", "1.1.1.1");
        assertThrows(LoginThrottle.TooMany.class, () -> at(0).begin("a@b.c", "1.1.1.1"));
    }

    @Test void theOwnerCanStillSignInFromAnotherAddress() {
        for (int i = 0; i < 500; i++) {
            try { at(0).begin("a@b.c", "6.6.6.6"); } catch (LoginThrottle.TooMany ignored) { }
        }
        assertDoesNotThrow(() -> at(0).begin("a@b.c", "2.2.2.2"));
    }

    @Test void waitsGetLonger() {
        for (int minute = 0; minute < 3; minute++) {
            for (int i = 0; i < 5; i++) at(minute * 60L).begin("a@b.c", "1.1.1.1");
        }
        LoginThrottle.TooMany e = assertThrows(LoginThrottle.TooMany.class, () -> at(180).begin("a@b.c", "1.1.1.1"));
        assertEquals(720, e.seconds);
    }

    @Test void successClearsTheCount() {
        for (int i = 0; i < 4; i++) at(0).begin("a@b.c", "1.1.1.1");
        at(0).begin("a@b.c", "1.1.1.1").run();
        for (int i = 0; i < 5; i++) assertDoesNotThrow(() -> at(0).begin("a@b.c", "1.1.1.1"));
    }
}
