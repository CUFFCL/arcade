package com.cuffcl.arcade.game.games;

import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.GameRegistry;
import com.cuffcl.arcade.game.games.balley.BalleyGame;
import com.cuffcl.arcade.game.games.beaconblitz.BeaconBlitzGame;
import com.cuffcl.arcade.game.games.corecollapse.CoreCollapseGame;
import com.cuffcl.arcade.game.games.hexfall.HexfallGame;
import com.cuffcl.arcade.game.games.hotpotato.HotPotatoGame;
import com.cuffcl.arcade.game.games.meteorpanic.MeteorPanicGame;
import com.cuffcl.arcade.game.games.pulsetiles.PulseTilesGame;
import com.cuffcl.arcade.game.games.riftrun.RiftRunGame;
import com.cuffcl.arcade.game.games.simonsays.SimonSaysGame;
import com.cuffcl.arcade.game.games.timebomb.TimeBombGame;
import com.cuffcl.arcade.game.games.voidgaze.VoidGazeGame;
import java.util.List;

/** Registers the eleven built-in Arcade games. */
public final class BuiltinGames {

    private BuiltinGames() {
    }

    public static List<GameDefinition> definitions() {
        return List.of(
                HotPotatoGame.definition(),
                BalleyGame.definition(),
                PulseTilesGame.definition(),
                HexfallGame.definition(),
                BeaconBlitzGame.definition(),
                CoreCollapseGame.definition(),
                MeteorPanicGame.definition(),
                SimonSaysGame.definition(),
                VoidGazeGame.definition(),
                RiftRunGame.definition(),
                TimeBombGame.definition());
    }

    public static void registerAll(GameRegistry registry) {
        for (GameDefinition definition : definitions()) {
            registry.register(definition);
        }
    }
}
