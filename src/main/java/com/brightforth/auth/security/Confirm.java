package com.brightforth.auth.security;

import com.brightforth.auth.config.JwtKeys;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.Instant;
import java.util.Date;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Short-lived proof that the person re-entered their password. It has no role, so it is useless as an access token. */
@Component
public class Confirm {
    private final PrivateKey privateKey;
    private final PublicKey publicKey;

    public Confirm(@Value("${jwt.private-key}") String privateKey, @Value("${jwt.public-key}") String publicKey) {
        this.privateKey = JwtKeys.privateKey(privateKey);
        this.publicKey = JwtKeys.publicKey(publicKey);
    }

    public String issue(String userId) {
        return Jwts.builder().subject(userId).claim("purpose", "confirm").issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(300))).signWith(privateKey, Jwts.SIG.RS256).compact();
    }

    public void require(String userId, String token) {
        if (token != null) {
            try {
                Claims c = Jwts.parser().verifyWith(publicKey).build().parseSignedClaims(token).getPayload();
                if ("confirm".equals(c.get("purpose", String.class)) && userId.equals(c.getSubject())) return;
            } catch (RuntimeException ignored) {
                // Falls through to the refusal below.
            }
        }
        throw new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED, "Confirm your password to continue");
    }
}
