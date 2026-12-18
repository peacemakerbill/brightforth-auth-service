package com.brightforth.auth.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds the "storage" block of application.yml, which the STORAGE_* values in .env fill.
 *
 * LOCAL   writes under storage.root.
 * NETWORK writes under storage.network.mount-path and storage.network.directory, a share that the operating system has
 *         already mounted (SMB, NFS and so on). The service never mounts anything itself.
 *
 * The same .env block works for every Brightforth service: each one adds its own folder name in application.yml.
 */
@ConfigurationProperties(prefix = "storage")
public class StorageProperties {

    /** LOCAL or NETWORK. */
    private String mode = "LOCAL";

    /** The folder in LOCAL mode. */
    private String root = "./data/storage";

    /**
     * The folders an administrator may point storage at from the dashboard, as full paths separated by commas. Anything
     * outside them is refused. Blank means only the folders in these settings themselves.
     */
    private String allowedRoots = "";

    private Network network = new Network();

    public String getMode() { return mode; }
    public void setMode(String mode) { this.mode = mode; }
    public String getRoot() { return root; }
    public void setRoot(String root) { this.root = root; }
    public String getAllowedRoots() { return allowedRoots; }
    public void setAllowedRoots(String allowedRoots) { this.allowedRoots = allowedRoots; }
    public Network getNetwork() { return network; }
    public void setNetwork(Network network) { this.network = network; }

    public static class Network {
        /** What the share is, for the message shown when it is not mounted: SMB, NFS and so on. */
        private String protocol = "SMB";
        /** Where the share is mounted on this server, as a full path. */
        private String mountPath;
        /** The folder inside the share. */
        private String directory = "BrightForth";
        /** Refuse to write unless the mount path really is a network share. */
        private boolean requireMount = true;

        public String getProtocol() { return protocol; }
        public void setProtocol(String protocol) { this.protocol = protocol; }
        public String getMountPath() { return mountPath; }
        public void setMountPath(String mountPath) { this.mountPath = mountPath; }
        public String getDirectory() { return directory; }
        public void setDirectory(String directory) { this.directory = directory; }
        public boolean isRequireMount() { return requireMount; }
        public void setRequireMount(boolean requireMount) { this.requireMount = requireMount; }
    }
}
