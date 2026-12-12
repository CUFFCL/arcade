package com.cuffcl.arcade.fx;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import org.mockbukkit.mockbukkit.world.WorldMock;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Particle cost stays bounded: per-player feedback goes to that player, and LOW keeps critical cues. */
class SessionFxTest {

    private ServerMock server;
    private WorldMock world;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        world = server.addSimpleWorld("arena");
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private PlayerMock player(double x) {
        PlayerMock p = server.addPlayer();
        p.teleport(new Location(world, x, 64, 0));
        return p;
    }

    private static SessionFx fx(ParticleBudget budget, List<Player> viewers, Map<Player, EffectsProfile> profiles) {
        return new SessionFx(budget, () -> viewers, p -> profiles.getOrDefault(p, EffectsProfile.NORMAL), () -> 1);
    }

    @Test
    void personalFeedbackCostsOnePlayersWorthWhateverTheLobbySize() {
        PlayerMock scorer = player(0);
        List<Player> lobby = new ArrayList<>();
        lobby.add(scorer);
        for (int i = 0; i < 49; i++) {
            lobby.add(player(i % 7));
        }
        ParticleBudget budget = new ParticleBudget(300);
        fx(budget, lobby, Map.of()).personal(scorer, Particle.END_ROD, scorer.getLocation(), 3, 0.1, 0, null);
        assertEquals(3, budget.usedThisTick(), "three particles for the scorer, not 3 x 50");
    }

    @Test
    void lowEffectsHalveImportantFeedbackButNeverDropIt() {
        PlayerMock low = player(0);
        ParticleBudget budget = new ParticleBudget(300);
        fx(budget, List.of(low), Map.of(low, EffectsProfile.LOW)).personal(low, Particle.END_ROD, low.getLocation(), 1,
                0, 0, null);
        assertEquals(1, budget.usedThisTick(), "at least one particle on LOW");
    }

    @Test
    void cosmeticParticlesYieldToTheBudgetCriticalOnesDoNot() {
        PlayerMock p = player(0);
        ParticleBudget budget = new ParticleBudget(20);
        SessionFx fx = fx(budget, List.of(p), Map.of());
        fx.critical(Particle.FLAME, p.getLocation(), 18, 0, 0, null);
        fx.cosmetic(Particle.END_ROD, p.getLocation(), 10, 0, 0, null);
        assertEquals(20, budget.usedThisTick(), "only 2 cosmetic particles fit after 18 critical ones");
        fx.critical(Particle.FLAME, p.getLocation(), 5, 0, 0, null);
        assertEquals(25, budget.usedThisTick(), "critical cues always go out");
    }
}
