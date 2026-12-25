package com.brightforth.auth.services;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Reads a setting from the process environment and, when it is not there, from the .env file in the working folder.
 * The service loads that file for its other settings, so a name set only there has to count here too.
 */
final class EnvFile {
    private static volatile Map<String, String> file;

    private EnvFile() {}

    /** The value, or null when neither the environment nor the .env file has the name. */
    static String get(String name) {
        String value = System.getenv(name);
        if (value != null) return value;
        Map<String, String> values = file;
        if (values == null) {
            values = parse(Path.of(".env"));
            file = values;
        }
        return values.get(name);
    }

    /** Reads NAME=value lines. Blank lines, comments and lines that are not settings are skipped. */
    static Map<String, String> parse(Path path) {
        Map<String, String> out = new HashMap<>();
        if (!Files.isRegularFile(path)) return out;
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String text = line.strip();
                if (text.isEmpty() || text.startsWith("#")) continue;
                if (text.startsWith("export ")) text = text.substring(7).stripLeading();
                int eq = text.indexOf('=');
                if (eq <= 0) continue;
                String key = text.substring(0, eq).strip();
                String value = text.substring(eq + 1).strip();
                boolean quoted = value.length() >= 2
                        && ((value.startsWith("\"") && value.endsWith("\"")) || (value.startsWith("'") && value.endsWith("'")));
                out.put(key, quoted ? value.substring(1, value.length() - 1) : value);
            }
        } catch (IOException e) {
            return new HashMap<>();
        }
        return out;
    }
}
