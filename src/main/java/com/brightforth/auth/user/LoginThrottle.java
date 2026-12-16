package com.brightforth.auth.user;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Limits password guessing. An attempt is counted before the password is checked, so parallel guesses
 * cannot slip through. Rules run in order and stop at the first one that is full, so one noisy client
 * cannot use up the account-wide allowance and lock the owner out.
 */
final class LoginThrottle {
    interface Store {
        /** Atomically adds one and returns the new count. */
        long increment(String id, Instant expiresAt);
        void decrement(String id);
        void delete(String id);
    }

    static final class TooMany extends RuntimeException {
        @java.io.Serial
        private static final long serialVersionUID = 1L;
        final long seconds;
        TooMany(long seconds) { this.seconds = seconds; }
    }

    private enum Scope { PAIR, IP, ACCOUNT }
    private record Rule(Scope scope, int limit, Duration window) {}

    private static final List<Rule> RULES = List.of(
            new Rule(Scope.PAIR, 5, Duration.ofMinutes(1)),
            new Rule(Scope.PAIR, 15, Duration.ofMinutes(15)),
            new Rule(Scope.PAIR, 40, Duration.ofHours(6)),
            new Rule(Scope.IP, 100, Duration.ofMinutes(15)),
            new Rule(Scope.ACCOUNT, 100, Duration.ofHours(1)));

    private final Store store;
    private final Clock clock;

    LoginThrottle(Store store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    /** Counts one attempt. Returns what to run if the password turns out to be right. */
    Runnable begin(String email, String ip) {
        long now = clock.instant().getEpochSecond();
        List<Runnable> onSuccess = new ArrayList<>();
        for (Rule r : RULES) {
            String subject = switch (r.scope()) {
                case PAIR -> email + "|" + ip;
                case IP -> ip;
                case ACCOUNT -> email;
            };
            long size = r.window().toSeconds();
            long end = (now / size + 1) * size;
            String id = r.scope() + ":" + size + ":" + (now / size) + ":" + sha256(subject);
            if (store.increment(id, Instant.ofEpochSecond(end + 60)) > r.limit()) throw new TooMany(end - now);
            onSuccess.add(r.scope() == Scope.PAIR ? () -> store.delete(id) : () -> store.decrement(id));
        }
        return () -> onSuccess.forEach(Runnable::run);
    }

    private static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
