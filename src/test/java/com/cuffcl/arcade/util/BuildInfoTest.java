package com.cuffcl.arcade.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/** /minigame version: which build a server runs, so testing an old jar is noticed at once. */
class BuildInfoTest {

    @Test
    void theBuildWritesItsCommitTimeAndPackIntoTheJar() {
        BuildInfo info = BuildInfo.load(BuildInfoTest.class.getClassLoader());
        assertNotEquals("unknown", info.version());
        assertTrue(info.commit().matches("[0-9a-f]{7}") || info.commit().equals("unknown"), info.commit());
        assertNotEquals("unknown", info.built());
        assertTrue(info.packZipSha1().matches("[0-9a-f]{40}"), "pack id bundled: " + info.packZipSha1());
    }

    @Test
    void thePackCheckSaysWhetherTheServerSendsThisBuildsPack() {
        Properties p = new Properties();
        p.setProperty("pack.zip.sha1", "8b7de1d42d378c8c1f4cb8863f30a8f74b5c32da");
        BuildInfo info = BuildInfo.of(p);
        assertEquals("yes", info.packMatch("8B7DE1D42D378C8C1F4CB8863F30A8F74B5C32DA"));
        assertEquals("NO", info.packMatch("0000000000000000000000000000000000000000"));
        assertTrue(info.packMatch("").startsWith("unknown"));
    }

    @Test
    void theJarHashIsTheSha256OfTheFile() throws Exception {
        Path f = Files.createTempFile("buildinfo", ".jar");
        Files.writeString(f, "abc");
        BuildInfo info = BuildInfo.of(new Properties());
        info.hashJar(f);
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", info.jarSha256());
        List<String> lines = info.lines("Paper test", "", "");
        assertTrue(lines.stream().anyMatch(l -> l.startsWith("Commit: ")));
        assertTrue(lines.stream().anyMatch(l -> l.contains("ba7816bf")));
        Files.delete(f);
    }
}
