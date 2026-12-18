package com.brightforth.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Starts the whole service against a real MongoDB. Skipped unless BRIGHTFORTH_TEST_MONGODB_URI is set.
 * Point it at a throwaway database, for example:
 * BRIGHTFORTH_TEST_MONGODB_URI="mongodb://localhost:27017/brightforth_test" sh mvnw test -DskipTests=false
 */
@EnabledIfEnvironmentVariable(named = "BRIGHTFORTH_TEST_MONGODB_URI", matches = ".+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthIntegrationTest {
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry r) throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        KeyPair pair = g.generateKeyPair();
        String priv = Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded());
        String pub = Base64.getEncoder().encodeToString(pair.getPublic().getEncoded());
        String keyring = Files.createTempDirectory("brightforth-test").resolve("keyring").toString();
        String files = Files.createTempDirectory("brightforth-test-files").toString();
        r.add("storage.root", () -> files);
        r.add("spring.mongodb.uri", () -> System.getenv("BRIGHTFORTH_TEST_MONGODB_URI"));
        r.add("jwt.private-key", () -> priv);
        r.add("jwt.public-key", () -> pub);
        r.add("internal.api-key", () -> "integration-test-internal-api-key");
        r.add("kyc.hash-pepper", () -> "integration-test-pepper-32-characters");
        r.add("kyc.keyring-file", () -> keyring);
        r.add("admin.email", () -> "");
        r.add("admin.password", () -> "");
    }

    @Value("${local.server.port}")
    int port;

    private HttpResponse<String> call(String method, String path, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return HttpClient.newHttpClient().send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void healthIsPublic() throws Exception {
        assertEquals(200, call("GET", "/health", null).statusCode());
    }

    @Test
    void profileNeedsAToken() throws Exception {
        assertEquals(401, call("GET", "/api/v1/auth/me", null).statusCode());
    }

    @Test
    void adminApiNeedsAToken() throws Exception {
        assertEquals(401, call("GET", "/api/v1/admin/users", null).statusCode());
    }

    @Test
    void wrongCredentialsAreRefused() throws Exception {
        assertEquals(401, call("POST", "/api/v1/auth/login", "{\"email\":\"nobody@example.invalid\",\"password\":\"not-a-password\"}").statusCode());
    }

    @Test
    void registrationValidatesInput() throws Exception {
        assertEquals(400, call("POST", "/api/v1/auth/register", "{\"email\":\"nope\"}").statusCode());
    }

    @Test
    void forgotPasswordDoesNotRevealWhetherAnAccountExists() throws Exception {
        HttpResponse<String> r = call("POST", "/api/v1/auth/password/forgot", "{\"email\":\"nobody@example.invalid\"}");
        assertEquals(200, r.statusCode());
        assertTrue(r.body().contains("If that account exists, a code is on its way"));
    }

    @Test
    void openApiDescribesTheApi() throws Exception {
        HttpResponse<String> r = call("GET", "/v3/api-docs", null);
        assertEquals(200, r.statusCode());
        assertTrue(r.body().contains("/api/v1/auth/login"));
    }
}
