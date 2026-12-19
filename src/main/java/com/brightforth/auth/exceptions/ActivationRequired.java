package com.brightforth.auth.exceptions;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** The password was right but the person has not opened their activation link yet, so they cannot sign in. */
public class ActivationRequired extends ResponseStatusException {
    @java.io.Serial
    private static final long serialVersionUID = 1L;
    private final String email;

    public ActivationRequired(String email) {
        super(HttpStatus.FORBIDDEN, "Activate your account first. We sent a new link to " + email
                + ". Open it, then sign in.");
        this.email = email;
    }

    public String email() {
        return email;
    }
}
