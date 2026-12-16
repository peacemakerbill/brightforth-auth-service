package com.brightforth.auth.user;

import java.time.LocalDate;

final class Ages {
    static final int MINIMUM = 18;

    private Ages() {}

    static boolean oldEnough(LocalDate born, LocalDate today) {
        return !born.plusYears(MINIMUM).isAfter(today);
    }
}
