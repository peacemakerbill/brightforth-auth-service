package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PlacesTest {
    private final Places places = new Places("", "https://photon.invalid");

    @Test void anOpenStreetMapStreetBecomesAnAddress() {
        Map<String, Object> feature = Map.of(
                "properties", Map.of("name", "Yaya Centre", "street", "Argwings Kodhek Road", "housenumber", "12",
                        "district", "Kilimani", "city", "Nairobi", "state", "Nairobi County", "country", "Kenya",
                        "countrycode", "KE", "postcode", "00100"),
                "geometry", Map.of("coordinates", List.of(36.79, -1.29)));
        Places.Suggestion s = Places.fromPhoton(feature);
        assertEquals("Yaya Centre", s.title());
        assertEquals("12 Argwings Kodhek Road", s.address1());
        assertEquals("Kilimani", s.address2());
        assertEquals("Nairobi", s.city());
        assertEquals("Nairobi County", s.region());
        assertEquals("00100", s.postalCode());
        assertEquals("KE", s.country());
        assertEquals(-1.29, s.lat());
        assertEquals(36.79, s.lon());
    }

    @Test void aTownOnItsOwnUsesItsNameAsTheCity() {
        Map<String, Object> feature = Map.of("properties",
                Map.of("name", "Nakuru", "osm_key", "place", "countrycode", "ke", "country", "Kenya"));
        Places.Suggestion s = Places.fromPhoton(feature);
        assertEquals("Nakuru", s.city());
        assertEquals("KE", s.country());
    }

    @Test void aResultWithNothingToShowIsSkipped() {
        assertNull(Places.fromPhoton(Map.of("properties", Map.of("country", "Kenya"))));
    }

    @Test void googleAddressPartsAreSortedIntoFields() {
        Map<String, Object> place = Map.of(
                "displayName", Map.of("text", "Yaya Centre"),
                "formattedAddress", "Argwings Kodhek Rd, Nairobi, Kenya",
                "location", Map.of("latitude", -1.29, "longitude", 36.79),
                "addressComponents", List.of(
                        Map.of("longText", "12", "shortText", "12", "types", List.of("street_number")),
                        Map.of("longText", "Argwings Kodhek Road", "shortText", "Argwings Kodhek Rd", "types", List.of("route")),
                        Map.of("longText", "Kilimani", "shortText", "Kilimani", "types", List.of("sublocality_level_1", "sublocality")),
                        Map.of("longText", "Nairobi", "shortText", "Nairobi", "types", List.of("locality")),
                        Map.of("longText", "Nairobi County", "shortText", "Nairobi County", "types", List.of("administrative_area_level_1")),
                        Map.of("longText", "Kenya", "shortText", "KE", "types", List.of("country")),
                        Map.of("longText", "00100", "shortText", "00100", "types", List.of("postal_code"))));
        Places.Suggestion s = Places.fromGoogle("abc123", place);
        assertEquals("google:abc123", s.id());
        assertEquals("12 Argwings Kodhek Road", s.address1());
        assertEquals("Kilimani", s.address2());
        assertEquals("Nairobi", s.city());
        assertEquals("Nairobi County", s.region());
        assertEquals("KE", s.country());
        assertEquals("00100", s.postalCode());
    }

    @Test void veryShortSearchesAreNotSent() {
        assertTrue(places.search("ab", "KE", null).items().isEmpty());
    }

    @Test void aCallerGetsSixtySearchesAMinute() {
        for (int i = 0; i < 60; i++) places.allow("1.2.3.4");
        assertThrows(Places.TooMany.class, () -> places.allow("1.2.3.4"));
        assertDoesNotThrow(() -> places.allow("5.6.7.8"));
    }
}
