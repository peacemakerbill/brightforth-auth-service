package com.brightforth.auth.utils;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PhonesTest {
    @Test void local() { assertEquals("+254712345678", Phones.normalize("0712345678", "KE")); }
    @Test void withoutPlus() { assertEquals("+254712345678", Phones.normalize("254712345678", "KE")); }
    @Test void withPlus() { assertEquals("+254712345678", Phones.normalize("+254712345678", "KE")); }
    @Test void rubbish() { assertNull(Phones.normalize("12345", "KE")); }
}
