package com.brightforth.auth.controllers;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ActivationPageTest {
    @Test void everyPlaceholderIsFilled() {
        String page = ActivationPage.render("confirm", "abcdefghijklmnopqrstuvwxyz", "http://localhost:2000/", "");
        assertFalse(page.contains("__"));
        assertTrue(page.contains("action=\"activate?token=abcdefghijklmnopqrstuvwxyz\""));
        assertTrue(page.contains("href=\"http://localhost:2000/?activated=1\""));
        assertTrue(page.contains("\"web\":\"http://localhost:2000\""));
    }

    @Test void aMessageCannotBreakOutOfTheScript() {
        String page = ActivationPage.render("bad", "", "http://localhost:2000", "</script><img src=x onerror=alert(1)>");
        assertFalse(page.contains("</script><img"));
        assertTrue(page.contains("\\u003c/script\\u003e"));
    }

    @Test void jsonEscapesQuotesAndBackslashes() {
        assertEquals("\"a\\\"b\\\\c\"", ActivationPage.json("a\"b\\c"));
    }
}
