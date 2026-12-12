package com.cuffcl.arcade.session;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Tracks elimination order and builds the final ranking. Players who left the match are kept
 * separately and never receive a placement.
 */
public final class PlacementTracker {

    private final List<UUID> eliminationOrder = new ArrayList<>();
    private final Set<UUID> leavers = new LinkedHashSet<>();

    public void recordElimination(UUID id) {
        if (!eliminationOrder.contains(id) && !leavers.contains(id)) {
            eliminationOrder.add(id);
        }
    }

    public void recordLeave(UUID id) {
        eliminationOrder.remove(id);
        leavers.add(id);
    }

    public boolean hasLeft(UUID id) {
        return leavers.contains(id);
    }

    public List<UUID> eliminationOrder() {
        return Collections.unmodifiableList(eliminationOrder);
    }

    public Set<UUID> leavers() {
        return Collections.unmodifiableSet(leavers);
    }

    /**
     * Final ranking, best first: the supplied surviving players in the given order followed by
     * eliminated players in reverse elimination order.
     */
    public List<UUID> ranking(List<UUID> survivorsBestFirst) {
        List<UUID> ranking = new ArrayList<>(survivorsBestFirst.size() + eliminationOrder.size());
        for (UUID id : survivorsBestFirst) {
            if (!leavers.contains(id) && !ranking.contains(id)) {
                ranking.add(id);
            }
        }
        for (int i = eliminationOrder.size() - 1; i >= 0; i--) {
            UUID id = eliminationOrder.get(i);
            if (!ranking.contains(id)) {
                ranking.add(id);
            }
        }
        return ranking;
    }

    /** 1-based placement of a player in the given ranking, or -1 when unranked. */
    public static int placementOf(List<UUID> ranking, UUID id) {
        int index = ranking.indexOf(id);
        return index < 0 ? -1 : index + 1;
    }
}
