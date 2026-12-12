package com.cuffcl.arcade.game.games.simonsays.challenge;

import com.cuffcl.arcade.game.ColorZone;
import java.util.Locale;

/**
 * One parameterised action, e.g. "STAND ON RED", "SELECT SLOT 3" or "JUMP TWICE".
 *
 * @param count how many events are required (event actions only, 1 or 2)
 */
public record Step(SimonAction action, ColorZone color, int slot, int count) {

    public Step {
        if (action.needsColor() && color == null) {
            throw new IllegalArgumentException(action + " needs a colour");
        }
        if (action.needsSlot() && (slot < 1 || slot > 9)) {
            throw new IllegalArgumentException(action + " needs a slot 1-9");
        }
        if (count < 1 || count > 3) {
            throw new IllegalArgumentException("count must be 1-3");
        }
        if (count > 1 && action.kind() != SimonAction.Kind.EVENT) {
            throw new IllegalArgumentException("only event actions can repeat");
        }
    }

    public static Step of(SimonAction action) {
        return new Step(action, null, 0, 1);
    }

    public static Step color(SimonAction action, ColorZone color) {
        return new Step(action, color, 0, 1);
    }

    public static Step slot(int slot) {
        return new Step(SimonAction.SELECT_SLOT, null, slot, 1);
    }

    public static Step times(SimonAction action, int count) {
        return new Step(action, null, 0, count);
    }

    public String text() {
        String base = action.text();
        if (action.needsColor()) {
            base = String.format(Locale.ROOT, base, color.label());
        } else if (action.needsSlot()) {
            base = String.format(Locale.ROOT, base, slot);
        }
        if (count == 2) {
            base += " TWICE";
        } else if (count == 3) {
            base += " THREE TIMES";
        }
        return base;
    }

    /** Simon's line for exactly this step's text ({@link SimonVoiceLibrary#stepToken}). */
    public String voiceToken() {
        return SimonVoiceLibrary.stepToken(this);
    }
}
