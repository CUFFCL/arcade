package com.cuffcl.arcade.game.games.simonsays.challenge;

/** Optional arena features that unlock extra Simon commands. */
public enum Capability {
    /** At least two coloured floor zones exist. */
    COLOR_ZONES,
    /** A circle around the centre is configured. */
    CIRCLE,
    /** Simon has a position players can look at. */
    SIMON_TARGET,
    /** The game can place temporary marked zones on the floor. */
    MARKERS
}
