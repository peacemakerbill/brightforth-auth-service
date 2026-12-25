package com.brightforth.auth.services;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Talks to Google, Facebook, GitHub and X. A provider is available once its keys are in the environment. */
@Component
public class SocialProviders {
    public record Profile(String id, String email, boolean emailVerified, String firstName, String lastName) {}

    public static final List<String> ALL = List.of("google", "facebook", "github", "x");

    private final Map<String, String> ids = new LinkedHashMap<>(), secrets = new LinkedHashMap<>();
    private static final SecureRandom RANDOM = new SecureRandom();
    private final String publicUrl, testBase;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public SocialProviders(@Value("${social.google.client-id:}") String googleId, @Value("${social.google.client-secret:}") String googleSecret,
                           @Value("${social.facebook.client-id:}") String facebookId, @Value("${social.facebook.client-secret:}") String facebookSecret,
                           @Value("${social.github.client-id:}") String githubId, @Value("${social.github.client-secret:}") String githubSecret,
                           @Value("${social.x.client-id:}") String xId, @Value("${social.x.client-secret:}") String xSecret,
                           @Value("${social.public-url:http://localhost:9101}") String publicUrl,
                           @Value("${social.test-base:}") String testBase) {
        ids.put("google", googleId); secrets.put("google", googleSecret);
        ids.put("facebook", facebookId); secrets.put("facebook", facebookSecret);
        ids.put("github", githubId); secrets.put("github", githubSecret);
        ids.put("x", xId); secrets.put("x", xSecret);
        this.publicUrl = publicUrl.replaceAll("/+$", ""); this.testBase = testBase;
    }

    public boolean configured(String p) {
        return ALL.contains(p) && !ids.get(p).isBlank() && !secrets.get(p).isBlank();
    }

    private String callback(String p) {
        return publicUrl + "/api/v1/auth/social/" + p + "/callback";
    }

    /** The address to register with the provider as the redirect or callback URL. */
    public String callbackUrl(String p) {
        return callback(p);
    }

    public boolean hasId(String p) {
        return ALL.contains(p) && !ids.get(p).isBlank();
    }

    public boolean hasSecret(String p) {
        return ALL.contains(p) && !secrets.get(p).isBlank();
    }

    /** X wants a PKCE challenge on every sign-in, so its flows keep a secret verifier that only this service knows. */
    public boolean usesPkce(String p) {
        return "x".equals(p);
    }

    public static String newVerifier() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String challenge(String verifier) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public String authorizeUrl(String p, String state, String verifier) {
        String base = switch (p) {
            case "google" -> "https://accounts.google.com/o/oauth2/v2/auth";
            case "facebook" -> "https://www.facebook.com/v23.0/dialog/oauth";
            case "github" -> "https://github.com/login/oauth/authorize";
            default -> "https://x.com/i/oauth2/authorize";
        };
        String scope = switch (p) {
            case "google" -> "openid email profile";
            case "facebook" -> "email,public_profile";
            case "github" -> "read:user user:email";
            default -> "users.read tweet.read users.email";
        };
        return base + "?response_type=code&client_id=" + enc(ids.get(p)) + "&redirect_uri=" + enc(callback(p))
                + "&scope=" + enc(scope) + "&state=" + enc(state)
                + (usesPkce(p) && verifier != null ? "&code_challenge=" + challenge(verifier) + "&code_challenge_method=S256" : "");
    }

    public Profile fetch(String p, String code, String verifier) {
        String tokenUrl = switch (p) {
            case "google" -> "https://oauth2.googleapis.com/token";
            case "facebook" -> "https://graph.facebook.com/v23.0/oauth/access_token";
            case "github" -> testBase.isBlank() ? "https://github.com/login/oauth/access_token" : testBase + "/github/token";
            default -> testBase.isBlank() ? "https://api.x.com/2/oauth2/token" : testBase + "/x/token";
        };
        String form = "grant_type=authorization_code&code=" + enc(code) + "&client_id=" + enc(ids.get(p)) + "&redirect_uri=" + enc(callback(p));
        HttpRequest.Builder exchange = HttpRequest.newBuilder(URI.create(tokenUrl)).header("Content-Type", "application/x-www-form-urlencoded");
        if (usesPkce(p)) {
            if (verifier == null) throw failed();
            form += "&code_verifier=" + enc(verifier);
            exchange.header("Authorization", "Basic " + Base64.getEncoder().encodeToString((ids.get(p) + ":" + secrets.get(p)).getBytes(StandardCharsets.UTF_8)));
        } else {
            form += "&client_secret=" + enc(secrets.get(p));
        }
        Map<String, Object> token = object(send(exchange.POST(HttpRequest.BodyPublishers.ofString(form))));
        String access = string(token.get("access_token"));
        if (access == null) throw failed();
        switch (p) {
            case "google" -> {
                Map<String, Object> me = object(get("https://openidconnect.googleapis.com/v1/userinfo", access));
                return new Profile(string(me.get("sub")), string(me.get("email")), "true".equals(string(me.get("email_verified"))),
                        string(me.get("given_name")), string(me.get("family_name")));
            }
            case "facebook" -> {
                Map<String, Object> me = object(get("https://graph.facebook.com/v23.0/me?fields=id,first_name,last_name,email", access));
                // Facebook does not say whether the address is verified, so it is never used to join an existing account.
                return new Profile(string(me.get("id")), string(me.get("email")), false, string(me.get("first_name")), string(me.get("last_name")));
            }
            case "x" -> {
                String api = testBase.isBlank() ? "https://api.x.com" : testBase + "/x";
                if (!(object(get(api + "/2/users/me?user.fields=confirmed_email,name", access)).get("data") instanceof Map<?, ?> me)) throw failed();
                // confirmed_email is only filled in when the person agreed to share it, and only with an address X has confirmed.
                String email = string(me.get("confirmed_email"));
                String name = string(me.get("name"));
                String[] words = name == null ? new String[0] : name.trim().split("\\s+");
                return new Profile(string(me.get("id")), email, email != null,
                        words.length > 0 ? words[0] : null, words.length > 1 ? words[words.length - 1] : null);
            }
            default -> {
                String api = testBase.isBlank() ? "https://api.github.com" : testBase + "/github";
                Map<String, Object> me = object(get(api + "/user", access));
                String email = null;
                for (Object o : JsonParserFactory.getJsonParser().parseList(get(api + (testBase.isBlank() ? "/user/emails" : "/emails"), access))) {
                    if (o instanceof Map<?, ?> m && Boolean.TRUE.equals(m.get("primary")) && Boolean.TRUE.equals(m.get("verified"))) email = string(m.get("email"));
                }
                String name = string(me.get("name"));
                String[] words = name == null ? new String[0] : name.trim().split("\\s+");
                return new Profile(string(me.get("id")), email, email != null,
                        words.length > 0 ? words[0] : null, words.length > 1 ? words[words.length - 1] : null);
            }
        }
    }

    private String get(String url, String access) {
        return send(HttpRequest.newBuilder(URI.create(url)).header("Authorization", "Bearer " + access).GET());
    }

    private String send(HttpRequest.Builder b) {
        try {
            HttpResponse<String> r = http.send(b.timeout(Duration.ofSeconds(20)).header("Accept", "application/json")
                    .header("User-Agent", "Brightforth").build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() != 200) {
                System.err.println("Social sign-in: " + b.build().uri().getHost() + " answered " + r.statusCode());
                throw failed();
            }
            return r.body();
        } catch (java.io.IOException e) {
            throw failed();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw failed();
        }
    }

    private static Map<String, Object> object(String json) {
        return JsonParserFactory.getJsonParser().parseMap(json);
    }

    private static String string(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static ResponseStatusException failed() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The sign-in provider did not complete the request. Try again");
    }
}
