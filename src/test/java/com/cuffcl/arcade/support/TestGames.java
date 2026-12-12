package com.cuffcl.arcade.support;

import com.cuffcl.arcade.arena.ArenaRequirements;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.util.Cuboid;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** A tiny scripted game used to exercise the shared session framework. */
public final class TestGames {

    public static final String ID = "test_game";

    /** Behaviour knobs shared with tests. */
    public static final class Script {
        public long eliminateAtTick = 40;
        public boolean protectRegion;
        public boolean changeBlock;
        public final List<String> calls = new ArrayList<>();
    }

    public static final Script SCRIPT = new Script();

    private TestGames() {
    }

    public static GameDefinition definition() {
        return GameDefinition.builder(ID)
                .name("Test Game")
                .icon(Material.STONE)
                .players(2, 50)
                .overtimeAfter(60)
                .weight(1)
                .arena(ArenaRequirements.builder().build())
                .factory(Game::new)
                .build();
    }

    static final class Game extends ArcadeGame {
        Game(GameContext ctx) {
            super(ctx);
        }

        @Override
        public void prepare() {
            SCRIPT.calls.add("prepare");
            if (SCRIPT.protectRegion) {
                Cuboid floor = new Cuboid((int) ctx.arena().center().x() - 2, (int) ctx.arena().center().y() - 1,
                        (int) ctx.arena().center().z() - 2, (int) ctx.arena().center().x() + 2,
                        (int) ctx.arena().center().y() - 1, (int) ctx.arena().center().z() + 2);
                ctx.blocks().protect(floor);
            }
        }

        @Override
        public void start() {
            SCRIPT.calls.add("start");
            if (SCRIPT.changeBlock) {
                int x = (int) ctx.arena().center().x();
                int y = (int) ctx.arena().center().y() - 1;
                int z = (int) ctx.arena().center().z();
                ctx.blocks().setType(x, y, z, Material.AIR);
            }
        }

        @Override
        public void tick() {
            if (ctx.gameTicks() == SCRIPT.eliminateAtTick) {
                List<Player> alive = ctx.alive();
                if (!alive.isEmpty()) {
                    ctx.eliminate(alive.get(0), "eliminated");
                }
            }
        }

        @Override
        public void onOvertime() {
            SCRIPT.calls.add("overtime");
        }

        @Override
        public void cleanup() {
            SCRIPT.calls.add("cleanup");
        }
    }
}
