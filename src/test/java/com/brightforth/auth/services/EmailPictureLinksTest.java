package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class EmailPictureLinksTest {

    @Test
    void aPublicAddressIsUsedWithoutItsTrailingSlash() {
        assertEquals("https://auth.example.com", EmailPictureLinks.base("https://auth.example.com/"));
        assertEquals("https://auth.example.com/api", EmailPictureLinks.base("  https://auth.example.com/api// "));
        assertEquals("https://abc-123.ngrok-free.app", EmailPictureLinks.base("https://abc-123.ngrok-free.app"));
        assertEquals("http://203.0.113.7:9101", EmailPictureLinks.base("http://203.0.113.7:9101"));
    }

    @Test
    void anythingAMailReaderCannotReachIsNotLinked() {
        assertNull(EmailPictureLinks.base(null));
        assertNull(EmailPictureLinks.base(""));
        assertNull(EmailPictureLinks.base("   "));
        assertNull(EmailPictureLinks.base("embed"));
        assertNull(EmailPictureLinks.base("EMBED"));
        assertNull(EmailPictureLinks.base("http://localhost:9101"));
        assertNull(EmailPictureLinks.base("http://127.0.0.1:9101"));
        assertNull(EmailPictureLinks.base("https://[::1]:9101"));
        assertNull(EmailPictureLinks.base("http://10.1.2.3"));
        assertNull(EmailPictureLinks.base("http://192.168.0.20:9101"));
        assertNull(EmailPictureLinks.base("http://172.16.0.1"));
        assertNull(EmailPictureLinks.base("http://172.31.255.255"));
        assertNull(EmailPictureLinks.base("http://169.254.1.1"));
        assertNull(EmailPictureLinks.base("http://auth:9101"));
        assertNull(EmailPictureLinks.base("http://auth.local"));
        assertNull(EmailPictureLinks.base("http://box.localhost"));
        assertNull(EmailPictureLinks.base("ftp://files.example.com"));
        assertNull(EmailPictureLinks.base("auth.example.com"));
        assertNull(EmailPictureLinks.base("https://auth.example.com/?x=1"));
        assertNull(EmailPictureLinks.base("not an address"));
    }

    @Test
    void theEdgesOfThePrivateRanges() {
        assertTrue(EmailPictureLinks.reachable("172.15.0.1"));
        assertTrue(EmailPictureLinks.reachable("172.32.0.1"));
        assertTrue(EmailPictureLinks.reachable("192.169.0.1"));
        assertTrue(EmailPictureLinks.reachable("100.63.0.1"));
        assertFalse(EmailPictureLinks.reachable("100.64.0.1"));
        assertFalse(EmailPictureLinks.reachable("0.0.0.0"));
    }

    @Test
    void theLinkCarriesAFingerprintOfThePicture() {
        byte[] one = "first picture".getBytes(StandardCharsets.UTF_8);
        byte[] two = "second picture".getBytes(StandardCharsets.UTF_8);
        String link = EmailPictureLinks.url("https://auth.example.com", "brightforth-logo.png", one);
        assertTrue(link.startsWith("https://auth.example.com/email-assets/brightforth-logo.png?v="));
        assertEquals(8, link.substring(link.indexOf("?v=") + 3).length());
        assertEquals(link, EmailPictureLinks.url("https://auth.example.com", "brightforth-logo.png", one));
        assertNotEquals(link, EmailPictureLinks.url("https://auth.example.com", "brightforth-logo.png", two));
    }
}
