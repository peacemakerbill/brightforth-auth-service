package com.brightforth.auth.services;

import java.time.Year;
import java.util.HashMap;
import java.util.Map;
import org.springframework.web.util.HtmlUtils;

/** The emails the auth service sends. Each one is an HTML page from templates/email and a plain text twin. */
public final class Emails {
    /** A finished email: the HTML page and the same words as plain text. */
    public record Mail(String html, String text) {
    }

    private static final String PARAGRAPH = "<p style=\"margin:0 0 16px 0;font:15px/1.65 -apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#2A2A33;\">%s</p>\n";

    private Emails() {
    }

    public static Mail activation(String link) {
        Map<String, String> v = base("Account activation", "Confirm your email address", "Activate your Brightforth account. The link works for 24 hours.");
        v.put("link", link);
        return new Mail(EmailTemplates.page("activation.html", v),
                "Welcome to Brightforth.\n\nConfirm that this email address is yours to finish setting up your account:\n\n" + link
                        + "\n\nThe link works for 24 hours. If you did not create a Brightforth account, you can ignore this email.\n");
    }

    public static Mail code(String code, int minutes) {
        Map<String, String> v = base("Verification code", "Your one-time code", "Use this code to continue. It works for " + minutes + " minutes.");
        v.put("code", code);
        v.put("minutes", String.valueOf(minutes));
        return new Mail(EmailTemplates.page("code.html", v),
                "Your Brightforth code is " + code + ".\n\nIt works for " + minutes + " minutes. Brightforth staff never ask for it, so do not share it with anyone."
                        + " If you did not ask for a code, you can ignore this email.\n");
    }

    public static Mail passwordReset(String code) {
        Map<String, String> v = base("Password reset", "Reset your password", "Use this code to choose a new password. It works for 15 minutes.");
        v.put("code", code);
        return new Mail(EmailTemplates.page("password-reset.html", v),
                "Your Brightforth password reset code is " + code + ".\n\nIt works for 15 minutes. If you did not ask for it, you can ignore this email"
                        + " and your password stays as it is.\n");
    }

    public static Mail invite(String code) {
        Map<String, String> v = base("Account created", "Set your password", "An administrator created your Brightforth account.");
        v.put("code", code);
        return new Mail(EmailTemplates.page("invite.html", v),
                "An administrator created a Brightforth account for this email address.\n\nUse this code on the reset password screen to choose your own password: "
                        + code + "\n\nThe code works for 15 minutes. If you were not expecting this, you can ignore this email.\n");
    }

    /** A security notice about the account, such as a new sign-in or a changed password. */
    public static Mail notice(String title, String text) {
        return paragraphs("notice.html", "Security notice", title, text);
    }

    /** A message written by staff or another service. */
    public static Mail message(String title, String text) {
        return paragraphs("message.html", "Message", title, text);
    }

    private static Mail paragraphs(String template, String eyebrow, String title, String text) {
        String body = text == null ? "" : text.strip();
        StringBuilder html = new StringBuilder();
        for (String paragraph : body.split("\\n\\s*\\n")) {
            if (!paragraph.isBlank()) {
                html.append(PARAGRAPH.formatted(HtmlUtils.htmlEscape(paragraph.strip()).replace("\n", "<br>")));
            }
        }
        String first = body.isEmpty() ? title : body.split("\\n")[0];
        Map<String, String> v = base(eyebrow, title, first.length() > 140 ? first.substring(0, 140) : first);
        v.put("paragraphsHtml", html.toString());
        return new Mail(EmailTemplates.page(template, v), title + "\n\n" + body + "\n");
    }

    private static Map<String, String> base(String eyebrow, String title, String preheader) {
        Map<String, String> v = new HashMap<>();
        v.put("eyebrow", eyebrow);
        v.put("title", title);
        v.put("preheader", preheader);
        v.put("supportEmail", support());
        v.put("year", String.valueOf(Year.now().getValue()));
        return v;
    }

    private static String support() {
        String configured = System.getenv("SUPPORT_EMAIL");
        return configured == null || configured.isBlank() ? "support@brightforth.com" : configured.strip();
    }
}
