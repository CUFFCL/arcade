package com.cuffcl.arcade.game.games.riftrun;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Pure Rift Run rules: prompts, difficulty and who is safe. */
public final class RiftRules {

    /** Prompt kinds, unlocked with difficulty. */
    public enum Kind { ENTER, AVOID, ENTER_EITHER, DO_NOT_ENTER }

    /** A round prompt. {@code second} is only used by ENTER_EITHER. */
    public record Prompt(Kind kind, ColorZone first, ColorZone second) {
        public String text() {
            return switch (kind) {
                case ENTER -> "ENTER " + first.label();
                case AVOID -> "AVOID " + first.label();
                case ENTER_EITHER -> "ENTER " + first.label() + " OR " + second.label();
                case DO_NOT_ENTER -> "DO NOT ENTER " + first.label();
            };
        }

        /** Whether a player standing in rift colour {@code at} (null = no rift) is safe. */
        public boolean safe(ColorZone at) {
            return switch (kind) {
                case ENTER -> at == first;
                case ENTER_EITHER -> at == first || at == second;
                case AVOID, DO_NOT_ENTER -> at != first;
            };
        }
    }

    /** One rift on the field for a round. A null colour means a decoy rift. */
    public record Rift(ColorZone color, Vec3 from, Vec3 to) {
        public Vec3 positionAt(double progress) {
            return Vec3.lerp(from, to, Math.max(0, Math.min(1, progress)));
        }

        public boolean decoy() {
            return color == null;
        }
    }

    private static final int READ_TICKS = 20;
    private static final double SPRINT_BLOCKS_PER_TICK = 0.28;

    private RiftRules() {
    }

    /** Difficulty level 1-5 from elapsed seconds (5 = overtime). */
    public static int level(long seconds, boolean overtime) {
        if (overtime) {
            return 5;
        }
        return seconds < 40 ? 1 : seconds < 80 ? 2 : seconds < 120 ? 3 : 4;
    }

    public static int roundTicks(int level) {
        return switch (level) {
            case 1 -> 120;
            case 2 -> 100;
            case 3 -> 84;
            case 4 -> 68;
            default -> 54;
        };
    }

    /**
     * Round length on this arena. The levels were tuned for a small arena; on a big map the farthest
     * rift can be out of reach in the time they give. The round is never shorter than a second to
     * read the prompt plus a sprint over half the distance between the two farthest slots.
     */
    public static int roundTicks(int level, double slotSpread) {
        int floor = (int) Math.ceil(READ_TICKS + slotSpread * 0.5 / SPRINT_BLOCKS_PER_TICK);
        return Math.max(roundTicks(level), floor);
    }

    /** Distance between the two slots farthest apart. */
    public static double spread(List<Vec3> slots) {
        double best = 0;
        for (Vec3 a : slots) {
            for (Vec3 b : slots) {
                best = Math.max(best, a.horizontalDistanceSquared(b));
            }
        }
        return Math.sqrt(best);
    }

    public static int colorCount(int level, int slots) {
        int wanted = switch (level) {
            case 1 -> 3;
            case 2 -> 4;
            case 3 -> 5;
            default -> 6;
        };
        return Math.max(2, Math.min(wanted, slots));
    }

    public static Prompt prompt(int level, List<ColorZone> colors, Random random) {
        List<Kind> kinds = new ArrayList<>(List.of(Kind.ENTER));
        if (level >= 3) {
            kinds.add(Kind.AVOID);
            kinds.add(Kind.ENTER_EITHER);
        }
        if (level >= 4) {
            kinds.add(Kind.DO_NOT_ENTER);
        }
        Kind kind = kinds.get(random.nextInt(kinds.size()));
        List<ColorZone> shuffled = new ArrayList<>(colors);
        Collections.shuffle(shuffled, random);
        ColorZone first = shuffled.get(0);
        ColorZone second = kind == Kind.ENTER_EITHER && shuffled.size() > 1 ? shuffled.get(1) : null;
        if (kind == Kind.ENTER_EITHER && second == null) {
            kind = Kind.ENTER;
        }
        return new Prompt(kind, first, second);
    }

    /**
     * Places rifts on slots. Higher levels make rifts move to another slot during the round and
     * add one decoy rift; the safe target always exists.
     */
    public static List<Rift> layout(List<Vec3> slots, List<ColorZone> colors, int level, Random random) {
        List<Vec3> shuffled = new ArrayList<>(slots);
        Collections.shuffle(shuffled, random);
        List<Rift> rifts = new ArrayList<>();
        int used = Math.min(colors.size(), shuffled.size());
        boolean decoy = level >= 4 && shuffled.size() > used;
        // the slots a rift can move to; the decoy keeps the last one for itself
        int free = shuffled.size() - used - (decoy ? 1 : 0);
        for (int i = 0; i < used; i++) {
            Vec3 from = shuffled.get(i);
            Vec3 to = from;
            if (level >= 3 && i < free) {
                to = shuffled.get(used + i);
            } else if (level >= 3 && used - free > 1) {
                // no free slot left: the rest swap places in a ring, so no two rifts end on one slot
                to = shuffled.get(free + (i - free + 1) % (used - free));
            }
            rifts.add(new Rift(colors.get(i), from, to));
        }
        if (decoy) {
            rifts.add(new Rift(null, shuffled.get(shuffled.size() - 1), shuffled.get(shuffled.size() - 1)));
        }
        return rifts;
    }

    /**
     * Colour of the rift the position is in, or null. Decoy rifts count as no colour. A rift is
     * drawn as a square glass disc reaching {@code radius} from its centre along each axis, so the
     * check is that square: standing on the glass, corners included, counts as inside.
     */
    public static ColorZone colorAt(Vec3 feet, List<Rift> rifts, double progress, double radius) {
        for (Rift rift : rifts) {
            Vec3 at = rift.positionAt(progress);
            if (MathUtil.onSquareDisc(feet.x(), feet.z(), at.x(), at.z(), radius) && Math.abs(feet.y() - at.y()) <= 2.5) {
                return rift.color();
            }
        }
        return null;
    }
}
