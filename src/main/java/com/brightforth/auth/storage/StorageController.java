package com.brightforth.auth.storage;

import java.security.Principal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Where this service keeps its files, for administrators only (the security rules send /api/v1/admin to ADMIN). The .env
 * values apply until an administrator saves a setting here, and from then on the saved value wins. DELETE puts the setting
 * back to the .env value. Every change is tried before it is saved, and files saved earlier stay readable.
 */
@RestController
@RequestMapping("/api/v1/admin/storage-settings")
public class StorageController {

    private final Storage storage;

    public StorageController(Storage storage) {
        this.storage = storage;
    }

    @GetMapping
    public StorageView.View view() {
        return storage.view();
    }

    /** The folders inside {@code path}. Without a path, the folders an administrator may choose from. */
    @GetMapping("/browse")
    public FolderBrowser.Listing browse(@RequestParam(required = false) String path) {
        return storage.browse(path);
    }

    /** Makes a folder from the picker and returns it, ready to open. */
    @PostMapping("/folders")
    public FolderBrowser.Listing createFolder(@RequestBody StorageView.NewFolder request) {
        return storage.createFolder(request == null ? null : request.parent(), request == null ? null : request.name());
    }

    /** Tries the settings without saving them. The folder is created and written to. */
    @PostMapping("/attachments/check")
    public StorageView.Check check(@RequestBody StorageView.Request request) {
        return storage.check(request);
    }

    @PutMapping("/attachments")
    public StorageView.View save(Principal me, @RequestBody StorageView.Request request) {
        return storage.save(request, me.getName());
    }

    @DeleteMapping("/attachments")
    public StorageView.View reset(Principal me) {
        return storage.reset(me.getName());
    }
}
