package com.cuffcl.arcade.game;

import com.cuffcl.arcade.fx.EffectsProfile;

/**
 * A staff visual QA preview attached to a test session (see {@code /minigame qa}). QA sessions are
 * test sessions: no rewards, stats, streaks or wins, nobody else can join, and eliminations are
 * shown but never applied.
 *
 * @param kind      what the preview shows
 * @param simonMode Simon Says script for {@link Kind#SIMON} ({@code basic}, {@code random}, ...), the
 *                  view of a {@link Kind#GAME} preview, else null
 * @param effects   effects profile to render the preview with, or null for the admin's own setting
 */
public record QaRequest(Kind kind, String simonMode, EffectsProfile effects) {

    /**
     * {@link #FULL} is the whole player experience in order (loading, intro, countdown, the game,
     * overtime, victory) with QA's guarantees: nothing is paid or recorded and eliminations are only
     * shown.
     */
    public enum Kind { CINEMATIC, ELIMINATION, OVERTIME, VICTORY, EFFECTS, GAME, SIMON, FULL }

    /** Whether the intro cinematic plays in this preview. */
    public boolean playsIntro() {
        return kind == Kind.CINEMATIC || kind == Kind.FULL;
    }

    /** Whether the preview ends when the intro does (intro-only previews). */
    public boolean endsAfterIntro() {
        return kind == Kind.CINEMATIC;
    }

    /** Whether the countdown runs (real games keep it; single-moment previews skip it). */
    public boolean playsCountdown() {
        return kind == Kind.GAME || kind == Kind.SIMON || kind == Kind.FULL;
    }
}
