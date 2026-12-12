package com.cuffcl.arcade.game.hexfall;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.hexfall.HexfallTuning;
import com.cuffcl.arcade.game.games.hexfall.TileGrid;
import com.cuffcl.arcade.util.Cuboid;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TileGridTest {

    private final TileGrid grid = new TileGrid(List.of(
            new Cuboid(-5, 50, -5, 5, 50, 5),
            new Cuboid(-5, 60, -5, 5, 60, 5),
            new Cuboid(-5, 70, -5, 5, 70, 5)));

    @Test
    void layersAreOrderedTopToBottom() {
        assertEquals(70, grid.layers().get(0).maxY());
        assertEquals(50, grid.layers().get(2).maxY());
        assertEquals(0, grid.layerOf(70));
        assertEquals(2, grid.layerOf(50));
        assertEquals(-1, grid.layerOf(55));
        assertEquals(50, grid.bottomY());
        assertEquals(121, grid.remaining(0));
    }

    @Test
    void tilesGoSolidCrackedGone() {
        assertEquals(TileGrid.State.SOLID, grid.state(0, 70, 0));
        assertTrue(grid.crack(0, 70, 0, 10));
        assertFalse(grid.crack(0, 70, 0, 11), "cracking twice does nothing");
        assertEquals(TileGrid.State.CRACKED, grid.state(0, 70, 0));
        assertTrue(grid.advance(15, 10).isEmpty(), "not yet");
        List<TileGrid.Pos> gone = grid.advance(20, 10);
        assertEquals(1, gone.size());
        assertEquals(new TileGrid.Pos(0, 70, 0), gone.get(0));
        assertEquals(TileGrid.State.GONE, grid.state(0, 70, 0));
        assertEquals(120, grid.remaining(0));
        assertFalse(grid.isTile(0, 69, 0));
    }

    @Test
    void crackedTilesFallInOrder() {
        grid.crack(1, 70, 1, 0);
        grid.crack(2, 70, 2, 5);
        assertEquals(1, grid.advance(8, 8).size());
        assertEquals(1, grid.advance(13, 8).size());
        assertEquals(0, grid.crackedCount());
    }

    @Test
    void restoreBringsGoneTilesBack() {
        grid.crack(3, 60, 3, 0);
        grid.advance(100, 1);
        assertTrue(grid.restore(3, 60, 3));
        assertEquals(TileGrid.State.SOLID, grid.state(3, 60, 3));
        assertFalse(grid.restore(3, 60, 3));
        assertEquals(121, grid.remaining(1));
    }

    @Test
    void crackDelayShrinksAndMeltdownIsFastest() {
        HexfallTuning t = HexfallTuning.defaults();
        assertEquals(t.crackDelayStartTicks(), TileGrid.crackDelay(0, false, t));
        assertEquals(t.crackDelayMinTicks(), TileGrid.crackDelay(t.crackDelayRampSeconds() * 20L, false, t));
        assertTrue(TileGrid.crackDelay(60 * 20, false, t) < t.crackDelayStartTicks());
        assertEquals(t.meltdownCrackDelayTicks(), TileGrid.crackDelay(0, true, t));
    }

    @Test
    void meltdownPicksOnlySolidTiles() {
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 4; z++) {
                grid.crack(x, 70, z, 0);
            }
        }
        for (TileGrid.Pos p : grid.randomSolid(20, new Random(1))) {
            assertEquals(TileGrid.State.SOLID, grid.state(p.x(), p.y(), p.z()));
        }
    }
}
