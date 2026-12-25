package com.brightforth.auth.controllers;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OpenPageTest {
    @Test
    void theAppIsTriedFirstAndTheWebsiteIsTheFallback() {
        String page = OpenPage.render("app", "https://app.example.com/");
        assertTrue(page.contains("brightforth://login"), page);
        assertTrue(page.contains("intent://login#Intent;scheme=brightforth"), page);
        assertTrue(page.contains("\"web\":\"https://app.example.com\""), page);
        assertTrue(page.contains("href=\"https://app.example.com/\""), page);
        assertTrue(page.contains("\"kind\":\"app\""), page);
    }

    @Test
    void everyPlaceholderIsFilled() {
        String page = OpenPage.render("app", "https://app.example.com");
        for (String token : new String[] {"__ICON__", "__MARK_DARK__", "__WEBROOT__", "__BOOT__"}) assertFalse(page.contains(token), token);
    }

    @Test
    void theSecurityVersionSaysWhatToDoOnceTheAppIsOpen() {
        String page = OpenPage.render("secure", "https://app.example.com");
        assertTrue(page.contains("\"kind\":\"secure\""), page);
        assertTrue(page.contains("Secure your account"), page);
        assertTrue(page.contains("Change your password"), page);
    }

    @Test
    void aBadWebAddressCannotBreakOutOfThePage() {
        String page = OpenPage.render("app", "https://x.example/\"></a><script>alert(1)</script>");
        assertFalse(page.contains("<script>alert(1)"), page);
        assertFalse(page.contains("\"></a><script>"), page);
    }
}
