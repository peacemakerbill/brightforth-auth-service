package com.brightforth.auth.utils;

import java.time.LocalDate;

public final class Ages {
    public static final int MINIMUM = 18;

    private Ages() {}

    public static boolean oldEnough(LocalDate born, LocalDate today) {
        return !born.plusYears(MINIMUM).isAfter(today);
    }
}
