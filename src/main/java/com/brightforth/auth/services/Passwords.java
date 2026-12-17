package com.brightforth.auth.services;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Refuses passwords that are easy to guess or that appear many times in known leaks. */
public final class Passwords {
    private static final Set<String> COMMON = Set.of(
            "password123", "password1234", "password12345", "password123456", "passw0rd123", "qwertyuiop", "qwerty12345",
            "qwerty123456", "1q2w3e4r5t", "1q2w3e4r5t6y", "1234567890", "0123456789", "12345678910", "123456789a",
            "iloveyou123", "welcome123", "welcome1234", "letmein1234", "admin12345", "administrator", "changeme123",
            "abcdefghij", "abc1234567", "football123", "sunshine123", "princess123", "brightforth", "brightforth1",
            "brightforth123", "safaricom123", "nairobi123", "kenya12345", "mpesa12345");

    private Passwords() {}

    public static void check(String password) {
        String p = password.toLowerCase(Locale.ROOT);
        if (COMMON.contains(p) || p.chars().distinct().count() < 4) {
            throw weak("That password is too easy to guess. Try three or four unrelated words");
        }
        if (leaked(password)) throw weak("That password has appeared in data leaks on other sites. Choose a different one");
    }

    /** Asks Have I Been Pwned, sending only the first five characters of a hash. If it cannot be reached, the password is allowed. */
    private static boolean leaked(String password) {
        if ("false".equalsIgnoreCase(System.getenv("PASSWORD_CHECK_LEAKED"))) return false;
        try {
            String h = HexFormat.of().withUpperCase().formatHex(MessageDigest.getInstance("SHA-1").digest(password.getBytes(StandardCharsets.UTF_8)));
            HttpResponse<String> r = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()
                    .send(HttpRequest.newBuilder(URI.create("https://api.pwnedpasswords.com/range/" + h.substring(0, 5)))
                            .timeout(Duration.ofSeconds(3)).header("Add-Padding", "true").build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 200) return false;
            for (String line : r.body().split("\\R")) {
                String[] parts = line.trim().split(":");
                if (parts.length == 2 && parts[0].equals(h.substring(5))) return Long.parseLong(parts[1].trim()) >= 100;
            }
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private static ResponseStatusException weak(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
