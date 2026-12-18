package com.brightforth.auth.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MountCheckTest {

    @Test
    void mountTableEscapesAreDecoded() {
        assertEquals("/mnt/my nas", MountCheck.unescape("/mnt/my\\040nas"));
        assertEquals("/plain", MountCheck.unescape("/plain"));
    }

    @Test
    void theMostSpecificMountDecidesWhetherAFolderIsOnAShare(@TempDir Path dir) throws IOException {
        Path share = dir.resolve("nas");
        Path local = dir.resolve("nas/localdisk");
        Files.createDirectories(local);
        Path table = dir.resolve("mountinfo");
        Files.writeString(table, "1 0 8:1 / / rw - ext4 /dev/sda1 rw\n"
                + "2 1 0:40 / " + share + " rw - cifs //nas/files rw\n"
                + "3 2 8:2 / " + local + " rw - ext4 /dev/sdb1 rw\n");
        assertTrue(MountCheck.isOnNetworkShare(share, table));
        assertFalse(MountCheck.isOnNetworkShare(local, table));
        assertFalse(MountCheck.isOnNetworkShare(dir.resolve("missing"), table));
    }
}
