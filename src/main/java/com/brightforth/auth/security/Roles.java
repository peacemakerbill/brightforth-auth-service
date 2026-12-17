package com.brightforth.auth.security;

import java.util.List;

public final class Roles {
    public static final List<String> ALL = List.of("USER", "SPONSOR", "MODERATOR", "COMPLIANCE", "FINANCE", "ADMIN");
    public static final List<String> STATUSES = List.of("ACTIVE", "DEACTIVATED", "SUSPENDED", "BANNED", "ARCHIVED");

    private Roles() {}
}
