package com.brightforth.auth.clients;

import java.util.Map;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

/** The profile and cover pictures people have chosen. They live in the social service. The shared service key is added by {@link HttpClients#internal}. */
@HttpExchange("/internal/profiles")
public interface PicturesClient {
    /** Takes {"ids": [...]} and answers one entry per person who has a picture: {"avatarUrl": ..., "coverUrl": ...}. */
    @PostExchange(url = "/pictures", contentType = "application/json")
    Map<String, Map<String, String>> pictures(@RequestBody Map<String, Object> request);
}
