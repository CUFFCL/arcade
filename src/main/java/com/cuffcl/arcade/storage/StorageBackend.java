package com.cuffcl.arcade.storage;

import com.cuffcl.arcade.cinematic.CinematicPreference;
import com.cuffcl.arcade.fx.EffectsProfile;
import java.util.List;
import java.util.UUID;

/**
 * Blocking persistence operations. Implementations are only ever called from the single storage
 * thread owned by {@link StorageService}, never from the server thread.
 */
public interface StorageBackend {

    /** Status of an entry in the reward ledger. */
    enum RewardStatus { CLAIMED, DELIVERED, FAILED, WAITING }

    /** A reward whose delivery failed and should be retried. */
    record PendingReward(String sessionId, UUID playerId, String slot, String payload, int attempts) { }

    /** Summary of a finished or cancelled match. */
    record MatchRecord(String sessionId, String gameId, String arenaId, long startedMillis, long endedMillis,
                       int players, UUID winner, long seed, String outcome) { }

    void init() throws StorageException;

    ProfileData loadProfile(UUID id, String name, CinematicPreference defaultCinematics, EffectsProfile defaultEffects)
            throws StorageException;

    void saveProfile(ProfileData data) throws StorageException;

    /**
     * Atomically claims a reward slot. Returns {@code true} only for the first claim of the
     * (session, player, slot) triple, which makes payouts idempotent.
     */
    boolean claimReward(String sessionId, UUID playerId, String slot, String payload) throws StorageException;

    void updateReward(String sessionId, UUID playerId, String slot, RewardStatus status) throws StorageException;

    List<PendingReward> pendingRewards(UUID playerId) throws StorageException;

    void recordMatch(MatchRecord record) throws StorageException;

    String describe();

    void close();
}
