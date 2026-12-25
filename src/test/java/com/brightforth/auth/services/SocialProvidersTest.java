package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class SocialProvidersTest {
    private static final String CALLBACK = "https://auth.example.com/api/v1/auth/social/x/callback";

    private static void reply(HttpExchange exchange, int status, String json) throws IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private static SocialProviders providers(HttpServer server) {
        String test = server == null ? "" : "http://127.0.0.1:" + server.getAddress().getPort();
        return new SocialProviders("", "", "", "", "", "", "x-client", "x-secret", "https://auth.example.com/", test);
    }

    @Test
    void xIsTheFourthProviderAndApplesIsGone() {
        assertEquals(List.of("google", "facebook", "github", "x"), SocialProviders.ALL);
        assertTrue(providers(null).configured("x"));
        assertFalse(providers(null).configured("apple"));
    }

    @Test
    void theChallengeIsTheOneInRfc7636() {
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", SocialProviders.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"));
        String verifier = SocialProviders.newVerifier();
        assertTrue(verifier.matches("[A-Za-z0-9_-]{43}"));
    }

    @Test
    void theXAddressCarriesTheChallengeAndTheEmailScope() {
        SocialProviders p = providers(null);
        String verifier = SocialProviders.newVerifier();
        String url = p.authorizeUrl("x", "state-1", verifier);
        assertTrue(url.startsWith("https://x.com/i/oauth2/authorize?response_type=code&client_id=x-client"));
        assertTrue(url.contains("redirect_uri=" + java.net.URLEncoder.encode(CALLBACK, StandardCharsets.UTF_8)));
        assertTrue(url.contains("scope=users.read+tweet.read+users.email"));
        assertTrue(url.contains("state=state-1"));
        assertTrue(url.contains("code_challenge=" + SocialProviders.challenge(verifier) + "&code_challenge_method=S256"));
        assertTrue(p.usesPkce("x"));
    }

    @Test
    void theOtherProvidersStayWithoutPkce() {
        SocialProviders p = providers(null);
        assertFalse(p.usesPkce("github"));
        assertFalse(p.authorizeUrl("github", "s", null).contains("code_challenge"));
    }

    @Test
    void xGivesBackTheProfileAfterAPkceExchangeWithABasicHeader() throws Exception {
        List<String> seen = new CopyOnWriteArrayList<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/x/token", exchange -> {
            seen.add(exchange.getRequestHeaders().getFirst("Authorization"));
            seen.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            reply(exchange, 200, "{\"token_type\":\"bearer\",\"access_token\":\"user-token\",\"expires_in\":7200}");
        });
        server.createContext("/x/2/users/me", exchange -> {
            seen.add(exchange.getRequestHeaders().getFirst("Authorization"));
            seen.add(exchange.getRequestURI().getRawQuery());
            reply(exchange, 200, "{\"data\":{\"id\":\"2244994945\",\"name\":\"Ada Augusta Lovelace\",\"confirmed_email\":\"ada@example.com\"}}");
        });
        server.start();
        try {
            SocialProviders.Profile profile = providers(server).fetch("x", "the-code", "the-verifier");
            assertEquals("2244994945", profile.id());
            assertEquals("ada@example.com", profile.email());
            assertTrue(profile.emailVerified());
            assertEquals("Ada", profile.firstName());
            assertEquals("Lovelace", profile.lastName());
            assertEquals("Basic " + Base64.getEncoder().encodeToString("x-client:x-secret".getBytes(StandardCharsets.UTF_8)), seen.get(0));
            String form = seen.get(1);
            assertTrue(form.contains("grant_type=authorization_code"));
            assertTrue(form.contains("code=the-code"));
            assertTrue(form.contains("code_verifier=the-verifier"));
            assertTrue(form.contains("redirect_uri=" + java.net.URLEncoder.encode(CALLBACK, StandardCharsets.UTF_8)));
            assertFalse(form.contains("client_secret"));
            assertEquals("Bearer user-token", seen.get(2));
            assertEquals("user.fields=confirmed_email,name", seen.get(3));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void anXAccountWithoutAnEmailComesBackWithoutOne() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/x/token", exchange -> reply(exchange, 200, "{\"access_token\":\"t\"}"));
        server.createContext("/x/2/users/me", exchange -> reply(exchange, 200, "{\"data\":{\"id\":\"7\",\"name\":\"Solo\"}}"));
        server.start();
        try {
            SocialProviders.Profile profile = providers(server).fetch("x", "c", "v");
            assertEquals("7", profile.id());
            assertNull(profile.email());
            assertFalse(profile.emailVerified());
            assertEquals("Solo", profile.firstName());
            assertNull(profile.lastName());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void xRefusesAnExchangeWithoutTheVerifier() {
        assertThrows(ResponseStatusException.class, () -> providers(null).fetch("x", "c", null));
    }

    @Test
    void aFailingXTokenCallIsReportedAsAFailedSignIn() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/x/token", exchange -> reply(exchange, 401, "{\"error\":\"invalid_client\"}"));
        server.start();
        try {
            assertNotNull(assertThrows(ResponseStatusException.class, () -> providers(server).fetch("x", "c", "v")));
        } finally {
            server.stop(0);
        }
    }
}
