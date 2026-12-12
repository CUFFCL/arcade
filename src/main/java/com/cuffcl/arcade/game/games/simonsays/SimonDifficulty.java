package com.cuffcl.arcade.game.games.simonsays;

import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import org.bukkit.Color;
import org.bukkit.Material;

/**
 * Presentation of Simon's difficulty grades: 1 EASY, 2 NORMAL, 3 HARD, 4 NIGHTMARE and the FINAL
 * ROUND. The grade itself is {@link SimonPhase}; its gameplay (response time, decoys, compound and
 * memory commands, strikes) lives there and in the generator. This class only maps a grade to what
 * players see and hear. Display names are in messages.yml ({@code games.simon_says.difficulty.<n>}).
 */
public final class SimonDifficulty {

    private SimonDifficulty() {
    }

    /** Voice clip announcing the grade. */
    public static String voiceToken(SimonPhase phase) {
        return switch (phase) {
            case ONE -> "easy";
            case TWO -> "normal";
            case THREE -> "hard";
            case FOUR -> "nightmare";
            case FINAL -> "final_round";
        };
    }

    /** Colour of Simon's lights at this grade: calm white, amber, orange, blood red, flickering red. */
    public static Color glow(SimonPhase phase) {
        return switch (phase) {
            case ONE -> Color.fromRGB(220, 220, 230);
            case TWO -> Color.fromRGB(255, 200, 40);
            case THREE -> Color.fromRGB(255, 110, 20);
            case FOUR -> Color.fromRGB(200, 0, 0);
            case FINAL -> Color.fromRGB(255, 0, 30);
        };
    }

    /** Glass of the light ring at rest. */
    public static Material lightMaterial(SimonPhase phase) {
        return switch (phase) {
            case ONE -> Material.WHITE_STAINED_GLASS;
            case TWO -> Material.YELLOW_STAINED_GLASS;
            case THREE -> Material.ORANGE_STAINED_GLASS;
            case FOUR, FINAL -> Material.RED_STAINED_GLASS;
        };
    }

    /** Solid block the lights flash to when Simon gives a command. */
    public static Material commandMaterial(SimonPhase phase) {
        return switch (phase) {
            case ONE -> Material.WHITE_CONCRETE;
            case TWO -> Material.YELLOW_CONCRETE;
            case THREE -> Material.ORANGE_CONCRETE;
            case FOUR, FINAL -> Material.RED_CONCRETE;
        };
    }

    /**
     * On EASY only a fake command has a subtle tell (dim purple lights), as a beginner's aid; from
     * NORMAL on the prefix has to be read (real and fake commands look the same otherwise).
     */
    public static boolean decoysHaveTell(SimonPhase phase) {
        return phase.level() <= 1;
    }
}
