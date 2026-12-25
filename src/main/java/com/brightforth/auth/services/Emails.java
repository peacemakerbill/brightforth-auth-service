package com.brightforth.auth.services;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.Year;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;
import org.springframework.web.util.HtmlUtils;

/**
 * The emails the auth service sends. Each one is an HTML page from templates/email and a plain text twin.
 *
 * Every email ends in a button that takes the person to Brightforth. The button goes to the service's open page, which
 * opens the app when there is one on the device and the website only when there is not. Security alerts carry a
 * "Secure my account" button instead, the same page with advice on what to do once the app is open.
 */
public final class Emails {
    /** A finished email: the HTML page and the same words as plain text. */
    public record Mail(String html, String text) {
    }

    private enum Button { NONE, OPEN, SECURE }

    private static final String PARAGRAPH = "<p style=\"margin:0 0 16px 0;font:15px/1.65 -apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#2A2A33;\">%s</p>\n";
    private static final String ROW = "<tr><td style=\"padding:12px 18px;width:30%%;border-top:1px solid #ECECEF;font:600 12px/1.5 -apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;letter-spacing:.04em;text-transform:uppercase;color:#62626C;\">%s</td>"
            + "<td style=\"padding:12px 18px;border-top:1px solid #ECECEF;font:15px/1.5 -apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#101014;\">%s</td></tr>";
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm 'UTC'").withLocale(Locale.ENGLISH).withZone(ZoneOffset.UTC);

    private Emails() {
    }

    public static Mail activation(String link) {
        Map<String, String> v = base("Account activation", "Confirm your email address", "Activate your Brightforth account. The link works for 24 hours.");
        v.put("link", link);
        return finish("activation.html", v, Button.NONE,
                "Welcome to Brightforth.\n\nConfirm that this email address is yours to finish setting up your account:\n\n" + link
                        + "\n\nThe link works for 24 hours. If you did not create a Brightforth account, you can ignore this email.\n");
    }

    public static Mail code(String code, int minutes) {
        Map<String, String> v = base("Verification code", "Your one-time code", "Use this code to continue. It works for " + minutes + " minutes.");
        v.put("code", code);
        v.put("minutes", String.valueOf(minutes));
        return finish("code.html", v, Button.OPEN,
                "Your Brightforth code is " + code + ".\n\nIt works for " + minutes + " minutes. Brightforth staff never ask for it, so do not share it with anyone."
                        + " If you did not ask for a code, you can ignore this email.\n");
    }

    public static Mail passwordReset(String code) {
        Map<String, String> v = base("Password reset", "Reset your password", "Use this code to choose a new password. It works for 15 minutes.");
        v.put("code", code);
        return finish("password-reset.html", v, Button.OPEN,
                "Your Brightforth password reset code is " + code + ".\n\nIt works for 15 minutes. If you did not ask for it, you can ignore this email"
                        + " and your password stays as it is.\n");
    }

    public static Mail invite(String code) {
        Map<String, String> v = base("Account created", "Set your password", "An administrator created your Brightforth account.");
        v.put("code", code);
        return finish("invite.html", v, Button.OPEN,
                "An administrator created a Brightforth account for this email address.\n\nUse this code on the reset password screen to choose your own password: "
                        + code + "\n\nThe code works for 15 minutes. If you were not expecting this, you can ignore this email.\n");
    }

    /** A notice about the account that needs no action, such as a changed username. */
    public static Mail notice(String title, String text) {
        return paragraphs("notice.html", "Account notice", title, text, Button.OPEN);
    }

    /** A security alert: a sign-in, a changed password or email, a changed second step. It carries a Secure my account button. */
    public static Mail alert(String title, String text) {
        return paragraphs("notice.html", "Security alert", title, text, Button.SECURE);
    }

    /** The alert for a sign-in from a device the account has not been used from before. */
    public static Mail signIn(String agent, String address, Instant at) {
        Map<String, String> v = base("Security alert", "New sign-in to your account", "Your account was just used from " + DeviceName.of(agent) + ".");
        String device = DeviceName.of(agent);
        String where = address == null || address.isBlank() ? "Unknown" : address;
        v.put("rowsHtml", row("Device", device) + row("Address", where) + row("Time", WHEN.format(at)));
        return finish("sign-in.html", v, Button.SECURE,
                "We noticed a sign-in to your Brightforth account from a device we have not seen before.\n\nDevice: " + device
                        + "\nAddress: " + where + "\nTime: " + WHEN.format(at)
                        + "\n\nWas this you? Then there is nothing to do.\n\nIf it was not you, someone else may know your password."
                        + " Secure your account now: change your password and sign out the devices you do not know.\n");
    }

    /** A message written by staff or another service. */
    public static Mail message(String title, String text) {
        return paragraphs("message.html", "Message", title, text, Button.OPEN);
    }

    private static Mail paragraphs(String template, String eyebrow, String title, String text, Button button) {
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
        return finish(template, v, button, title + "\n\n" + body + "\n");
    }

    private static Mail finish(String template, Map<String, String> v, Button button, String text) {
        String link = openLink(button == Button.SECURE);
        if (button != Button.NONE) {
            boolean secure = button == Button.SECURE;
            Map<String, String> action = new HashMap<>();
            action.put("link", link);
            action.put("label", secure ? "Secure my account" : "Open Brightforth");
            action.put("note", secure
                    ? "Opens the Brightforth app, or the website if you do not have the app. If this was you, you can ignore this email."
                    : "Opens the Brightforth app, or the website if you do not have the app.");
            v.put("actionHtml", EmailTemplates.fragment("action.html", action));
            text = text.stripTrailing() + "\n\n" + (secure ? "If this was not you, secure your account: " : "Open Brightforth: ") + link + "\n";
        }
        return new Mail(EmailTemplates.page(template, v), text);
    }

    /** The service's open page. The app opens from it when there is one on the device, and the website when there is not. */
    static String openLink(boolean secure) {
        String base = EnvFile.get("AUTH_PUBLIC_URL");
        base = base == null || base.isBlank() ? "http://localhost:9101" : base.strip().replaceAll("/+$", "");
        return base + "/api/v1/auth/open" + (secure ? "?for=secure" : "");
    }

    private static String row(String label, String value) {
        return ROW.formatted(HtmlUtils.htmlEscape(label), HtmlUtils.htmlEscape(value));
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
        String configured = EnvFile.get("SUPPORT_EMAIL");
        return configured == null || configured.isBlank() ? "support@brightforth.com" : configured.strip();
    }
}
