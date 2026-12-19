package com.brightforth.auth.controllers;

import com.brightforth.auth.services.Places;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Address search for the sign-up and profile forms. It is open to people who are not signed in yet, so each caller is
 * limited to a number of searches a minute.
 */
@RestController
@RequestMapping("/api/v1/places")
public class PlaceSearch {
    private final Places places;

    public PlaceSearch(Places places) {
        this.places = places;
    }

    @GetMapping("/search")
    public Places.Result search(@RequestParam String q,
                                @RequestParam(required = false) String country,
                                @RequestParam(required = false) String session,
                                HttpServletRequest request) {
        limit(request);
        return places.search(q, country, session);
    }

    @GetMapping("/details")
    public Places.Suggestion details(@RequestParam String id,
                                     @RequestParam(required = false) String session,
                                     HttpServletRequest request) {
        limit(request);
        Places.Suggestion found = places.details(id, session);
        if (found == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Place not found");
        return found;
    }

    private void limit(HttpServletRequest request) {
        try {
            places.allow(request.getRemoteAddr());
        } catch (Places.TooMany e) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Searching too fast");
        }
    }
}
