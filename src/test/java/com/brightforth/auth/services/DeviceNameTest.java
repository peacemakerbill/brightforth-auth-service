package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DeviceNameTest {
    @Test
    void browsersAreNamedWithTheirSystem() {
        assertEquals("Chrome on Linux", DeviceName.of("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"));
        assertEquals("Edge on Windows", DeviceName.of("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0"));
        assertEquals("Firefox on Linux", DeviceName.of("Mozilla/5.0 (X11; Ubuntu; Linux x86_64; rv:133.0) Gecko/20100101 Firefox/133.0"));
        assertEquals("Safari on iOS", DeviceName.of("Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1"));
        assertEquals("Chrome on Android", DeviceName.of("Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"));
    }

    @Test
    void theAppAndUnknownAgentsHaveNames() {
        assertEquals("The Brightforth app", DeviceName.of("Dart/3.5 (dart:io)"));
        assertEquals("An unknown device", DeviceName.of(null));
        assertEquals("An unknown device", DeviceName.of("unknown"));
        assertEquals("An unknown device", DeviceName.of("curl/8.0"));
    }
}
