package com.cuffcl.arcade.game.games.simonsays;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.games.simonsays.challenge.Requirement;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonAction;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonPhase;
import com.cuffcl.arcade.game.games.simonsays.challenge.Step;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Simon Says visual QA (staff only): scripted command sets and the debug line shown to the QA
 * admin. Normal matches never use this class.
 */
public final class SimonQa {

    private SimonQa() {
    }

    /**
     * A QA script.
     *
     * @param commands   number of commands to issue (0 for presentation-only scripts)
     * @param phase      fixed difficulty, or null to ramp up over the commands
     * @param finalRound start in Simon's Final Round
     * @param wrongOnly  only show the wrong-answer and elimination presentation
     */
    public record Script(String mode, int commands, SimonPhase phase, boolean finalRound, boolean wrongOnly) {

        /** Difficulty for the n-th command (0-based). */
        public SimonPhase phaseFor(int index) {
            if (phase != null) {
                return phase;
            }
            return switch (Math.min(3, index / 5)) {
                case 0 -> SimonPhase.ONE;
                case 1 -> SimonPhase.TWO;
                case 2 -> SimonPhase.THREE;
                default -> SimonPhase.FOUR;
            };
        }

        /** Which generated commands this script wants for the n-th command. */
        public Predicate<SimonChallenge> filter(int index) {
            return switch (mode) {
                case "basic" -> c -> c.real() && c.requirement() instanceof Requirement.Single && !mentionsColor(c);
                case "fake" -> c -> !c.real();
                case "fast" -> c -> c.responseTicks() <= 45;
                case "compound" -> c -> c.requirement() instanceof Requirement.All || c.requirement() instanceof Requirement.Sequence;
                case "memory" -> index == 0 ? c -> c.requirement() instanceof Requirement.Remember
                        : c -> c.recallColor() != null || c.recallSlot() > 0;
                case "color" -> SimonQa::mentionsColor;
                // the playtest's FREEZE false kill: only real stillness commands, many in a row
                case "freeze" -> c -> c.real() && c.requirement() instanceof Requirement.Single single
                        && single.step().action().kind() == SimonAction.Kind.STILL;
                default -> c -> true;
            };
        }
    }

    public static Script script(String mode) {
        String m = mode == null ? "random" : mode.toLowerCase(Locale.ROOT);
        return switch (m) {
            case "basic" -> new Script(m, 3, SimonPhase.ONE, false, false);
            case "freeze" -> new Script(m, 12, SimonPhase.TWO, false, false);
            case "fake" -> new Script(m, 3, SimonPhase.THREE, false, false);
            case "fast" -> new Script(m, 3, SimonPhase.FOUR, false, false);
            case "compound" -> new Script(m, 3, SimonPhase.FOUR, false, false);
            case "memory" -> new Script(m, 2, SimonPhase.THREE, false, false);
            case "color" -> new Script(m, 3, SimonPhase.TWO, false, false);
            case "final" -> new Script(m, 3, SimonPhase.FINAL, true, false);
            case "wrong" -> new Script(m, 0, null, false, true);
            case "difficulty-1" -> new Script(m, 8, SimonPhase.ONE, false, false);
            case "difficulty-2" -> new Script(m, 8, SimonPhase.TWO, false, false);
            case "difficulty-3" -> new Script(m, 8, SimonPhase.THREE, false, false);
            case "difficulty-4" -> new Script(m, 8, SimonPhase.FOUR, false, false);
            default -> new Script("random", 20, null, false, false);
        };
    }

    static boolean mentionsColor(SimonChallenge c) {
        String text = c.command();
        for (ColorZone zone : ColorZone.values()) {
            if (text.contains(zone.label())) {
                return true;
            }
        }
        return false;
    }

    /** Short command type for the debug line. */
    public static String type(SimonChallenge c) {
        if (c.recallColor() != null || c.recallSlot() > 0) {
            return "MEMORY RECALL";
        }
        return switch (c.requirement()) {
            case Requirement.Remember r -> "MEMORY";
            case Requirement.All a -> "COMPOUND";
            case Requirement.Sequence s -> "SEQUENCE";
            case Requirement.SneakUntilBell b -> "TIMING (BELL)";
            case Requirement.StillUntilCue q -> "TIMING (CUE)";
            case Requirement.MoveWhileTone t -> "TIMING (TONE)";
            case Requirement.MoveThenFreeze f -> "TIMING (FREEZE)";
            case Requirement.Single s -> mentionsColor(c) ? "COLOR" : "BASIC";
        };
    }

    /** What a perfect player does, e.g. "JUMP -> SNEAK", or "IGNORE" for fakes. */
    public static String expected(SimonChallenge c) {
        if (!c.real()) {
            return "IGNORE (fake, keep doing what you were doing)";
        }
        return switch (c.requirement()) {
            case Requirement.Single s -> step(s.step());
            case Requirement.All a -> a.steps().stream().map(SimonQa::step).collect(Collectors.joining(" + "));
            case Requirement.Sequence q -> q.steps().stream().map(SimonQa::step).collect(Collectors.joining(" -> "));
            case Requirement.SneakUntilBell b -> "SNEAK until the bell";
            case Requirement.StillUntilCue q -> "STAND STILL until the green cue";
            case Requirement.MoveWhileTone t -> "MOVE only while the tone plays";
            case Requirement.MoveThenFreeze f -> "MOVE, then FREEZE";
            case Requirement.Remember r -> "REMEMBER " + (c.rememberColor() != null ? c.rememberColor().label() : "SLOT " + c.rememberSlot());
        };
    }

    private static String step(Step s) {
        StringBuilder out = new StringBuilder(s.action().name().replace('_', ' '));
        if (s.color() != null) {
            out.append(' ').append(s.color().label());
        }
        if (s.slot() > 0) {
            out.append(' ').append(s.slot());
        }
        if (s.count() > 1) {
            out.append(" x").append(s.count());
        }
        return out.toString();
    }

    /** The QA admin's debug lines for one command. */
    public static List<String> describe(int number, SimonPhase phase, SimonChallenge c, int typingTicks) {
        return List.of(
                "Challenge #" + number + " • Difficulty " + phase.level() + " • " + (c.real() ? "REAL" : "FAKE") + " • Type "
                        + type(c),
                "Expected: " + expected(c),
                String.format(Locale.ROOT, "Deadline: %.1fs after the text completes • typing %.2fs • voice: prefix at 0.00s,"
                        + " command at %.2fs", c.responseTicks() / 20.0, typingTicks / 20.0, typingTicks / 20.0));
    }
}
