package com.brightforth.auth.controllers;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The page every email button opens. It opens the Brightforth app when there is one on the device, and the website only when there is not. */
@RestController
@RequestMapping("/api/v1/auth")
public class OpenController {
    private final String webUrl;

    public OpenController(@Value("${app.web-url:http://localhost:2000}") String webUrl) {
        this.webUrl = webUrl.replaceAll("/+$", "");
    }

    /** Open. With for=secure the page also says what to do once the app is open. */
    @GetMapping("/open")
    public ResponseEntity<String> open(@RequestParam(name = "for", required = false) String purpose) {
        return ResponseEntity.ok().header("Cache-Control", "no-store").header("Referrer-Policy", "no-referrer")
                .contentType(MediaType.TEXT_HTML).body(OpenPage.render("secure".equals(purpose) ? "secure" : "app", webUrl));
    }
}
