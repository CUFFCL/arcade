package com.cuffcl.arcade.qa;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.game.QaRequest;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.support.GameArenas;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

/**
 * Simon's difficulty is announced, never changes silently, and the QA modes for difficulty 1-4 and
 * the final round run end to end.
 */
class SimonDifficultyQaTest extends ArcadeTestBase {

    private PlayerMock staff(String name) {
        PlayerMock p = server.addPlayer(name);
        p.setOp(true);
        p.teleport(homeSpot(40.5, 70, -12.5));
        p.setGameMode(GameMode.SURVIVAL);
        return p;
    }

    private static String chat(PlayerMock p) {
        StringBuilder out = new StringBuilder();
        Component line;
        while ((line = p.nextComponentMessage()) != null) {
            out.append(PlainTextComponentSerializer.plainText().serialize(line)).append('\n');
        }
        return out.toString();
    }

    private String run(String mode) {
        Arena arena = GameArenas.build("simon_says", arenaWorld, 0, 64, 0);
        core.arenas().put(arena);
        PlayerMock admin = staff("Simon" + mode.replace("-", ""));
        assertTrue(plugin.qa().begin(admin, QaRequest.Kind.SIMON, List.of("simon_says"), mode, null, true), mode);
        StringBuilder all = new StringBuilder();
        waitUntil(() -> core.sessions().sessionOf(admin) != null, 100);
        for (int i = 0; i < 4000 && core.sessions().sessionOf(admin) != null; i++) {
            server.getScheduler().performTicks(1);
            if (i % 20 == 0) {
                all.append(chat(admin));
            }
            try {
                Thread.sleep(1);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        all.append(chat(admin));
        assertTrue(core.sessions().sessionOf(admin) == null, mode + " preview finished");
        return all.toString();
    }

    @ParameterizedTest
    @CsvSource({"difficulty-1, EASY", "difficulty-2, NORMAL", "difficulty-3, HARD", "difficulty-4, NIGHTMARE"})
    void everyDifficultyIsAnnouncedByName(String mode, String name) {
        String said = run(mode);
        assertTrue(said.contains("SIMON DIFFICULTY: " + name), mode + " announces " + name + ": " + said);
    }

    @Test
    void finalRoundIsAnnounced() {
        String said = run("final");
        assertTrue(said.contains("FINAL ROUND"), said);
    }
}
