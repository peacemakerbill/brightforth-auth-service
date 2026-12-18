package com.brightforth.auth.storage;

import java.util.List;

/** The shapes the storage screen of the administrators' console sends and receives. */
public final class StorageView {

    private StorageView() { }

    /** Where files are kept, as an administrator sends it. LOCAL uses {@code root}. NETWORK uses the mount path and directory. */
    public record Request(String mode, String root, String networkMountPath, String networkDirectory, Boolean networkRequireMount) { }

    /** The result of trying a setting without saving it. {@code problem} says what to fix, and is null when it is fine. */
    public record Check(boolean ok, String problem, String location, Long freeMb) { }

    /** A folder the picker may create inside another. */
    public record NewFolder(String parent, String name) { }

    /** The values in .env, which "Reset to .env" goes back to. */
    public record Env(String mode, String root, String networkMountPath, String networkDirectory, boolean networkRequireMount) { }

    /**
     * @param source   "DASHBOARD" when an administrator saved the values, "ENV" while the .env values apply
     * @param location the folder files are stored in right now, as the service sees it
     */
    public record Attachments(String source, String mode, String root, String networkMountPath, String networkDirectory,
                              boolean networkRequireMount, String location, boolean ready, String problem, Long freeMb, Env env) { }

    public record View(List<String> allowedRoots, Attachments attachments) { }
}
