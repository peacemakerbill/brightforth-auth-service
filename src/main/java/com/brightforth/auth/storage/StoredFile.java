package com.brightforth.auth.storage;

/** Result of a successful write: where it landed (relative to the storage folder) and what was written. */
public record StoredFile(String relativePath, long size, String sha256, byte[] head) {
}
