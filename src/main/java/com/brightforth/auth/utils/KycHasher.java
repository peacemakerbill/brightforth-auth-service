package com.brightforth.auth.utils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Hashes ID numbers with every pepper this service has ever used, so KYC_HASH_PEPPER can be changed.
 * The first pepper is the current one. Older ones come from KYC_HASH_PEPPER_PREVIOUS and the keyring file.
 */
public final class KycHasher {
    private final List<String> peppers;

    public KycHasher(String current, String previous, Path keyring) {
        if (current.length() < 32) throw new IllegalStateException("KYC_HASH_PEPPER must be at least 32 characters");
        Set<String> all = new LinkedHashSet<>();
        all.add(current);
        add(all, List.of(previous.split(",")));
        try {
            if (Files.exists(keyring)) add(all, Files.readAllLines(keyring));
        } catch (IOException e) {
            System.err.println("Could not read the KYC keyring " + keyring.toAbsolutePath() + ": " + e);
        }
        this.peppers = List.copyOf(all);
        save(keyring);
    }

    private static void add(Set<String> to, Collection<String> values) {
        for (String v : values) if (!v.isBlank()) to.add(v.trim());
    }

    private void save(Path keyring) {
        try {
            Path dir = keyring.toAbsolutePath().getParent();
            Path tmp = Files.createTempFile(dir, ".kyc-keyring", ".tmp");
            Files.write(tmp, peppers);
            Files.move(tmp, keyring, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            System.err.println("Could not save the KYC keyring (" + e + "). Keep old peppers in KYC_HASH_PEPPER_PREVIOUS.");
        }
    }

    /** The value hashed with each known pepper, current pepper first. */
    public List<String> hashes(String value) {
        return peppers.stream().map(p -> hmac(p, value.toUpperCase(Locale.ROOT))).toList();
    }

    /** Safe to store: identifies each pepper without revealing it. */
    public List<String> fingerprints() {
        return peppers.stream().map(p -> hmac(p, "brightforth-kyc-pepper-fingerprint")).toList();
    }

    private static String hmac(String key, String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
