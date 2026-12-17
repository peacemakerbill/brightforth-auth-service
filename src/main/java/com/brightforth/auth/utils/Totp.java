package com.brightforth.auth.utils;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** RFC 6238 time-based codes: SHA-1, 6 digits, 30 seconds. What Google Authenticator and Authy expect. */
public final class Totp {
    private static final String ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final SecureRandom RANDOM = new SecureRandom();

    private Totp() {}

    public static String newSecret() {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < 32; i++) s.append(ALPHABET.charAt(RANDOM.nextInt(32)));
        return s.toString();
    }

    /** The time step the code is valid for, or -1. Steps at or before lastUsed are refused, so a code works once. */
    public static long match(String secret, String code, long epochSeconds, long lastUsed) {
        if (secret == null || code == null || !code.matches("\\d{6}")) return -1;
        long now = epochSeconds / 30;
        for (long step = now - 1; step <= now + 1; step++) {
            if (step > lastUsed && MessageDigest.isEqual(code(secret, step).getBytes(StandardCharsets.US_ASCII),
                    code.getBytes(StandardCharsets.US_ASCII))) return step;
        }
        return -1;
    }

    public static String code(String secret, long step) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(decode(secret), "HmacSHA1"));
            byte[] h = mac.doFinal(ByteBuffer.allocate(8).putLong(step).array());
            int o = h[h.length - 1] & 15;
            int n = (ByteBuffer.wrap(h, o, 4).getInt() & 0x7fffffff) % 1_000_000;
            return String.format("%06d", n);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static byte[] decode(String s) {
        byte[] out = new byte[s.length() * 5 / 8];
        int buffer = 0, bits = 0, i = 0;
        for (char c : s.toCharArray()) {
            buffer = (buffer << 5) | ALPHABET.indexOf(c);
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                out[i++] = (byte) (buffer >> bits);
            }
        }
        return out;
    }
}
