package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class EmailsTest {
    private static final String CHROME = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    @Test
    void everyEmailRendersCompletely() {
        Emails.Mail[] mails = {
            Emails.activation("https://auth.example.com/activate?token=abc"),
            Emails.code("123456", 10),
            Emails.passwordReset("654321"),
            Emails.invite("111222"),
            Emails.notice("Your username was changed", "Your username is now @sam."),
            Emails.alert("Your password was changed", "The password on your account was just changed."),
            Emails.signIn(CHROME, "203.0.113.7", Instant.parse("2026-12-26T00:14:00Z")),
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

    @Test
    void everyEmailExceptActivationEndsInAButtonThatOpensTheApp() {
        Emails.Mail[] mails = {
            Emails.code("123456", 10),
            Emails.passwordReset("654321"),
            Emails.invite("111222"),
            Emails.notice("Your username was changed", "Your username is now @sam."),
            Emails.message("Hello", "Line one"),
        };
        for (Emails.Mail mail : mails) {
            assertTrue(mail.html().contains("/api/v1/auth/open\""), mail.html());
            assertTrue(mail.html().contains(">Open Brightforth</a>"), mail.html());
            assertFalse(mail.html().contains("for=secure"), mail.html());
            assertTrue(mail.text().contains("Open Brightforth: "), mail.text());
        }
    }

    @Test
    void securityAlertsHaveASecureMyAccountButton() {
        Emails.Mail[] mails = {
            Emails.alert("Your password was changed", "The password on your account was just changed."),
            Emails.signIn(CHROME, "203.0.113.7", Instant.parse("2026-12-26T00:14:00Z")),
        };
        for (Emails.Mail mail : mails) {
            assertTrue(mail.html().contains("/api/v1/auth/open?for=secure\""), mail.html());
            assertTrue(mail.html().contains(">Secure my account</a>"), mail.html());
            assertTrue(mail.text().contains("/api/v1/auth/open?for=secure"), mail.text());
        }
    }

    @Test
    void theActivationEmailKeepsItsOwnButtonOnly() {
        Emails.Mail mail = Emails.activation("https://auth.example.com/activate?token=abc");
        assertTrue(mail.html().contains(">Activate account</a>"), mail.html());
        assertFalse(mail.html().contains("/api/v1/auth/open"), mail.html());
    }

    @Test
    void theSignInAlertSaysWhichDeviceFromWhereAndWhen() {
        Emails.Mail mail = Emails.signIn(CHROME, "203.0.113.7", Instant.parse("2026-12-26T00:14:00Z"));
        assertTrue(mail.html().contains("Chrome on Linux"), mail.html());
        assertTrue(mail.html().contains("203.0.113.7"), mail.html());
        assertTrue(mail.html().contains("26 Dec 2026, 00:14 UTC"), mail.html());
        assertTrue(mail.text().contains("Device: Chrome on Linux"), mail.text());
        assertTrue(mail.text().contains("Time: 26 Dec 2026, 00:14 UTC"), mail.text());
    }

    @Test
    void whatTheDeviceSendsCannotInjectMarkup() {
        Emails.Mail mail = Emails.signIn("Mozilla/5.0 (X11; Linux) Firefox/133.0 <script>alert(1)</script>", "<b>1.2.3.4</b>", Instant.parse("2026-12-26T00:14:00Z"));
        assertFalse(mail.html().contains("<script>alert(1)"), mail.html());
        assertFalse(mail.html().contains("<b>1.2.3.4"), mail.html());
        assertTrue(mail.html().contains("&lt;b&gt;1.2.3.4&lt;/b&gt;"), mail.html());
    }
}
