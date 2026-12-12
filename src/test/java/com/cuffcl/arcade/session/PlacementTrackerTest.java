package com.cuffcl.arcade.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PlacementTrackerTest {

    private final UUID a = UUID.randomUUID();
    private final UUID b = UUID.randomUUID();
    private final UUID c = UUID.randomUUID();
    private final UUID d = UUID.randomUUID();

    @Test
    void rankingIsSurvivorsThenReverseEliminationOrder() {
        PlacementTracker t = new PlacementTracker();
        t.recordElimination(c);
        t.recordElimination(b);
        assertEquals(List.of(a, b, c), t.ranking(List.of(a)));
        assertEquals(1, PlacementTracker.placementOf(t.ranking(List.of(a)), a));
        assertEquals(3, PlacementTracker.placementOf(t.ranking(List.of(a)), c));
    }

    @Test
    void leaversNeverGetAPlacement() {
        PlacementTracker t = new PlacementTracker();
        t.recordElimination(c);
        t.recordLeave(d);
        t.recordLeave(c);
        List<UUID> ranking = t.ranking(List.of(a, d));
        assertEquals(List.of(a), ranking);
        assertTrue(t.hasLeft(d));
        assertFalse(t.hasLeft(a));
        assertEquals(-1, PlacementTracker.placementOf(ranking, d));
    }

    @Test
    void duplicateEliminationIsIgnored() {
        PlacementTracker t = new PlacementTracker();
        t.recordElimination(b);
        t.recordElimination(b);
        assertEquals(1, t.eliminationOrder().size());
    }
}
