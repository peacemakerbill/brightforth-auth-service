package com.brightforth.auth.config;

import com.brightforth.auth.exceptions.StepRequired;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
@RestController
public class WebConfig {

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "UP", "service", "brightforth-auth-service");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> status(ResponseStatusException e) {
        return ResponseEntity.status(e.getStatusCode()).body(Map.of("message", String.valueOf(e.getReason())));
    }

    @ExceptionHandler(com.brightforth.auth.exceptions.ActivationRequired.class)
    public ResponseEntity<Map<String, String>> activation(com.brightforth.auth.exceptions.ActivationRequired e) {
        return ResponseEntity.status(403).body(Map.of("message", String.valueOf(e.getReason()),
                "code", "ACTIVATION_REQUIRED", "email", String.valueOf(e.email())));
    }

    @ExceptionHandler(StepRequired.class)
    public ResponseEntity<Map<String, Object>> step(StepRequired e) {
        return ResponseEntity.status(428).body(e.body());
    }

    @ExceptionHandler(DuplicateKeyException.class)
    public ResponseEntity<Map<String, String>> duplicate(DuplicateKeyException e) {
        return ResponseEntity.status(409).body(Map.of("message", "That already exists"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> invalid(MethodArgumentNotValidException e) {
        var f = e.getBindingResult().getFieldError();
        return ResponseEntity.badRequest().body(Map.of("message",
                f == null ? "Invalid request" : f.getField() + " " + f.getDefaultMessage()));
    }
}
