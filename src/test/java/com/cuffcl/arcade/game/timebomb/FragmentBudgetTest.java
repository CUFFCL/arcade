package com.cuffcl.arcade.game.timebomb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.timebomb.FragmentBudget;
import org.junit.jupiter.api.Test;

/** Time Bomb fragments scale with the match: lobby size, clocks, phase and spots, always bounded. */
class FragmentBudgetTest {

    private static final int SPOTS = 28;
    private static final int MAX = 16;

    private static int neutral(int alive) {
        return FragmentBudget.desired(alive, 12, false, SPOTS, MAX);
    }

    @Test
    void lobbySizesFromTwoToFifty() {
        assertEquals(3, neutral(2));
        assertEquals(4, neutral(5));
        assertEquals(6, neutral(10));
        assertEquals(8, neutral(20));
        assertEquals(11, neutral(50));
    }

    @Test
    void growthIsMonotonicSubLinearAndBounded() {
        int previous = 0;
        for (int n = 1; n <= 200; n++) {
            int d = neutral(n);
            assertTrue(d >= previous, "never fewer for a bigger lobby (" + n + ")");
            assertTrue(d <= MAX, "bounded");
            previous = d;
        }
        assertTrue(neutral(50) < 50 / 4.0 * 1.0, "far from linear");
        assertTrue(neutral(30) >= 2 * neutral(2), "a 30-player lobby gets significantly more chances");
    }

    @Test
    void deathsReduceTheTargetAutomatically() {
        assertTrue(neutral(10) > neutral(4));
        assertTrue(neutral(4) > neutral(1) || neutral(1) == 2);
    }

    @Test
    void lowClocksGetMoreHelpHighClocksLess() {
        int low = FragmentBudget.desired(20, 4, false, SPOTS, MAX);
        int mid = FragmentBudget.desired(20, 12, false, SPOTS, MAX);
        int high = FragmentBudget.desired(20, 28, false, SPOTS, MAX);
        assertTrue(low > mid && mid > high, low + " / " + mid + " / " + high);
    }

    @Test
    void overtimeIsScarcer() {
        for (int n : new int[] {2, 5, 10, 20, 50}) {
            assertTrue(FragmentBudget.desired(n, 12, true, SPOTS, MAX) < neutral(n) || neutral(n) <= 2);
            assertTrue(FragmentBudget.desired(n, 12, true, SPOTS, MAX) >= 1);
        }
    }

    @Test
    void spotsAndEntityCapsHold() {
        assertEquals(3, FragmentBudget.desired(50, 4, false, 5, MAX), "never more than 60% of the spots");
        assertEquals(4, FragmentBudget.desired(50, 4, false, 100, 4), "never more than the entity cap");
        assertEquals(0, FragmentBudget.desired(0, 12, false, SPOTS, MAX));
        assertEquals(0, FragmentBudget.desired(10, 12, false, 0, MAX));
    }

    @Test
    void refillsFasterWhenFarBelowTarget() {
        assertEquals(40, FragmentBudget.spawnInterval(40, 5, 5));
        assertEquals(40, FragmentBudget.spawnInterval(40, 4, 5));
        assertEquals(20, FragmentBudget.spawnInterval(40, 3, 5));
        assertEquals(10, FragmentBudget.spawnInterval(40, 0, 11));
        assertEquals(5, FragmentBudget.spawnInterval(12, 0, 11));
    }
}
