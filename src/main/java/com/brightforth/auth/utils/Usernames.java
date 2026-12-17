package com.brightforth.auth.utils;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Builds usernames such as bill_g_peacemaker_kx482: the names, two random letters, three random digits. */
public final class Usernames {
    private static final SecureRandom RANDOM = new SecureRandom();

    private Usernames() {}

    public static String generate(String first, String middle, String last) {
        List<String> parts = new ArrayList<>();
        add(parts, clean(first, 12));
        String m = clean(middle, 1);
        add(parts, m);
        add(parts, clean(last, 14));
        if (parts.isEmpty()) parts.add("user");
        StringBuilder out = new StringBuilder(String.join("_", parts)).append('_');
        for (int i = 0; i < 2; i++) out.append((char) ('a' + RANDOM.nextInt(26)));
        for (int i = 0; i < 3; i++) out.append((char) ('0' + RANDOM.nextInt(10)));
        return out.toString();
    }

    private static void add(List<String> parts, String value) {
        if (!value.isEmpty()) parts.add(value);
    }

    private static String clean(String value, int max) {
        if (value == null) return "";
        String s = Normalizer.normalize(value, Normalizer.Form.NFKD)
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return s.length() > max ? s.substring(0, max) : s;
    }
}
