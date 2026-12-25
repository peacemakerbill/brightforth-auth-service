package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EnvFileTest {
    @Test
    void readsPlainQuotedAndExportedValues(@TempDir Path dir) throws Exception {
        Path file = dir.resolve(".env");
        Files.writeString(file, "# a comment\nSUPPORT_EMAIL=help@example.com\nEMAIL_LOGO_URL=\"https://example.com/logo.png\"\n"
                + "export PASSWORD_CHECK_LEAKED=false\nEMPTY=\n\nnot a setting\n");
        Map<String, String> values = EnvFile.parse(file);
        assertEquals("help@example.com", values.get("SUPPORT_EMAIL"));
        assertEquals("https://example.com/logo.png", values.get("EMAIL_LOGO_URL"));
        assertEquals("false", values.get("PASSWORD_CHECK_LEAKED"));
        assertEquals("", values.get("EMPTY"));
        assertFalse(values.containsKey("not a setting"));
    }

    @Test
    void aMissingFileGivesNothing(@TempDir Path dir) {
        assertTrue(EnvFile.parse(dir.resolve(".env")).isEmpty());
    }
}
