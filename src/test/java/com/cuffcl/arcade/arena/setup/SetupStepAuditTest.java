package com.cuffcl.arcade.arena.setup;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.ArenaFeature;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.games.BuiltinGames;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.util.Cuboid;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Every setup step of all 12 games (points, regions, spawns, layers, beacon points, rifts,
 * colour areas, cover areas, numbers): a success line is printed exactly when the step's value
 * was actually recorded, region steps hand out the wand, and nothing is ever confirmed with an
 * empty selection.
 */
class SetupStepAuditTest extends ArcadeTestBase {

    private static final Cuboid BOUNDS = Cuboid.of(-14, 60, -14, 14, 90, 14);

    private List<String> drain(PlayerMock player) {
        List<String> lines = new ArrayList<>();
        Component c;
        while ((c = player.nextComponentMessage()) != null) {
            lines.add(PlainTextComponentSerializer.plainText().serialize(c));
        }
        return lines;
    }

    private static boolean confirmed(List<String> lines) {
        return lines.stream().anyMatch(l -> l.contains("✔"));
    }

    private int wands(PlayerMock player) {
        int n = 0;
        for (int slot = 0; slot < 9; slot++) {
            if (plugin.setup().wand().isWand(player.getInventory().getItem(slot))) {
                n++;
            }
        }
        return n;
    }

    /** Resets the step to empty with no selection, keeping a playable region for tile checks. */
    private void reset(SetupSession s, int index) {
        s.jump(index);
        s.clearStep();
        s.clearSelection();
        if (s.current().base() != SetupStep.Base.BOUNDS) {
            s.draft().bounds(BOUNDS);
        }
    }

    @Test
    void noStepOfAnyGameConfirmsAMissingValue() {
        List<GameDefinition> games = BuiltinGames.definitions();
        assertEquals(11, games.size());
        SetupService setup = plugin.setup();
        PlayerMock admin = server.addPlayer("Auditor");
        admin.setOp(true);
        admin.setGameMode(GameMode.CREATIVE);
        floor(arenaWorld, 0, 63, 0, 14);
        admin.teleport(new Location(arenaWorld, 0.5, 64, 0.5));
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (GameDefinition game : games) {
            admin.performCommand("minigame setup create " + game.id() + " audit_" + game.id().replace("_", ""));
            SetupSession s = setup.session(admin).orElseThrow();
            drain(admin);
            for (int i = 0; i < s.steps().size(); i++) {
                SetupStep step = s.steps().get(i);
                String where = game.id() + " step " + (i + 1) + " " + step.key() + " (" + step.kind() + ")";
                for (String action : List.of("set", "add", "region", "value 999999")) {
                    reset(s, i);
                    drain(admin);
                    int before = s.count(step);
                    admin.performCommand("minigame setup " + action);
                    List<String> lines = drain(admin);
                    boolean recorded = s.count(step) > before;
                    checked++;
                    if (confirmed(lines) != recorded) {
                        problems.add(where + " /" + action + ": confirmed=" + confirmed(lines) + " recorded=" + recorded + " " + lines);
                    }
                    if (lines.stream().anyMatch(l -> l.trim().endsWith("Saved."))) {
                        problems.add(where + " /" + action + ": generic 'Saved.' line " + lines);
                    }
                    if (step.kind() == ArenaFeature.Kind.REGIONS && action.equals("region") && recorded) {
                        problems.add(where + ": empty selection was recorded");
                    }
                }
                if (step.kind() == ArenaFeature.Kind.REGIONS) {
                    reset(s, i);
                    plugin.setup().wand().removeFrom(admin);
                    setup.showStep(admin);
                    if (wands(admin) != 1) {
                        problems.add(where + ": region step did not hand out the wand");
                    }
                    s.pos1(new Location(arenaWorld, -3, 63, -3));
                    s.pos2(new Location(arenaWorld, 3, 65, 3));
                    drain(admin);
                    admin.performCommand("minigame setup region");
                    List<String> lines = drain(admin);
                    checked++;
                    if (s.count(step) != 1 || !confirmed(lines)) {
                        problems.add(where + ": a valid selection was not saved and confirmed " + lines);
                    }
                }
                if (step.kind() == ArenaFeature.Kind.NUMBER) {
                    reset(s, i);
                    drain(admin);
                    admin.performCommand("minigame setup value " + step.min());
                    checked++;
                    if (s.count(step) != 1 || !confirmed(drain(admin))) {
                        problems.add(where + ": a valid value was not saved and confirmed");
                    }
                }
            }
            admin.performCommand("minigame setup cancel");
        }
        assertTrue(problems.isEmpty(), String.join("\n", problems));
        assertTrue(checked > 150, "checked " + checked + " actions");
    }
}
