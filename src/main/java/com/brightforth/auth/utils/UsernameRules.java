package com.brightforth.auth.utils;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** What a username a person picks for themselves may look like. The app checks the same rules, but this is the one that counts. */
public final class UsernameRules {
    public static final int MIN = 3;
    public static final int MAX = 30;

    /** Lowercase letters and digits, with single dots or underscores between them. */
    private static final Pattern SHAPE = Pattern.compile("[a-z0-9]+([._][a-z0-9]+)*");
    private static final Pattern HAS_LETTER = Pattern.compile(".*[a-z].*");
    private static final Set<String> RESERVED = Set.of("admin", "administrator", "moderator", "support", "help",
            "staff", "brightforth", "official", "system", "root", "null", "undefined", "security", "finance",
            "compliance", "wallet", "billing", "team", "info", "contact", "noreply", "service", "services");

    private UsernameRules() {}

    /** The name as it is stored: no spaces at the ends and all lowercase. */
    public static String clean(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    /** Null when the name is allowed, otherwise the sentence to show the person. Expects a name that went through clean. */
    public static String problem(String name) {
        if (name.isEmpty()) return "Type the username you want";
        if (name.length() < MIN || name.length() > MAX) return "Use " + MIN + " to " + MAX + " characters";
        if (!SHAPE.matcher(name).matches()) {
            return "Use letters, numbers, dots and underscores. Start and end with a letter or number and keep dots and underscores apart";
        }
        if (!HAS_LETTER.matcher(name).matches()) return "Include at least one letter";
        if (RESERVED.contains(name)) return "That name is reserved";
        return null;
    }
}
