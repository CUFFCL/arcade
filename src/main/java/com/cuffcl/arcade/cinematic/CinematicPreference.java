package com.cuffcl.arcade.cinematic;

/**
 * The intro preference stored in player profiles before 1.1. Every match now plays its intro for everyone (only a skip
 * vote skips it), so the value is kept for stored data and the API but no longer changes what a player sees.
 */
public enum CinematicPreference {
    /** Always watch intros. */
    ON,
    /** Watch an intro the first time a game is encountered. */
    FIRST,
    /** Never watch intros. */
    OFF
}
