package com.cuffcl.arcade.session;

import com.cuffcl.arcade.cinematic.Actor;
import com.cuffcl.arcade.cinematic.CinematicScript;
import com.cuffcl.arcade.cinematic.CinematicStage;
import com.cuffcl.arcade.game.GameContext;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.util.ServerCompat;
import com.cuffcl.arcade.util.Ticks;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;

/**
 * Plays the game's in-engine intro on one timeline for the whole session. Watchers ride a smoothly
 * interpolated camera entity in spectator mode; everyone else waits frozen at their spawn. The
 * camera first holds still on the opening shot for a short pre-roll so every client has the scene
 * rendered, then cues, props and actors all advance from the same session tick. Skipping needs a
 * majority vote (see {@link GameSession#voteSkip}). Movement and damage stay locked throughout.
 */
final class CinematicPhase implements SessionPhase, CinematicStage {

    private final GameSession s;
    private CinematicScript script;
    private final List<Player> watchers = new ArrayList<>();
    private final List<Display> sceneObjects = new ArrayList<>();
    private final List<Actor> actors = new ArrayList<>();
    /** Who is still to be cast this intro (shuffled once, on the first actor). */
    private Deque<Player> cast;
    /** Blocks shown differently to the audience during the intro, restored to the real block afterwards. */
    private final List<Location> fakeBlocks = new ArrayList<>();
    private ItemDisplay camera;
    private int cueIndex;
    private int duration;
    private int preRoll;
    private int scriptTick;
    private boolean finished;

    CinematicPhase(GameSession session) {
        this.s = session;
    }

    static boolean anyoneWantsToWatch(GameSession s) {
        if (s.options.qa() != null) {
            // QA cinematic previews always play, even with intros disabled; other previews never do
            return s.options.qa().playsIntro();
        }
        // every match plays its intro for everyone, however often they have seen it: only a skip vote
        // (or the server-wide cinematics.enabled switch) skips it
        return s.arcade.cinematics().enabled() && !s.alivePlayers().isEmpty();
    }

    @Override
    public void enter() {
        finished = false;
        cueIndex = 0;
        if (s.options.qa() != null && !s.options.qa().playsIntro()) {
            s.transition(GameState.COUNTDOWN);
            return;
        }
        try {
            script = s.game.introCinematic();
        } catch (RuntimeException ex) {
            s.core.logger().log(Level.WARNING, "Intro cinematic of " + s.definition.id() + " failed to build", ex);
            s.transition(GameState.COUNTDOWN);
            return;
        }
        duration = Math.min(script.durationTicks(), s.arcade.cinematics().maxSeconds() * Ticks.PER_SECOND);
        preRoll = s.options.qa() != null ? 5 : s.arcade.cinematics().preRollTicks();
        scriptTick = -1;
        if (s.skipVotes == null) {
            s.openSkipVoting(true);
        }
        s.showSkipBar(true);
        s.refreshSkipVotes();
        for (Player p : s.viewers()) {
            // "players loaded" is done; during the intro only the skip bar stays at the top
            s.hud.hideBossBar(p);
        }
        boolean cameraMode = s.arcade.cinematics().cameraMode();
        CinematicScript.Pose start = script.poseAt(0);
        Location cameraLoc = new Location(s.world, start.position().x(), start.position().y(), start.position().z(),
                start.yaw(), start.pitch());
        if (cameraMode) {
            camera = s.entities.spawn(cameraLoc, ItemDisplay.class, d -> d.setTeleportDuration(2));
        }
        for (Player p : s.alivePlayers()) {
            // everyone watches; having seen this intro before is never a reason to miss it
            watchers.add(p);
            Participant participant = s.participants.get(p.getUniqueId());
            if (camera != null && participant != null) {
                participant.watchingCinematic(true);
                p.setGameMode(GameMode.SPECTATOR);
                s.core.teleporter().teleportNow(p, cameraLoc);
            }
            p.sendMessage(s.messages.get("cinematic.skip-prompt")
                    .clickEvent(ClickEvent.runCommand("/minigame skip"))
                    .hoverEvent(HoverEvent.showText(s.messages.get("cinematic.skip-hover"))));
        }
    }

    @Override
    public void tick() {
        if (finished) {
            return;
        }
        int elapsed = (int) s.stateTicks;
        // the opening shot holds still during the pre-roll; the script starts for everyone at once
        int t = Math.max(0, elapsed - preRoll);
        if (camera != null && camera.isValid()) {
            CinematicScript.Pose pose = script.poseAt(t);
            Location loc = new Location(s.world, pose.position().x(), pose.position().y(), pose.position().z(),
                    pose.yaw(), pose.pitch());
            // a declared cut is a clean cut: no two-tick streak across the arena
            boolean cut = elapsed >= preRoll && isCut(t);
            camera.setTeleportDuration(cut ? 0 : 2);
            camera.teleport(loc);
            if (elapsed == 1 || elapsed % 20 == 0) {
                for (Player watcher : watchers) {
                    if (watcher.isOnline() && watcher.getGameMode() == GameMode.SPECTATOR) {
                        watcher.setSpectatorTarget(camera);
                    }
                }
            }
        }
        if (elapsed >= preRoll) {
            scriptTick = t;
            List<CinematicScript.Cue> cues = script.cues();
            while (cueIndex < cues.size() && cues.get(cueIndex).tick() <= t) {
                try {
                    cues.get(cueIndex).action().accept(this);
                } catch (RuntimeException ex) {
                    s.core.logger().log(Level.WARNING, "Cinematic cue failed in " + s.definition.id(), ex);
                }
                cueIndex++;
            }
            for (Actor actor : actors) {
                actor.advance();
            }
        }
        if (elapsed % 10 == 0) {
            s.refreshSkipVotes();
        }
        if (s.cinematicSkipped || t >= duration) {
            boolean skipped = s.cinematicSkipped;
            finish();
            if (skipped) {
                SessionHud.title(s.viewers(), s.messages.get("cinematic.skipped-title"), Component.empty(), 2, 20, 6);
            }
            if (s.options.qa() != null && s.options.qa().endsAfterIntro()) {
                s.qaFinish();
            } else {
                s.transition(GameState.COUNTDOWN);
            }
        }
    }

    private boolean isCut(int tick) {
        for (CinematicScript.Marker m : script.markers()) {
            if (m.kind() == CinematicScript.Marker.Kind.CUT && m.tick() == tick) {
                return true;
            }
        }
        return false;
    }

    /** A participant left mid-intro. Skip votes are handled by the session. */
    void playerLeft(UUID id) {
        watchers.removeIf(p -> p.getUniqueId().equals(id));
    }

    private void finish() {
        if (finished) {
            return;
        }
        finished = true;
        s.cameraReleasing(true);
        for (Player watcher : watchers) {
            Participant participant = s.participants.get(watcher.getUniqueId());
            if (participant == null || !watcher.isOnline() || participant.hasLeft()) {
                continue;
            }
            if (participant.watchingCinematic()) {
                // release the camera, stand the player on the spawn, then leave spectator mode, so the
                // client is never left floating in adventure mode (anti-fly kicks)
                ServerCompat.releaseCamera(watcher);
                participant.watchingCinematic(false);
                Location spawn = participant.spawn();
                if (spawn != null) {
                    s.core.teleporter().teleportNow(watcher, spawn);
                }
                watcher.setVelocity(new Vector());
                watcher.setFallDistance(0f);
                watcher.setGameMode(GameMode.ADVENTURE);
                s.core.snapshots().freeze(watcher);
            }
        }
        for (Display display : sceneObjects) {
            s.entities.remove(display);
        }
        sceneObjects.clear();
        for (Actor actor : actors) {
            actor.remove();
        }
        actors.clear();
        restoreFakeBlocks();
        s.showSkipBar(false);
        if (camera != null) {
            s.entities.remove(camera);
            camera = null;
        }
        watchers.clear();
    }

    @Override
    public void exit() {
        finish();
    }

    // ------------------------------------------------------------------ CinematicStage

    @Override
    public GameContext ctx() {
        return s.context;
    }

    @Override
    public Collection<Player> audience() {
        return s.viewers();
    }

    @Override
    public Collection<Player> watchers() {
        return List.copyOf(watchers);
    }

    @Override
    public Location center() {
        return s.arena.center().toLocation(s.world);
    }

    @Override
    public int scriptTick() {
        return Math.max(0, scriptTick);
    }

    @Override
    public void track(Actor actor) {
        actors.add(actor);
    }

    @Override
    public Player nextCast() {
        if (cast == null) {
            List<Player> players = new ArrayList<>(s.context.alive());
            Collections.shuffle(players, ThreadLocalRandom.current());
            cast = new ArrayDeque<>(players);
        }
        Player next;
        while ((next = cast.poll()) != null) {
            if (next.isOnline()) {
                return next;
            }
        }
        return null;
    }

    @Override
    public void fakeBlocks(Collection<Location> at, BlockData data) {
        List<BlockState> states = new ArrayList<>();
        for (Location l : at) {
            Block block = l.getBlock();
            if (!fakeBlocks.contains(block.getLocation())) {
                fakeBlocks.add(block.getLocation());
            }
            BlockState state = block.getState();
            state.setBlockData(data);
            states.add(state);
        }
        sendStates(states);
    }

    @Override
    public void restoreFakeBlocks() {
        List<BlockState> real = new ArrayList<>();
        for (Location at : fakeBlocks) {
            real.add(at.getBlock().getState());
        }
        fakeBlocks.clear();
        sendStates(real);
    }

    /** One batched block update per player in the arena world (it only changes what their client shows). */
    private void sendStates(List<BlockState> states) {
        if (states.isEmpty()) {
            return;
        }
        int sent = 0;
        for (Player p : s.viewers()) {
            if (p.isOnline() && p.getWorld().equals(s.world)) {
                try {
                    p.sendBlockChanges(states);
                    sent++;
                } catch (RuntimeException unsupported) {
                    s.core.debug().log("Intro block view change failed: " + unsupported);
                    return;
                }
            }
        }
        s.core.debug().log("Intro block view: " + states.size() + " blocks shown as " + states.get(0).getType()
                + " to " + sent + " players");
    }

    @Override
    public <T extends Display> T scene(T entity) {
        if (entity != null) {
            sceneObjects.add(entity);
        }
        return entity;
    }
}
