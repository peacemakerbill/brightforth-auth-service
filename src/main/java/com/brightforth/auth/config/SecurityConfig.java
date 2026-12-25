package com.brightforth.auth.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.security.PublicKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class SecurityConfig {

    @Bean
    UserDetailsService noGeneratedUser() {
        return name -> { throw new UsernameNotFoundException("Token authentication only"); };
    }

    @Bean
    SecurityFilterChain chain(HttpSecurity http,
                              @Value("${jwt.public-key}") String publicKey,
                              @Value("${internal.api-key}") String internalKey,
                              @Value("${app.allowed-origins}") List<String> origins,
                              @Value("${social.public-url:http://localhost:9101}") String publicUrl,
                              org.springframework.data.mongodb.core.MongoTemplate mongo) throws Exception {
        if (internalKey.length() < 32) throw new IllegalStateException("INTERNAL_API_KEY must be at least 32 characters");
        PublicKey key = JwtKeys.publicKey(publicKey);
        CorsConfiguration cors = new CorsConfiguration();
        // The service's own address is always allowed, so its pages can post to it from behind a proxy or a tunnel.
        List<String> allowed = new java.util.ArrayList<>(origins);
        try {
            java.net.URI self = java.net.URI.create(publicUrl);
            if (self.getScheme() != null && self.getAuthority() != null) allowed.add(self.getScheme() + "://" + self.getAuthority());
        } catch (IllegalArgumentException e) {
            // A badly typed public address is reported where it is used. CORS keeps the listed origins.
        }
        cors.setAllowedOriginPatterns(allowed);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Confirm-Token"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        http.csrf(c -> c.disable())
            .cors(c -> c.configurationSource(source))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/console", "/console/", "/console/*").permitAll()
                .requestMatchers(HttpMethod.GET, "/email-assets/*").permitAll()
                .requestMatchers("/health", "/error", "/api/v1/auth/register", "/api/v1/auth/login", "/api/v1/auth/activate", "/api/v1/auth/activation/resend", "/api/v1/auth/login/prompt", "/api/v1/auth/refresh", "/api/v1/auth/logout", "/api/v1/auth/password/forgot", "/api/v1/auth/password/reset").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/open").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/kyc-files/**").permitAll()
                .requestMatchers("/api/v1/auth/social/**", "/api/v1/auth/passkey/**", "/api/v1/places/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**").permitAll()
                .requestMatchers("/internal/**").hasRole("INTERNAL")
                .requestMatchers("/api/v1/admin/kyc/**", "/api/v1/admin/sponsors/**").hasAnyRole("COMPLIANCE", "ADMIN")
                .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                .anyRequest().hasAnyRole("USER", "SPONSOR", "MODERATOR", "COMPLIANCE", "FINANCE", "ADMIN"))
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> res.sendError(401))
                .accessDeniedHandler((req, res, ex) -> res.sendError(403)))
            .addFilterBefore(new AuthFilter(key, internalKey, mongo), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    public static final class AuthFilter extends OncePerRequestFilter {
        private final PublicKey key;
        private final byte[] internalKey;

        private final org.springframework.data.mongodb.core.MongoTemplate mongo;

        public AuthFilter(PublicKey key, String internalKey, org.springframework.data.mongodb.core.MongoTemplate mongo) {
            this.mongo = mongo;
            this.key = key;
            this.internalKey = internalKey.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain next)
                throws ServletException, IOException {
            String given = req.getHeader("X-Internal-Api-Key");
            String header = req.getHeader("Authorization");
            if (req.getRequestURI().startsWith("/internal/")) {
                if (given != null && MessageDigest.isEqual(internalKey, given.getBytes(StandardCharsets.UTF_8))) {
                    set("internal", "INTERNAL");
                }
            } else if (header != null && header.startsWith("Bearer ")) {
                try {
                    Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(header.substring(7)).getPayload();
                    String role = c.get("role", String.class);
                    if (role != null && java.util.List.of("USER", "SPONSOR", "MODERATOR", "COMPLIANCE", "FINANCE", "ADMIN").contains(role)
                            && !com.brightforth.auth.controllers.Revocations.is(mongo, c.get("sid", String.class))) set(c.getSubject(), role);
                } catch (RuntimeException ignored) {
                    SecurityContextHolder.clearContext();
                }
            }
            next.doFilter(req, res);
        }

        private void set(String who, String role) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    who, null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
        }
    }
}
