package com.brightforth.auth.controllers;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/** The page people land on from the activation email: confirm, done, or a link that no longer works. */
final class ActivationPage {
    private static final String TEMPLATE = new String(bytes("/activation/page.html"), StandardCharsets.UTF_8);
    private static final String ICON = image("/activation/icon.png");
    private static final String MARK_LIGHT = image("/activation/wordmark-light.png");
    private static final String MARK_DARK = image("/activation/wordmark-dark.png");

    private ActivationPage() {}

    /**
     * @param state   confirm, done or bad
     * @param token   the link's token, empty when there is none
     * @param webUrl  where the web app runs, for people without the app
     * @param message what to tell the person when the state is bad
     */
    static String render(String state, String token, String webUrl, String message) {
        String web = webUrl.replaceAll("/+$", "");
        String boot = "{\"state\":" + json(state) + ",\"token\":" + json(token) + ",\"web\":" + json(web)
                + ",\"message\":" + json(message) + "}";
        return TEMPLATE
                .replace("__ICON__", ICON)
                .replace("__MARK_LIGHT__", MARK_LIGHT)
                .replace("__MARK_DARK__", MARK_DARK)
                .replace("__TOKEN__", html(token))
                .replace("__WEBROOT__", html(web + "/"))
                .replace("__WEB__", html(web + "/?activated=1"))
                .replace("__BOOT__", boot);
    }

    /** A JSON string that is also safe inside a script tag. */
    static String json(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : (s == null ? "" : s).toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '<' -> b.append("\\u003c");
                case '>' -> b.append("\\u003e");
                case '&' -> b.append("\\u0026");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        return b.append('"').toString();
    }

    private static String html(String s) {
        return (s == null ? "" : s).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String image(String path) {
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(bytes(path));
    }

    private static byte[] bytes(String path) {
        try (InputStream in = ActivationPage.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("Missing resource " + path);
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
