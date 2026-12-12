package com.cuffcl.arcade.listener;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.game.ArcadeGame;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.session.Participant;
import com.destroystokyo.paper.event.player.PlayerJumpEvent;
import com.destroystokyo.paper.event.player.PlayerStopSpectatingEntityEvent;
import io.papermc.paper.event.player.PlayerClientLoadedWorldEvent;
import java.util.logging.Level;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRecipeDiscoverEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Routes gameplay input to the owning game. Every handler starts with a constant-time session
 * lookup and returns immediately for the vast majority of players outside a match.
 */
public final class SessionEventRouter implements Listener {

    private final ArcadeCore core;
    /** After coming home, a player's hits on other players are ignored for this long. */
    static final int RETURN_GRACE_TICKS = 40;

    public SessionEventRouter(ArcadeCore core) {
        this.core = core;
    }

    /** The running game if the player is an alive participant of a running session, else null. */
    private ArcadeGame activeGame(Player player) {
        GameSession session = core.sessions().sessionOf(player);
        if (session == null || !session.state().isPlaying() || !session.isAlive(player.getUniqueId())) {
            return null;
        }
        return session.game();
    }

    private void safely(GameSession session, String what, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            core.logger().log(Level.SEVERE, "Game handler '" + what + "' failed in " + session.gameId(), ex);
            session.stop(GameSession.StopReason.ERROR);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        GameSession session = core.sessions().sessionOf(player);
        if (session == null) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (session.isMovementLocked(player.getUniqueId())) {
            // Settling onto the floor is allowed; falling out of the arena is not (a winner frozen
            // over a hole on the results screen would otherwise drop into the void).
            boolean fallingOut = to.getY() < from.getY() && to.getY() < session.arena().bounds().minY();
            if (from.getX() != to.getX() || from.getZ() != to.getZ() || to.getY() > from.getY() || fallingOut) {
                Participant participant = session.participant(player.getUniqueId());
                Location anchor = participant == null ? null : participant.spawn();
                Location fixed = anchor != null && anchor.getWorld().equals(from.getWorld())
                        && anchor.distanceSquared(from) < 4.0 ? anchor : from.clone();
                fixed.setYaw(to.getYaw());
                fixed.setPitch(to.getPitch());
                core.teleporter().expect(player, fixed);
                event.setTo(fixed);
            }
            return;
        }
        if (!session.state().isPlaying() || !session.isAlive(player.getUniqueId())) {
            return;
        }
        ArcadeGame game = session.game();
        safely(session, "move", () -> game.onMove(player, from, to));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInput(PlayerInputEvent event) {
        ArcadeGame game = activeGame(event.getPlayer());
        if (game != null) {
            GameSession session = core.sessions().sessionOf(event.getPlayer());
            Input input = event.getInput();
            safely(session, "input", () -> game.onInput(event.getPlayer(), input.isJump(), input.isSneak()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onJump(PlayerJumpEvent event) {
        ArcadeGame game = activeGame(event.getPlayer());
        if (game != null) {
            GameSession session = core.sessions().sessionOf(event.getPlayer());
            safely(session, "jump", () -> game.onJump(event.getPlayer()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        Player player = event.getPlayer();
        GameSession session = core.sessions().sessionOf(player);
        if (session == null) {
            return;
        }
        if ((session.isCinematic() || session.isSkipVoteOpen()) && event.isSneaking()) {
            session.cinematicSneak(player);
            return;
        }
        ArcadeGame game = activeGame(player);
        if (game != null) {
            safely(session, "sneak", () -> game.onSneak(player, event.isSneaking()));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onStopSpectating(PlayerStopSpectatingEntityEvent event) {
        Player player = event.getPlayer();
        GameSession session = core.sessions().sessionOf(player);
        if (session == null) {
            return;
        }
        if (session.isCinematic() && !session.isCameraReleasing()) {
            event.setCancelled(true);
            session.cinematicSneak(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSprint(PlayerToggleSprintEvent event) {
        ArcadeGame game = activeGame(event.getPlayer());
        if (game != null) {
            GameSession session = core.sessions().sessionOf(event.getPlayer());
            safely(session, "sprint", () -> game.onSprint(event.getPlayer(), event.isSprinting()));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) {
            return;
        }
        ArcadeGame game = activeGame(event.getPlayer());
        if (game != null) {
            GameSession session = core.sessions().sessionOf(event.getPlayer());
            safely(session, "swing", () -> game.onSwing(event.getPlayer()));
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        GameSession session = core.sessions().sessionOf(player);
        if (session == null || !core.sessions().isInArena(player)) {
            return;
        }
        if (event.getAction() == Action.PHYSICAL || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            event.setUseInteractedBlock(Event.Result.DENY);
        }
        event.setUseItemInHand(Event.Result.DENY);
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            ArcadeGame game = activeGame(player);
            if (game != null) {
                safely(session, "right click", () -> game.onRightClick(player));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHotbar(PlayerItemHeldEvent event) {
        ArcadeGame game = activeGame(event.getPlayer());
        if (game != null) {
            GameSession session = core.sessions().sessionOf(event.getPlayer());
            safely(session, "hotbar", () -> game.onHotbar(event.getPlayer(), event.getPreviousSlot(), event.getNewSlot()));
        }
    }

    /**
     * Game items (potatoes, clocks, feathers) would unlock vanilla recipes, and the client would show a
     * "New Recipes Unlocked" toast over the sidebar during the match. Nothing from a match is added to the
     * player's recipe book.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRecipe(PlayerRecipeDiscoverEvent event) {
        if (core.sessions().sessionOf(event.getPlayer()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMelee(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker) || !(event.getEntity() instanceof Player victim)) {
            return;
        }
        GameSession session = core.sessions().sessionOf(attacker);
        if (session == null) {
            // a click still on its way from the match must not hurt someone outside the match: the player
            // was hitting other players a moment ago, and is now standing next to someone else
            if (core.snapshots().justReturned(attacker.getUniqueId(), RETURN_GRACE_TICKS)) {
                event.setCancelled(true);
            }
            return;
        }
        event.setCancelled(true);
        if (session != core.sessions().sessionOf(victim) || !session.state().isPlaying()
                || !session.isAlive(attacker.getUniqueId()) || !session.isAlive(victim.getUniqueId())) {
            return;
        }
        ArcadeGame game = session.game();
        safely(session, "attack", () -> game.onAttack(attacker, victim));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        Player player = event.getPlayer();
        ArcadeGame game = activeGame(player);
        if (game == null) {
            GameSession session = core.sessions().sessionOf(player);
            if (event.isFlying() && session != null && session.state().isInArena() && session.isAlive(player.getUniqueId())
                    && player.getGameMode() != GameMode.SPECTATOR
                    && player.getGameMode() != GameMode.CREATIVE) {
                // alive participants never start flying in an arena outside a game's double jump
                event.setCancelled(true);
            }
            return;
        }
        GameSession session = core.sessions().sessionOf(player);
        boolean[] handled = {false};
        safely(session, "toggle flight", () -> handled[0] = game.onToggleFlight(player));
        if (handled[0] || event.isFlying()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClientLoaded(PlayerClientLoadedWorldEvent event) {
        GameSession session = core.sessions().sessionOf(event.getPlayer());
        if (session == null) {
            return;
        }
        Participant participant = session.participant(event.getPlayer().getUniqueId());
        if (participant == null || !participant.awaitsClientLoad() || !participant.inArena()) {
            return;
        }
        // the loading phase decides when that makes the player ready (see LoadingPhase#isReady); the
        // report may even arrive before the teleport's completion callback has run
        if (event.isTimeout()) {
            participant.clientLoadTimedOut(true);
        } else if (participant.clientLoadedAtTick() < 0) {
            participant.clientLoaded(session.ticks());
        }
    }
}
