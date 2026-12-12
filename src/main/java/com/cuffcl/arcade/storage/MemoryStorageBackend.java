package com.cuffcl.arcade.storage;

import com.cuffcl.arcade.cinematic.CinematicPreference;
import com.cuffcl.arcade.fx.EffectsProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Non-persistent backend. Used for tests and as a degraded fallback when the configured database
 * cannot be reached, so gameplay and reward idempotency keep working.
 */
public final class MemoryStorageBackend implements StorageBackend {

    private record LedgerKey(String sessionId, UUID playerId, String slot) { }

    private record LedgerValue(String payload, RewardStatus status, int attempts) { }

    private final Map<UUID, ProfileData> profiles = new HashMap<>();
    private final Map<LedgerKey, LedgerValue> ledger = new HashMap<>();
    private final List<MatchRecord> matches = new ArrayList<>();

    @Override
    public synchronized void init() {
    }

    @Override
    public synchronized ProfileData loadProfile(UUID id, String name, CinematicPreference defaultCinematics,
                                                EffectsProfile defaultEffects) {
        ProfileData existing = profiles.get(id);
        if (existing != null) {
            ProfileData copy = existing.copy();
            copy.name = name == null ? copy.name : name;
            return copy;
        }
        return new ProfileData(id, name, defaultCinematics, defaultEffects);
    }

    @Override
    public synchronized void saveProfile(ProfileData data) {
        profiles.put(data.id(), data.copy());
    }

    @Override
    public synchronized boolean claimReward(String sessionId, UUID playerId, String slot, String payload) {
        return ledger.putIfAbsent(new LedgerKey(sessionId, playerId, slot), new LedgerValue(payload, RewardStatus.CLAIMED, 0)) == null;
    }

    @Override
    public synchronized void updateReward(String sessionId, UUID playerId, String slot, RewardStatus status) {
        ledger.computeIfPresent(new LedgerKey(sessionId, playerId, slot),
                (k, v) -> new LedgerValue(v.payload(), status, v.attempts() + (status == RewardStatus.FAILED ? 1 : 0)));
    }

    @Override
    public synchronized List<PendingReward> pendingRewards(UUID playerId) {
        List<PendingReward> out = new ArrayList<>();
        ledger.forEach((k, v) -> {
            if (k.playerId().equals(playerId) && (v.status() == RewardStatus.FAILED || v.status() == RewardStatus.WAITING)) {
                out.add(new PendingReward(k.sessionId(), k.playerId(), k.slot(), v.payload(), v.attempts()));
            }
        });
        return out;
    }

    @Override
    public synchronized void recordMatch(MatchRecord record) {
        matches.add(record);
    }

    public synchronized List<MatchRecord> matches() {
        return List.copyOf(matches);
    }

    @Override
    public String describe() {
        return "memory (not persisted)";
    }

    @Override
    public void close() {
    }
}
