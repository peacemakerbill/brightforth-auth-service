package com.brightforth.auth.services;

import io.jsonwebtoken.Jwts;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.json.JsonParserFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Talks to Google, Facebook, GitHub and Apple. A provider is available once its keys are in the environment. */
@Component
public class SocialProviders {
    public record Profile(String id, String email, boolean emailVerified, String firstName, String lastName) {}

    public static final List<String> ALL = List.of("google", "facebook", "github", "apple");

    private final Map<String, String> ids = new LinkedHashMap<>(), secrets = new LinkedHashMap<>();
    private final String publicUrl, testBase, appleTeam, appleKeyId, appleKey;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public SocialProviders(@Value("${social.google.client-id:}") String googleId, @Value("${social.google.client-secret:}") String googleSecret,
                           @Value("${social.facebook.client-id:}") String facebookId, @Value("${social.facebook.client-secret:}") String facebookSecret,
                           @Value("${social.github.client-id:}") String githubId, @Value("${social.github.client-secret:}") String githubSecret,
                           @Value("${social.apple.client-id:}") String appleId, @Value("${social.apple.team-id:}") String appleTeam,
                           @Value("${social.apple.key-id:}") String appleKeyId, @Value("${social.apple.private-key:}") String appleKey,
                           @Value("${social.public-url:http://localhost:9101}") String publicUrl,
                           @Value("${social.test-base:}") String testBase) {
        ids.put("google", googleId); secrets.put("google", googleSecret);
        ids.put("facebook", facebookId); secrets.put("facebook", facebookSecret);
        ids.put("github", githubId); secrets.put("github", githubSecret);
        ids.put("apple", appleId); secrets.put("apple", appleKey);
        this.appleTeam = appleTeam; this.appleKeyId = appleKeyId; this.appleKey = appleKey;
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

    public String authorizeUrl(String p, String state) {
        String base = switch (p) {
            case "google" -> "https://accounts.google.com/o/oauth2/v2/auth";
            case "facebook" -> "https://www.facebook.com/v23.0/dialog/oauth";
            case "github" -> "https://github.com/login/oauth/authorize";
            default -> "https://appleid.apple.com/auth/authorize";
        };
        String scope = switch (p) {
            case "google" -> "openid email profile";
            case "facebook" -> "email,public_profile";
            case "github" -> "read:user user:email";
            default -> "name email";
        };
        return base + "?response_type=code&client_id=" + enc(ids.get(p)) + "&redirect_uri=" + enc(callback(p))
                + "&scope=" + enc(scope) + "&state=" + enc(state) + ("apple".equals(p) ? "&response_mode=form_post" : "");
    }

    public Profile fetch(String p, String code) {
        String tokenUrl = switch (p) {
            case "google" -> "https://oauth2.googleapis.com/token";
            case "facebook" -> "https://graph.facebook.com/v23.0/oauth/access_token";
            case "github" -> testBase.isBlank() ? "https://github.com/login/oauth/access_token" : testBase + "/github/token";
            default -> "https://appleid.apple.com/auth/token";
        };
        String secret = "apple".equals(p) ? appleSecret() : secrets.get(p);
        String form = "grant_type=authorization_code&code=" + enc(code) + "&client_id=" + enc(ids.get(p))
                + "&client_secret=" + enc(secret) + "&redirect_uri=" + enc(callback(p));
        Map<String, Object> token = object(send(HttpRequest.newBuilder(URI.create(tokenUrl))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))));
        if ("apple".equals(p)) return apple(string(token.get("id_token")));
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

    /** The token comes straight from Apple over TLS, so its claims are read without a second signature check. */
    private Profile apple(String idToken) {
        if (idToken == null || idToken.split("\\.").length != 3) throw failed();
        Map<String, Object> c = object(new String(Base64.getUrlDecoder().decode(idToken.split("\\.")[1]), StandardCharsets.UTF_8));
        if (!"https://appleid.apple.com".equals(c.get("iss")) || !ids.get("apple").equals(c.get("aud"))) throw failed();
        return new Profile(string(c.get("sub")), string(c.get("email")), "true".equals(string(c.get("email_verified"))), null, null);
    }

    private String appleSecret() {
        try {
            String clean = appleKey.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
            PrivateKey key = KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(clean)));
            Instant now = Instant.now();
            return Jwts.builder().header().keyId(appleKeyId).and().issuer(appleTeam).subject(ids.get("apple"))
                    .audience().add("https://appleid.apple.com").and().issuedAt(Date.from(now))
                    .expiration(Date.from(now.plusSeconds(300))).signWith(key, Jwts.SIG.ES256).compact();
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("SOCIAL_APPLE_PRIVATE_KEY is not a valid .p8 key", e);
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
