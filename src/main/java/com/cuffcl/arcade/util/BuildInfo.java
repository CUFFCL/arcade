package com.cuffcl.arcade.util;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Properties;

/**
 * Which build this is: version, git commit and its time, and the bundled resource pack id, read from the
 * {@code build-info.properties} the build writes into the jar. Shown by {@code /minigame version} and on
 * startup so a tester can prove which jar a server runs.
 */
public final class BuildInfo {

    private final Properties props;
    private volatile String jarSha256 = "computing";

    private BuildInfo(Properties props) {
        this.props = props;
    }

    public static BuildInfo load(ClassLoader loader) {
        Properties props = new Properties();
        try (InputStream in = loader.getResourceAsStream("build-info.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException ignored) {
            // shown as unknown
        }
        return new BuildInfo(props);
    }

    public static BuildInfo of(Properties props) {
        return new BuildInfo(props);
    }

    private String get(String key) {
        return props.getProperty(key, "unknown");
    }

    public String version() {
        return get("version");
    }

    public String commit() {
        return get("commit");
    }

    public String fullCommit() {
        return get("commit.full");
    }

    /** True when the jar was built from a working tree with uncommitted changes to tracked files. */
    public boolean dirty() {
        return Boolean.parseBoolean(get("dirty"));
    }

    public String built() {
        return get("built");
    }

    /** Short content id of the bundled resource pack (also in the pack's description). */
    public String packContent() {
        return get("pack.content");
    }

    /** SHA-1 of the resource pack zip built together with this jar. */
    public String packZipSha1() {
        return get("pack.zip.sha1");
    }

    public String jarSha256() {
        return jarSha256;
    }

    /** Hashes the plugin jar on disk (call off the main thread). */
    public void hashJar(Path jar) {
        try (InputStream in = Files.newInputStream(jar)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                digest.update(buffer, 0, read);
            }
            jarSha256 = HexFormat.of().formatHex(digest.digest());
        } catch (IOException | NoSuchAlgorithmException | RuntimeException ex) {
            jarSha256 = "unavailable (" + ex.getClass().getSimpleName() + ")";
        }
    }

    /**
     * Whether the pack the server sends (server.properties resource-pack-sha1) is the pack built with this
     * jar: "yes", "NO", or a reason when it cannot be told.
     */
    public String packMatch(String serverSha1) {
        if (serverSha1 == null || serverSha1.isBlank()) {
            return "unknown (no resource-pack-sha1 configured)";
        }
        if ("unknown".equals(packZipSha1())) {
            return "unknown (jar has no pack id)";
        }
        return serverSha1.trim().equalsIgnoreCase(packZipSha1()) ? "yes" : "NO";
    }

    /** Plain lines for the console and chat. */
    public List<String> lines(String serverVersion, String packUrl, String packSha1) {
        List<String> lines = new ArrayList<>();
        lines.add("Arcade " + version());
        lines.add("Commit: " + commit() + (dirty() ? " (+ uncommitted changes)" : ""));
        lines.add("Built: " + built());
        lines.add("Jar SHA-256: " + jarSha256());
        lines.add("Resource pack: content " + packContent() + ", zip sha1 " + packZipSha1());
        lines.add("Server pack: " + (packUrl == null || packUrl.isBlank() ? "none" : packUrl)
                + (packSha1 == null || packSha1.isBlank() ? "" : " sha1 " + packSha1)
                + " (matches this build: " + packMatch(packSha1) + ")");
        lines.add("Paper: " + serverVersion);
        return lines;
    }
}
