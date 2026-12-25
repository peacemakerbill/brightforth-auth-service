package com.brightforth.auth.services;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void anUnknownOrMissingRoleIsTreatedAsStaff() {
        assertTrue(SecondStep.staff(null));
        assertTrue(SecondStep.staff("SOMETHING_NEW"));
    }
}
