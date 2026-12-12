package com.cuffcl.arcade.cinematic;

import com.cuffcl.arcade.game.GameContext;
import java.util.Collection;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;

/** What cinematic cues can act on: the game context, the audience and temporary scene objects. */
public interface CinematicStage {

    GameContext ctx();

    /** Every participant (watchers and non-watchers); titles go to everybody. */
    Collection<Player> audience();

    /** Players currently watching through the camera. */
    Collection<Player> watchers();

    Location center();

    /** Ticks since the intro script started (after the shared pre-roll). */
    int scriptTick();

    /** Registers an actor; it is moved on the cinematic's timeline and removed when it ends. */
    void track(Actor actor);

    /**
     * The next player to cast as an example player: the match's players in a random order, each at
     * most once per intro. {@code null} once everybody has been cast; the actor then keeps the plain look.
     */
    default Player nextCast() {
        return null;
    }

    /** Registers a scene object that is removed automatically when the cinematic ends. */
    <T extends Display> T scene(T entity);

    /**
     * Shows the audience a different block at {@code at} (a tile that drops, a hole that opens) without
     * touching the world. The real block is shown again when the intro ends or is skipped.
     */
    default void fakeBlock(Location at, BlockData data) {
        fakeBlocks(List.of(at), data);
    }

    /** {@link #fakeBlock} for many blocks at once (sent as one batch per player). */
    default void fakeBlocks(Collection<Location> at, BlockData data) {
    }

    /** Shows the audience the real blocks again wherever {@link #fakeBlock} changed them. */
    default void restoreFakeBlocks() {
    }
}
