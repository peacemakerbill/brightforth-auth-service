package com.brightforth.auth.utils;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class KycHasherTest {
    private static final String A = "a".repeat(40), B = "b".repeat(40), C = "c".repeat(40);
    private static final String ID = "KE:NATIONAL_ID:12345678";
    @TempDir Path dir;

    private KycHasher with(String current, String previous) {
        return new KycHasher(current, previous, dir.resolve("keyring"));
    }

    @Test void survivesAChangeOfPepper() {
        String stored = with(A, "").hashes(ID).get(0);
        assertTrue(with(B, "").hashes(ID).contains(stored));
    }

    @Test void survivesSeveralChanges() {
        String stored = with(A, "").hashes(ID).get(0);
        with(B, "");
        assertTrue(with(C, "").hashes(ID).contains(stored));
    }

    @Test void newHashesUseTheNewPepper() {
        String old = with(A, "").hashes(ID).get(0);
        assertNotEquals(old, with(B, "").hashes(ID).get(0));
    }

    @Test void previousCanComeFromTheEnvironment() {
        String stored = new KycHasher(A, "", dir.resolve("one")).hashes(ID).get(0);
        assertTrue(new KycHasher(B, A, dir.resolve("two")).hashes(ID).contains(stored));
    }

    @Test void aLostPepperIsDetectable() {
        String known = new KycHasher(A, "", dir.resolve("one")).fingerprints().get(0);
        assertFalse(new KycHasher(B, "", dir.resolve("two")).fingerprints().contains(known));
    }
}
