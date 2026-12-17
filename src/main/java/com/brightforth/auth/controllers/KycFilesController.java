package com.brightforth.auth.controllers;

import com.brightforth.auth.models.User;
import com.brightforth.auth.services.Audit;
import com.brightforth.auth.services.KycFiles;
import jakarta.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.util.Map;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class KycFilesController {
    private final KycFiles files;
    private final MongoTemplate mongo;
    private final Audit audit;

    public KycFilesController(KycFiles files, MongoTemplate mongo) {
        this.files = files; this.mongo = mongo; this.audit = new Audit(mongo);
    }

    @PostMapping("/api/v1/kyc/documents")
    public Map<String, String> upload(Principal me, @RequestBody byte[] data) {
        return Map.of("ref", files.save(me.getName(), data));
    }

    @GetMapping("/api/v1/admin/kyc/{userId}/files/{kind}")
    public Map<String, String> link(Principal me, @PathVariable String userId, @PathVariable String kind, HttpServletRequest http) {
        User u = mongo.findById(userId, User.class);
        String ref = u == null ? null : "selfie".equals(kind) ? u.selfieUrl : u.documentUrl;
        if (ref == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Nothing was submitted");
        audit.record(me.getName(), "kyc.view:" + ("selfie".equals(kind) ? "selfie" : "document"), userId, http.getRemoteAddr());
        // Submissions from before private storage are plain web links.
        return Map.of("url", ref.startsWith("file:") ? files.link(ref.substring(5)) : ref);
    }

    @GetMapping("/api/v1/kyc-files/{id}")
    public ResponseEntity<byte[]> open(@PathVariable String id, @RequestParam long exp, @RequestParam String sig) {
        if (!files.valid(id, exp, sig)) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This link has expired");
        KycFiles.Stored f = files.read(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(f.contentType()))
                .header("Cache-Control", "no-store").header("X-Content-Type-Options", "nosniff").body(f.data());
    }
}
