package com.brightforth.auth.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StoragePathsTest {

    @Test
    void aFolderNameCannotSteerOutOfItsParent() {
        assertEquals("", StoragePaths.folderName("  ", "x"));
        assertEquals("BrightForth/social", StoragePaths.folderName("BrightForth/social/", "x"));
        assertThrows(IllegalArgumentException.class, () -> StoragePaths.folderName("../etc", "x"));
        assertThrows(IllegalArgumentException.class, () -> StoragePaths.folderName("/etc", "x"));
        assertThrows(IllegalArgumentException.class, () -> StoragePaths.folderName("a/./b", "x"));
        assertThrows(IllegalArgumentException.class, () -> StoragePaths.folderName("a;rm", "x"));
    }

    @Test
    void aHomeFolderAndRelativePathsBecomeFullPaths() {
        String home = System.getProperty("user.home");
        assertEquals(Paths.get(home, "files").toString(), StoragePaths.fromEnvironment("~/files"));
        assertTrue(Paths.get(StoragePaths.fromEnvironment("./data")).isAbsolute());
        assertEquals("", StoragePaths.fromEnvironment(""));
    }

    @Test
    void onlyFullPathsAreAccepted() {
        assertThrows(IllegalArgumentException.class, () -> StoragePaths.absolute("relative/path", "The folder"));
        assertThrows(IllegalArgumentException.class, () -> StoragePaths.absolute("", "The folder"));
        assertEquals(Paths.get("/a/b"), StoragePaths.absolute("/a/x/../b", "The folder"));
    }

    @Test
    void insideMeansTheRootOrBelowItAndNotASiblingWithTheSamePrefix() {
        List<Path> roots = List.of(Paths.get("/data/BrightForth"));
        assertTrue(StoragePaths.isInside(Paths.get("/data/BrightForth"), roots));
        assertTrue(StoragePaths.isInside(Paths.get("/data/BrightForth/social"), roots));
        assertFalse(StoragePaths.isInside(Paths.get("/data/BrightForth2"), roots));
        assertFalse(StoragePaths.isInside(Paths.get("/data/BrightForth/../other"), roots));
    }

    @Test
    void rootsFromEnvAreSplitAndBlankEntriesAreSkipped() {
        assertEquals(List.of(Paths.get("/a/b"), Paths.get("/d")), StoragePaths.parseRoots("/a/b, ,/c/../d"));
    }

    @Test
    void aFolderThatDoesNotExistYetIsCheckedThroughItsNearestParent(@TempDir Path dir) throws IOException {
        Path allowed = dir.resolve("allowed");
        Files.createDirectories(allowed);
        assertTrue(StoragePaths.isReallyInside(allowed.resolve("new/deeper"), List.of(allowed)));
        assertFalse(StoragePaths.isReallyInside(dir.resolve("other/new"), List.of(allowed)));
    }
}
