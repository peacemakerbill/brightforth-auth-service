package com.brightforth.auth.storage;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * Where files are stored, as an administrator set it from the dashboard. One record, with the id "storage".
 * While nothing is saved the .env values apply. Once saved, the dashboard value wins, and "Reset to .env" empties it again.
 */
@Document("storage_settings")
public class StorageSettings {

    public static final String ID = "storage";

    @Id public String id = ID;
    /** Null means the .env values apply. */
    public Saved saved;
    /** Folders files were stored in before an administrator moved them, most recent first. Files are looked up there too. */
    public List<String> previousBases = new ArrayList<>();
    public String updatedBy;
    public Instant updatedAt;

    public StorageSettings() {}

    public static class Saved {
        public String mode;
        public String root;
        public String networkMountPath;
        public String networkDirectory;
        public boolean networkRequireMount = true;

        public Saved() {}
    }
}
