package com.cuffcl.arcade.session;

import com.cuffcl.arcade.api.event.ArcadeRoundStartEvent;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaBlockTracker;
import com.cuffcl.arcade.config.GameSettings;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.fx.SessionFx;
import com.cuffcl.arcade.fx.SoundService;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.QaRequest;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.util.Ticks;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/** {@link GameContext} implementation bound to one {@link GameSession}. */
final class SessionGameContext implements GameContext {

    private final GameSession session;

    SessionGameContext(GameSession session) {
        this.session = session;
    }

    @Override
    public Plugin plugin() {
        return session.core.plugin();
    }

    @Override
    public String sessionId() {
        return session.id();
    }

    @Override
    public GameDefinition definition() {
        return session.definition;
    }

    @Override
    public GameSettings settings() {
        return session.settings;
    }

    @Override
    public Arena arena() {
        return session.arena;
    }

    @Override
    public World world() {
        return session.world;
    }

    @Override
    public Location center() {
        return session.arena.center().toLocation(session.world);
    }

    @Override
    public Random random() {
        return session.random;
    }

    @Override
    public long seed() {
        return session.seed;
    }

    @Override
    public long gameTicks() {
        return session.gameTicks;
    }

    @Override
    public boolean isOvertime() {
        return session.machine.is(GameState.OVERTIME);
    }

    @Override
    public void enterOvertime() {
        session.enterOvertime();
    }

    @Override
    public List<Player> alive() {
        return session.alivePlayers();
    }

    @Override
    public int aliveCount() {
        return session.alivePlayers().size();
    }

    @Override
    public QaRequest qa() {
        return session.options.qa();
    }

    @Override
    public void qaDebug(Component line) {
        if (session.options.qa() == null) {
            return;
        }
        Component out = session.messages.get("qa.debug-prefix").append(line);
        for (Player p : session.viewers()) {
            p.sendMessage(out);
        }
    }

    @Override
    public boolean debugLogging() {
        return session.options.qa() != null || session.core.debug().enabled();
    }

    @Override
    public void debugLog(String line) {
        if (debugLogging()) {
            session.core.logger().info("[" + session.id() + "] " + line);
        }
    }

    @Override
    public void qaComplete() {
        session.qaFinish();
    }

    @Override
    public void roundStarted(int round) {
        try {
            Bukkit.getPluginManager().callEvent(new ArcadeRoundStartEvent(session, round));
        } catch (RuntimeException ex) {
            session.core.logger().log(Level.WARNING, "A plugin failed while handling a round event", ex);
        }
    }

    @Override
    public boolean soloPractice() {
        return session.options.testMode() && session.participants.size() == 1;
    }

    @Override
    public int startingCount() {
        return session.participants.size();
    }

    @Override
    public boolean isAlive(UUID playerId) {
        return session.isAlive(playerId);
    }

    @Override
    public Collection<Player> viewers() {
        return session.viewers();
    }

    @Override
    public Player participant(UUID playerId) {
        return session.participants.containsKey(playerId) ? Bukkit.getPlayer(playerId) : null;
    }

    @Override
    public void eliminate(Player player, String causeKey) {
        session.requestElimination(player, causeKey);
    }

    @Override
    public void finish(List<UUID> survivorsBestFirst) {
        session.finishMatch(survivorsBestFirst);
    }

    @Override
    public int compensationTicks(Player player) {
        return Ticks.pingCompensation(player.getPing(), session.arcade.latency().maxCompensationTicks());
    }

    @Override
    public EffectsProfile profile(Player player) {
        return session.effectsOf(player);
    }

    @Override
    public SessionHud hud() {
        return session.hud;
    }

    @Override
    public SessionFx fx() {
        return session.fx;
    }

    @Override
    public SoundService sounds() {
        return session.sounds;
    }

    @Override
    public SessionEntities entities() {
        return session.entities;
    }

    @Override
    public ArenaBlockTracker blocks() {
        return session.blocks;
    }

    @Override
    public TaskScheduler tasks() {
        return session.tasks;
    }

    @Override
    public Messages messages() {
        return session.messages;
    }

    @Override
    public Component message(String key, TagResolver... resolvers) {
        return session.gameMessage(key, resolvers);
    }

    @Override
    public void broadcast(Component message) {
        session.broadcast(message);
    }

    @Override
    public void teleport(Player player, Location destination) {
        session.core.teleporter().teleportNow(player, destination);
    }

    @Override
    public void returnToSpawn(Player player) {
        session.returnToSpawn(player);
    }

    @Override
    public void freeze(Player player, boolean frozen) {
        if (frozen) {
            session.core.snapshots().freeze(player);
        } else {
            session.core.snapshots().unfreeze(player);
        }
    }
}
