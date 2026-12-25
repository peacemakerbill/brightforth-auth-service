package com.brightforth.auth.controllers;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** The page behind the buttons in emails: it hands the person to the app, or to the website when there is no app. */
final class OpenPage {
    private static final String TEMPLATE = new String(bytes("/open/page.html"), StandardCharsets.UTF_8);
    private static final String ICON = ActivationPage.image("/activation/icon.png");
    private static final String MARK_DARK = ActivationPage.image("/email-assets/brightforth-logo.png");

    private OpenPage() {}

    /**
     * @param kind   app, or secure for the security alert button
     * @param webUrl where the web app runs, for people without the app
     */
    static String render(String kind, String webUrl) {
        String web = webUrl.replaceAll("/+$", "");
        String boot = "{\"kind\":" + ActivationPage.json(kind) + ",\"web\":" + ActivationPage.json(web) + "}";
        return TEMPLATE
                .replace("__ICON__", ICON)
                .replace("__MARK_DARK__", MARK_DARK)
                .replace("__WEBROOT__", ActivationPage.html(web + "/"))
                .replace("__BOOT__", boot);
    }

    private static byte[] bytes(String path) {
        try (InputStream in = OpenPage.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("Missing resource " + path);
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
