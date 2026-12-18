package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class EmailsTest {
    @Test
    void everyEmailRendersCompletely() {
        Emails.Mail[] mails = {
            Emails.activation("https://auth.example.com/activate?token=abc"),
            Emails.code("123456", 10),
            Emails.passwordReset("654321"),
            Emails.invite("111222"),
            Emails.notice("New sign-in to your account", "Your account was just used from a new device.\n\nDevice: Firefox"),
            Emails.message("Hello", "Line one\nLine two"),
        };
        for (Emails.Mail mail : mails) {
            assertFalse(mail.html().contains("{{"), mail.html());
            assertTrue(mail.html().contains("Brightforth"), mail.html());
            assertTrue(mail.html().contains("<h1"), mail.html());
            assertTrue(mail.html().contains("cid:brightforth-logo"), mail.html());
            assertFalse(mail.text().isBlank());
        }
    }

    @Test
    void theLogoPictureIsPackaged() {
        assertTrue(new ClassPathResource("email-assets/brightforth-logo.png").exists());
    }

    @Test
    void theCodeIsInBothVersions() {
        Emails.Mail mail = Emails.code("482913", 10);
        assertTrue(mail.html().contains("482913"));
        assertTrue(mail.text().contains("482913"));
        assertTrue(mail.html().contains("10 minutes"));
    }

    @Test
    void theActivationLinkIsEscapedInHtmlAndPlainInText() {
        Emails.Mail mail = Emails.activation("https://auth.example.com/activate?token=a&b=c");
        assertTrue(mail.html().contains("token=a&amp;b=c"), mail.html());
        assertTrue(mail.text().contains("token=a&b=c"), mail.text());
    }

    @Test
    void messageTextIsEscapedAndKeepsLineBreaks() {
        Emails.Mail mail = Emails.message("Notice", "<b>bold</b>\nsecond line");
        assertFalse(mail.html().contains("<b>bold"), mail.html());
        assertTrue(mail.html().contains("&lt;b&gt;bold&lt;/b&gt;<br>second line"), mail.html());
    }

    @Test
    void missingTextDoesNotFail() {
        assertFalse(Emails.message("Only a title", null).html().contains("{{"));
    }
}
