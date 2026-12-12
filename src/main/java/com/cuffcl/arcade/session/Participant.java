package com.cuffcl.arcade.session;

import java.util.UUID;
import org.bukkit.Location;

/** Mutable per-match state of one participant. Owned by its session; main thread only. */
public final class Participant {

    public enum Status { ALIVE, ELIMINATED, LEFT }

    private final UUID id;
    private final String name;
    private Status status = Status.ALIVE;
    private Location spawn;
    private boolean snapshotSaved;
    private boolean inArena;
    private boolean ready;
    private long teleportedAtTick = -1;
    /** The teleport into the arena changed worlds, so the client shows a loading screen and reports when done. */
    private boolean awaitsClientLoad;
    /** Session tick the client reported it finished loading the arena, or -1. */
    private long clientLoadedAtTick = -1;
    /** Paper gave up waiting for this client to report (it never sent "loaded"). */
    private boolean clientLoadTimedOut;
    /** Session tick the arena terrain around the spawn had all been delivered to the client, or -1. */
    private long terrainSentAtTick = -1;
    private boolean watchingCinematic;
    private long eliminatedAtTick = -1;
    private boolean restored;
    private boolean inTransit;

    public Participant(UUID id, String name) {
        this.id = id;
        this.name = name;
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public Status status() {
        return status;
    }

    public boolean isAlive() {
        return status == Status.ALIVE;
    }

    public boolean hasLeft() {
        return status == Status.LEFT;
    }

    public void markEliminated(long tick) {
        if (status == Status.ALIVE) {
            status = Status.ELIMINATED;
            eliminatedAtTick = tick;
        }
    }

    public void markLeft() {
        status = Status.LEFT;
    }

    public long eliminatedAtTick() {
        return eliminatedAtTick;
    }

    public Location spawn() {
        return spawn == null ? null : spawn.clone();
    }

    public void spawn(Location spawn) {
        this.spawn = spawn == null ? null : spawn.clone();
    }

    public boolean snapshotSaved() {
        return snapshotSaved;
    }

    public void snapshotSaved(boolean saved) {
        this.snapshotSaved = saved;
    }

    public boolean inArena() {
        return inArena;
    }

    public void inArena(boolean value) {
        this.inArena = value;
    }

    public boolean ready() {
        return ready;
    }

    public void ready(boolean value) {
        this.ready = value;
    }

    public long teleportedAtTick() {
        return teleportedAtTick;
    }

    public void teleportedAtTick(long tick) {
        this.teleportedAtTick = tick;
    }

    public boolean awaitsClientLoad() {
        return awaitsClientLoad;
    }

    /** A new teleport into the arena starts: forget what the client said about any earlier world. */
    public void awaitClientLoad(boolean changesWorld) {
        this.awaitsClientLoad = changesWorld;
        this.clientLoadedAtTick = -1;
        this.clientLoadTimedOut = false;
        this.terrainSentAtTick = -1;
    }

    public long terrainSentAtTick() {
        return terrainSentAtTick;
    }

    public void terrainSent(long tick) {
        this.terrainSentAtTick = tick;
    }

    public long clientLoadedAtTick() {
        return clientLoadedAtTick;
    }

    public void clientLoaded(long tick) {
        this.clientLoadedAtTick = tick;
    }

    public boolean clientLoadTimedOut() {
        return clientLoadTimedOut;
    }

    public void clientLoadTimedOut(boolean value) {
        this.clientLoadTimedOut = value;
    }

    public boolean watchingCinematic() {
        return watchingCinematic;
    }

    public void watchingCinematic(boolean value) {
        this.watchingCinematic = value;
    }

    public boolean restored() {
        return restored;
    }

    /** True while the teleport home is in flight; the own state is applied on arrival. */
    public boolean inTransit() {
        return inTransit;
    }

    public void inTransit(boolean value) {
        this.inTransit = value;
    }

    public void restored(boolean value) {
        this.restored = value;
    }
}
