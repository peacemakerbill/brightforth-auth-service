package com.brightforth.auth.storage;

import java.nio.file.Path;

/**
 * Where files are stored right now, worked out from the .env values or from what an administrator saved.
 *
 * @param mode          LOCAL or NETWORK
 * @param base          the folder every stored file lives under, as this service sees it
 * @param mountPath     NETWORK only: where the share is mounted. Null in LOCAL mode
 * @param requireMount  NETWORK only: refuse to use the folder unless the mount path really is a network share
 * @param fromDashboard true when an administrator saved these values, false when they come from .env
 */
public record StorageLocation(Mode mode, Path base, Path mountPath, boolean requireMount, boolean fromDashboard) {

    /** Where files are kept: a folder on this server, or a network share that the operating system has already mounted. */
    public enum Mode {
        LOCAL, NETWORK;

        /** Reads "LOCAL" or "NETWORK" in any case. Throws a plain message for anything else. */
        public static Mode parse(String value) {
            if (value == null || value.isBlank()) throw new IllegalArgumentException("Choose LOCAL or NETWORK");
            try {
                return valueOf(value.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("The storage mode must be LOCAL or NETWORK");
            }
        }
    }

    public boolean mustBeMounted() {
        return mode == Mode.NETWORK && requireMount && mountPath != null;
    }
}
