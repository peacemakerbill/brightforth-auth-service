package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class SecondStepTest {
    @Test
    void everyRoleWithPowersOverOthersIsStaff() {
        for (String role : new String[] {"ADMIN", "MODERATOR", "COMPLIANCE", "FINANCE"}) assertTrue(SecondStep.staff(role), role);
    }

    @Test
    void plainAccountsAndSponsorsAreNotStaff() {
        assertFalse(SecondStep.staff("USER"));
        assertFalse(SecondStep.staff("SPONSOR"));
    }

    @Test
    void emailedCodeIsUsedOnlyWhenAsked() {
        assertEquals("otp", SecondStep.chosen(Map.of("method", "otp")));
        assertEquals("totp", SecondStep.chosen(Map.of("method", "totp")));
        assertEquals("totp", SecondStep.chosen(Map.of("code", "123456")));
        assertEquals("totp", SecondStep.chosen(null));
    }

    @Test
    void anUnknownOrMissingRoleIsTreatedAsStaff() {
        assertTrue(SecondStep.staff(null));
        assertTrue(SecondStep.staff("SOMETHING_NEW"));
    }
}
