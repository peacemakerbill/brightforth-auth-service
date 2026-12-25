package com.brightforth.auth.services;

/** A short, readable name for a browser or app, taken from its User-Agent text: "Chrome on Linux". */
final class DeviceName {
    private DeviceName() {}

    static String of(String agent) {
        if (agent == null || agent.isBlank()) return "An unknown device";
        String os = system(agent);
        if (agent.startsWith("Dart/")) return os == null ? "The Brightforth app" : "The Brightforth app on " + os;
        String browser = browser(agent);
        if (browser != null && os != null) return browser + " on " + os;
        if (browser != null) return browser;
        if (os != null) return "A device running " + os;
        return "An unknown device";
    }

    private static String browser(String a) {
        if (a.contains("Edg/") || a.contains("EdgA/") || a.contains("EdgiOS/")) return "Edge";
        if (a.contains("OPR/") || a.contains("Opera")) return "Opera";
        if (a.contains("Firefox/") || a.contains("FxiOS/")) return "Firefox";
        if (a.contains("Chrome/") || a.contains("CriOS/")) return "Chrome";
        if (a.contains("Safari/") && a.contains("Version/")) return "Safari";
        return null;
    }

    private static String system(String a) {
        if (a.contains("Windows")) return "Windows";
        if (a.contains("Android")) return "Android";
        if (a.contains("iPhone") || a.contains("iPad") || a.contains("iPod")) return "iOS";
        if (a.contains("Mac OS X") || a.contains("Macintosh")) return "macOS";
        if (a.contains("CrOS")) return "ChromeOS";
        if (a.contains("Linux") || a.contains("X11")) return "Linux";
        return null;
    }
}
