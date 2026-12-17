package com.brightforth.auth.clients;

import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

/** The follow graph, which lives in the social service. Called with the signed-in person's own token. */
@HttpExchange("/api/v1/follows")
public interface SocialClient {
    @GetExchange("/me/following")
    List<String> following(@RequestHeader("Authorization") String token);

    @GetExchange("/me/followers")
    List<String> followers(@RequestHeader("Authorization") String token);

    @GetExchange("/{id}/status")
    Map<String, Object> status(@PathVariable("id") String id, @RequestHeader("Authorization") String token);
}
