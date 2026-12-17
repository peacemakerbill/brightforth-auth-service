package com.brightforth.auth.utils;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class AgesTest {
    private final LocalDate today = LocalDate.of(2026, 12, 16);

    @Test void eighteenTodayIsAllowed() { assertTrue(Ages.oldEnough(LocalDate.of(2008, 12, 16), today)); }
    @Test void eighteenTomorrowIsNot() { assertFalse(Ages.oldEnough(LocalDate.of(2008, 12, 17), today)); }
    @Test void adultIsAllowed() { assertTrue(Ages.oldEnough(LocalDate.of(1998, 7, 24), today)); }
}
