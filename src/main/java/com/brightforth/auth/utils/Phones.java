package com.brightforth.auth.utils;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;

public final class Phones {
    private static final PhoneNumberUtil UTIL = PhoneNumberUtil.getInstance();

    private Phones() {}

    /** The number in E.164 form, for example +254712345678, or null if it is not a valid number. */
    public static String normalize(String raw, String country) {
        if (raw == null) return null;
        String e164 = parse(raw, country);
        if (e164 == null && !raw.startsWith("+") && !raw.startsWith("0")) e164 = parse("+" + raw, country);
        return e164;
    }

    private static String parse(String raw, String country) {
        try {
            PhoneNumber n = UTIL.parse(raw, country);
            return UTIL.isValidNumber(n) ? UTIL.format(n, PhoneNumberFormat.E164) : null;
        } catch (NumberParseException e) {
            return null;
        }
    }
}
