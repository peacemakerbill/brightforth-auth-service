package com.brightforth.auth.exceptions;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** The password was right and a second step is needed. The body tells the client which ways are available. */
public class StepRequired extends ResponseStatusException {
    @java.io.Serial
    private static final long serialVersionUID = 1L;
    private final transient Map<String, Object> body;

    public StepRequired(Map<String, Object> body) {
        super(HttpStatus.PRECONDITION_REQUIRED, String.valueOf(body.get("message")));
        this.body = body;
    }

    public Map<String, Object> body() {
        return body;
    }
}
