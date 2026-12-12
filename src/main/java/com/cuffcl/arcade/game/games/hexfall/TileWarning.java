package com.cuffcl.arcade.game.games.hexfall;

/**
 * The stages a cracked Hexfall tile goes through before it drops, as fractions of the crack delay:
 * NORMAL, then CRACK (immediately), FLASH (a quick bright flicker), FADE (see-through glass, still
 * solid) and finally DROP. Pure, so the timing can be tested for every crack delay.
 */
public final class TileWarning {

    public enum Stage { CRACK, FLASH, FADE, DROP }

    /** Share of the crack delay after which the tile flashes. */
    public static final double FLASH_AT = 0.4;
    /** Share of the crack delay after which the tile turns see-through. */
    public static final double FADE_AT = 0.7;

    private TileWarning() {
    }

    /** The stage a tile cracked {@code age} ticks ago is in, for the given crack delay. */
    public static Stage stage(long age, int delay) {
        if (age >= delay) {
            return Stage.DROP;
        }
        if (delay >= 3 && age >= Math.round(delay * FADE_AT)) {
            return Stage.FADE;
        }
        if (delay >= 3 && age >= Math.round(delay * FLASH_AT)) {
            return Stage.FLASH;
        }
        return Stage.CRACK;
    }
}
