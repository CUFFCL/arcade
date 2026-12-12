package com.cuffcl.arcade.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.cinematic.CinematicPreference;
import com.cuffcl.arcade.fx.EffectsProfile;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SqlStorageBackendTest {

    @TempDir
    Path dir;

    private SqlStorageBackend open() throws StorageException {
        SqlStorageBackend b = new SqlStorageBackend(SqlDialect.SQLITE, "jdbc:sqlite:" + dir.resolve("t.db"),
                new Properties(), "arcade_", Logger.getLogger("test"));
        b.init();
        return b;
    }

    @Test
    void migrationsAreVersionedAndRepeatable() throws Exception {
        SqlStorageBackend b = open();
        assertEquals(3, b.schemaVersion());
        b.close();
        SqlStorageBackend again = open();
        assertEquals(3, again.schemaVersion());
        again.close();
    }

    @Test
    void profilesRoundTrip() throws Exception {
        SqlStorageBackend b = open();
        UUID id = UUID.randomUUID();
        ProfileData p = b.loadProfile(id, "Alex", CinematicPreference.FIRST, EffectsProfile.NORMAL);
        assertEquals(0, p.gamesPlayed);
        p.gamesPlayed = 38;
        p.wins = 7;
        p.top3 = 16;
        p.streak = 3;
        p.tokens = 12;
        p.effects = EffectsProfile.LOW;
        p.cinematics = CinematicPreference.OFF;
        p.sounds = false;
        p.game("hot_potato").wins = 4;
        p.game("hot_potato").bestPlacement = 1;
        p.cinematicsSeen.add("hot_potato");
        b.saveProfile(p);
        p.wins = 8;
        b.saveProfile(p);
        ProfileData loaded = b.loadProfile(id, "Alex", CinematicPreference.FIRST, EffectsProfile.NORMAL);
        assertEquals(38, loaded.gamesPlayed);
        assertEquals(8, loaded.wins);
        assertEquals(12, loaded.tokens);
        assertEquals(EffectsProfile.LOW, loaded.effects);
        assertEquals(CinematicPreference.OFF, loaded.cinematics);
        assertFalse(loaded.sounds);
        assertEquals(4, loaded.game("hot_potato").wins);
        assertTrue(loaded.cinematicsSeen.contains("hot_potato"));
        b.close();
    }

    @Test
    void rewardLedgerIsIdempotentAcrossRestarts() throws Exception {
        SqlStorageBackend b = open();
        UUID id = UUID.randomUUID();
        assertTrue(b.claimReward("s1", id, "placement:1", "c=1500"));
        assertFalse(b.claimReward("s1", id, "placement:1", "c=1500"));
        assertTrue(b.claimReward("s1", id, "participation", "c=100"));
        assertTrue(b.claimReward("s2", id, "placement:1", "c=1500"));
        b.updateReward("s1", id, "participation", StorageBackend.RewardStatus.FAILED);
        List<StorageBackend.PendingReward> pending = b.pendingRewards(id);
        assertEquals(1, pending.size());
        assertEquals("c=100", pending.get(0).payload());
        assertEquals(1, pending.get(0).attempts());
        b.close();
        SqlStorageBackend restarted = open();
        assertFalse(restarted.claimReward("s1", id, "placement:1", "c=1500"), "no double payout after a restart");
        restarted.updateReward("s1", id, "participation", StorageBackend.RewardStatus.DELIVERED);
        assertTrue(restarted.pendingRewards(id).isEmpty());
        restarted.close();
    }

    @Test
    void matchesAreRecordedOnce() throws Exception {
        SqlStorageBackend b = open();
        StorageBackend.MatchRecord r = new StorageBackend.MatchRecord("s9", "hexfall", "hex1", 1, 2, 12,
                UUID.randomUUID(), 42, "COMPLETED");
        b.recordMatch(r);
        b.recordMatch(r);
        b.close();
    }

    @Test
    void memoryBackendHonoursTheSameContract() {
        MemoryStorageBackend m = new MemoryStorageBackend();
        UUID id = UUID.randomUUID();
        assertTrue(m.claimReward("s", id, "x", "p"));
        assertFalse(m.claimReward("s", id, "x", "p"));
        m.updateReward("s", id, "x", StorageBackend.RewardStatus.FAILED);
        assertEquals(1, m.pendingRewards(id).size());
    }
}
