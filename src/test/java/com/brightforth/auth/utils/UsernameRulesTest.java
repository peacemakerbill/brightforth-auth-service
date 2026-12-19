package com.brightforth.auth.utils;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class UsernameRulesTest {
    private static String problem(String raw) {
        return UsernameRules.problem(UsernameRules.clean(raw));
    }

    @Test void plainNameIsFine() { assertNull(problem("bill_graham")); }
    @Test void capitalsAndSpacesAtTheEndsAreCleaned() { assertNull(problem("  Bill.G  ")); }
    @Test void tooShort() { assertNotNull(problem("ab")); }
    @Test void longestIsThirty() {
        assertNull(problem("a".repeat(30)));
        assertNotNull(problem("a".repeat(31)));
    }
    @Test void spacesInsideAreRefused() { assertNotNull(problem("bill graham")); }
    @Test void separatorsMustSitBetweenLettersOrNumbers() {
        assertNotNull(problem("_bill"));
        assertNotNull(problem("bill_"));
        assertNotNull(problem("bill__g"));
        assertNotNull(problem("bill._g"));
    }
    @Test void numbersAloneAreRefused() { assertNotNull(problem("12345")); }
    @Test void numbersWithALetterAreFine() { assertNull(problem("1a2")); }
    @Test void reservedNamesAreRefused() { assertEquals("That name is reserved", problem("Admin")); }
    @Test void anAtSignIsRefused() { assertNotNull(problem("bill@x")); }
    @Test void emptyAndMissing() {
        assertNotNull(problem(""));
        assertNotNull(problem(null));
    }
}
