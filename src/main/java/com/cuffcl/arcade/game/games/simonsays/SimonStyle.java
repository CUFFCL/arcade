package com.cuffcl.arcade.game.games.simonsays;

import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import java.util.Random;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

/**
 * How one command looks on screen. Colour never says whether a command is real: the style is
 * picked for each command independently of its prefix, so a red, threatening command can be real
 * or fake and players have to READ the prefix. EASY and NORMAL keep one calm, readable look; from
 * HARD on the look varies (all red, inverted, gold and red, a prefix that flickers while it types).
 */
public enum SimonStyle {
    /** Dark red prefix, white command (the classic look). */
    CLASSIC(NamedTextColor.DARK_RED, NamedTextColor.WHITE, false),
    /** Everything blood red. */
    ALL_RED(NamedTextColor.RED, NamedTextColor.RED, false),
    /** White prefix, red command. */
    INVERTED(NamedTextColor.WHITE, NamedTextColor.RED, false),
    /** Gold prefix, dark red command. */
    GOLD_RED(NamedTextColor.GOLD, NamedTextColor.DARK_RED, false),
    /** The prefix flickers red and white while it types; the command is red. */
    FLICKER(NamedTextColor.RED, NamedTextColor.RED, true);

    private final TextColor prefix;
    private final TextColor command;
    private final boolean flicker;

    SimonStyle(TextColor prefix, TextColor command, boolean flicker) {
        this.prefix = prefix;
        this.command = command;
        this.flicker = flicker;
    }

    /** The look of the next command: never chosen from whether it is real. */
    public static SimonStyle pick(SimonPhase phase, Random random) {
        if (phase.level() <= 2) {
            return CLASSIC;
        }
        SimonStyle[] all = values();
        return all[random.nextInt(all.length)];
    }

    /** The prefix as shown; {@code frame} advances the flicker while it types. */
    public Component prefix(String text, int frame) {
        TextColor color = flicker && frame % 4 >= 2 ? NamedTextColor.WHITE : prefix;
        return Component.text(text, color).decorate(TextDecoration.BOLD);
    }

    public Component command(String text) {
        return Component.text(text, command).decorate(TextDecoration.BOLD);
    }
}
