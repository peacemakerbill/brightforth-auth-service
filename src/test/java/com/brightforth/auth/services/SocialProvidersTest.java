package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class SocialProvidersTest {
    private static void reply(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private static SocialProviders providers(HttpServer server) {
        String test = server == null ? "" : "http://127.0.0.1:" + server.getAddress().getPort();
        return new SocialProviders("g-id", "g-secret", "f-id", "f-secret", "h-id", "h-secret", "https://auth.example.com/", test);
    }

    @Test
    void onlyGoogleFacebookAndGitHubAreOffered() {
        assertEquals(List.of("google", "facebook", "github"), SocialProviders.ALL);
        SocialProviders p = providers(null);
        for (String name : SocialProviders.ALL) assertTrue(p.configured(name), name);
        assertFalse(p.configured("apple"));
        assertFalse(p.configured("x"));
    }

    @Test
    void aProviderWithoutBothKeysIsNotConfigured() {
        SocialProviders p = new SocialProviders("g-id", "", "", "f-secret", "", "", "https://auth.example.com", "");
        assertFalse(p.configured("google"));
        assertTrue(p.hasId("google"));
        assertFalse(p.hasSecret("google"));
        assertFalse(p.configured("facebook"));
        assertTrue(p.hasSecret("facebook"));
    }

    @Test
    void theCallbackAddressIsBuiltFromThePublicUrl() {
        assertEquals("https://auth.example.com/api/v1/auth/social/github/callback", providers(null).callbackUrl("github"));
    }

    @Test
    void eachProviderSendsPeopleToItsOwnSignInPageWithItsScopes() {
        SocialProviders p = providers(null);
        String callback = URLEncoder.encode("https://auth.example.com/api/v1/auth/social/google/callback", StandardCharsets.UTF_8);
        String google = p.authorizeUrl("google", "state-1");
        assertTrue(google.startsWith("https://accounts.google.com/o/oauth2/v2/auth?response_type=code&client_id=g-id"));
        assertTrue(google.contains("redirect_uri=" + callback));
        assertTrue(google.contains("scope=openid+email+profile"));
        assertTrue(google.contains("state=state-1"));
        assertTrue(p.authorizeUrl("facebook", "s").startsWith("https://www.facebook.com/v23.0/dialog/oauth?"));
        assertTrue(p.authorizeUrl("facebook", "s").contains("scope=email%2Cpublic_profile"));
        assertTrue(p.authorizeUrl("github", "s").startsWith("https://github.com/login/oauth/authorize?"));
        assertTrue(p.authorizeUrl("github", "s").contains("scope=read%3Auser+user%3Aemail"));
    }

    @Test
    void gitHubGivesBackTheProfileAndItsPrimaryVerifiedEmail() throws Exception {
        List<String> seen = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/github/token", ex -> {
            seen.add(ex.getRequestMethod() + " token " + new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            reply(ex, 200, "{\"access_token\":\"tok-1\",\"token_type\":\"bearer\"}");
        });
        server.createContext("/github/user", ex -> {
            seen.add("user " + ex.getRequestHeaders().getFirst("Authorization"));
            reply(ex, 200, "{\"id\":42,\"name\":\"Jane Q Doe\"}");
        });
        server.createContext("/github/emails", ex -> {
            seen.add("emails " + ex.getRequestHeaders().getFirst("Authorization"));
            reply(ex, 200, "[{\"email\":\"old@example.com\",\"primary\":false,\"verified\":true},"
                    + "{\"email\":\"jane@example.com\",\"primary\":true,\"verified\":true}]");
        });
        server.start();
        try {
            SocialProviders.Profile profile = providers(server).fetch("github", "code-1");
            assertEquals("42", profile.id());
            assertEquals("jane@example.com", profile.email());
            assertTrue(profile.emailVerified());
            assertEquals("Jane", profile.firstName());
            assertEquals("Doe", profile.lastName());
            String token = seen.stream().filter(s -> s.startsWith("POST token")).findFirst().orElseThrow();
            assertTrue(token.contains("grant_type=authorization_code"));
            assertTrue(token.contains("code=code-1"));
            assertTrue(token.contains("client_id=h-id"));
            assertTrue(token.contains("client_secret=h-secret"));
            assertTrue(seen.contains("user Bearer tok-1"));
            assertTrue(seen.contains("emails Bearer tok-1"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void aGitHubAccountWithoutAVerifiedPrimaryEmailComesBackWithoutOne() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/github/token", ex -> reply(ex, 200, "{\"access_token\":\"tok-2\"}"));
        server.createContext("/github/user", ex -> reply(ex, 200, "{\"id\":7}"));
        server.createContext("/github/emails", ex -> reply(ex, 200, "[{\"email\":\"a@example.com\",\"primary\":true,\"verified\":false}]"));
        server.start();
        try {
            SocialProviders.Profile profile = providers(server).fetch("github", "code-2");
            assertEquals("7", profile.id());
            assertNull(profile.email());
            assertFalse(profile.emailVerified());
            assertNull(profile.firstName());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void aFailingTokenCallIsReportedAsAFailedSignIn() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/github/token", ex -> reply(ex, 401, "{\"error\":\"bad_verification_code\"}"));
        server.start();
        try {
            assertThrows(ResponseStatusException.class, () -> providers(server).fetch("github", "bad"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void aTokenReplyWithoutAnAccessTokenIsReportedAsAFailedSignIn() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/github/token", ex -> reply(ex, 200, "{\"error\":\"bad_verification_code\"}"));
        server.start();
        try {
            assertThrows(ResponseStatusException.class, () -> providers(server).fetch("github", "bad"));
        } finally {
            server.stop(0);
        }
    }
}
