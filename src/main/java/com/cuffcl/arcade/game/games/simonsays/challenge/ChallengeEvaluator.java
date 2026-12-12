package com.cuffcl.arcade.game.games.simonsays.challenge;

import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;
import java.util.List;
import java.util.Locale;

/**
 * Judges one player's inputs against a command. Real commands must be performed; decoys must
 * not be obeyed. Reaction grace and per-player latency compensation are applied by the caller
 * through the window bounds.
 */
public final class ChallengeEvaluator {

    /** Result of evaluating a command for one player. */
    public enum Outcome { PASS, FAIL }

    /** Displacement that counts as having moved. */
    public static final double MOVE_DISTANCE = 1.5;
    /** Allowed horizontal drift while standing still, on top of the slide a player still had. */
    public static final double STILL_TOLERANCE = 0.35;
    /**
     * Vanilla ground friction: with the keys released, horizontal speed is multiplied by this every
     * tick, so a player moving at {@code v} slides {@code v * f / (1 - f)} (about 1.2 v) further.
     */
    static final double GROUND_FRICTION = 0.546;
    /** Fastest speed the slide allowance is ever granted for (a sprint-jump landing). */
    static final double MAX_RESIDUAL_SPEED = 0.45;
    /** Ticks after the grace the check waits at most for a player in the air to land. */
    static final int LANDING_WAIT_TICKS = 15;
    /**
     * Settle time after the reaction grace before stillness is measured: a player who let go of the
     * keys at the end of the grace is still sliding (vanilla friction leaves 3% of the speed after six
     * ticks). Measuring from here means momentum, packet jitter and server corrections from before the
     * stop never count; walking on does (it moves a block every few ticks).
     */
    public static final int SETTLE_TICKS = 6;
    /** Stillness is always measured over at least this many ticks (the settle time shrinks first). */
    static final int MIN_MEASURED_TICKS = 8;
    static final double LOOK_UP_PITCH = -45;
    static final double LOOK_DOWN_PITCH = 45;
    static final double TURN_DEGREES = 60;
    static final double AROUND_DEGREES = 135;
    static final double FACE_DEGREES = 45;
    static final double SIMON_DEGREES = 30;

    private ChallengeEvaluator() {
    }

    /** Consecutive sampled ticks an orientation must be held to count before the deadline. */
    static final int HOLD_TICKS = 4;

    /**
     * @param open       tick the command became readable (window opens)
     * @param deadline   last tick that counts for this player (includes latency compensation)
     * @param stillGrace reaction ticks before stillness is enforced
     */
    public static Outcome evaluate(SimonChallenge c, InputLog log, long open, long deadline, int stillGrace,
                                   ArenaQuery q) {
        return evaluate(c, log, open, open, deadline, stillGrace, q);
    }

    /**
     * @param typedFrom tick the command's words started to appear (and be spoken): a real command's
     *                  inputs count from here, so reacting as the word appears is never thrown away.
     *                  Decoys stay judged from just after {@code open}, the lenient side.
     */
    public static Outcome evaluate(SimonChallenge c, InputLog log, long typedFrom, long open, long deadline,
                                   int stillGrace, ArenaQuery q) {
        if (c.real()) {
            return performed(c, log, Math.min(typedFrom, open), open, deadline, stillGrace, q) ? Outcome.PASS : Outcome.FAIL;
        }
        return obeyedDecoy(c, log, open, deadline, q) ? Outcome.FAIL : Outcome.PASS;
    }

    // ------------------------------------------------------------------ real commands

    static boolean performed(SimonChallenge c, InputLog log, long from, long open, long deadline, int grace,
                             ArenaQuery q) {
        return switch (c.requirement()) {
            case Requirement.Single s -> satisfied(s.step(), c, log, from, open, deadline, grace, q);
            case Requirement.All a -> a.steps().stream().allMatch(st -> satisfied(st, c, log, from, open, deadline, grace, q));
            case Requirement.Sequence seq -> sequenceDone(seq.steps(), c, log, from, deadline, q);
            case Requirement.SneakUntilBell b -> {
                List<InputLog.Sample> window = log.between(open + grace, open + b.bellTick());
                yield !window.isEmpty() && window.stream().allMatch(InputLog.Sample::sneaking);
            }
            case Requirement.StillUntilCue cue -> still(log, open + grace, open + cue.cueTick());
            case Requirement.MoveWhileTone tone -> movedBetween(log, open + tone.from(), open + tone.to())
                    && still(log, open + tone.to() + grace, deadline);
            case Requirement.MoveThenFreeze f -> movedBetween(log, open, deadline - f.freezeTicks())
                    && still(log, deadline - f.freezeTicks() + Math.min(grace, f.freezeTicks() / 2), deadline);
            case Requirement.Remember r -> true;
        };
    }

    /**
     * @param from inputs count from here (the command's words appearing)
     * @param open the window opened (stillness is measured from {@code open + grace})
     */
    static boolean satisfied(Step step, SimonChallenge c, InputLog log, long from, long open, long deadline, int grace,
                             ArenaQuery q) {
        SimonAction a = step.action();
        return switch (a.kind()) {
            case EVENT -> log.count(input(a), from, deadline) >= step.count() || alreadyDoing(a, step, log, from, deadline);
            case STILL -> still(log, open + grace, deadline);
            case DISPLACEMENT -> displaced(a, log, from, deadline);
            case STATE -> {
                InputLog.Sample start = log.at(from);
                InputLog.Sample end = log.at(deadline);
                yield start != null && end != null
                        && (state(step, c, start, end, q) || orientation(a) && held(step, c, log, start, from, deadline, q));
            }
        };
    }

    /**
     * SNEAK and SPRINT ask for a posture, not a key press: a player who already holds it when the
     * command comes (and keeps holding it) has done it.
     */
    private static boolean alreadyDoing(SimonAction a, Step step, InputLog log, long from, long deadline) {
        if (step.count() > 1 || a != SimonAction.SNEAK && a != SimonAction.SPRINT) {
            return false;
        }
        InputLog.Sample end = log.at(deadline);
        return end != null && (a == SimonAction.SNEAK ? end.sneaking() : end.sprinting());
    }

    /** Where the player looks, as opposed to where they stand or what they hold. */
    static boolean orientation(SimonAction a) {
        SimonAction.Channel ch = a.channel();
        return ch == SimonAction.Channel.PITCH || ch == SimonAction.Channel.YAW || ch == SimonAction.Channel.VIEW;
    }

    /**
     * Looking up (or around, or at Simon) for {@link #HOLD_TICKS} sampled ticks is doing it, even if
     * the player looks back before time runs out (to read the screen, say).
     */
    private static boolean held(Step step, SimonChallenge c, InputLog log, InputLog.Sample start, long from, long deadline,
                                ArenaQuery q) {
        int run = 0;
        for (InputLog.Sample s : log.between(from, deadline)) {
            run = state(step, c, start, s, q) ? run + 1 : 0;
            if (run >= HOLD_TICKS) {
                return true;
            }
        }
        return false;
    }

    private static boolean sequenceDone(List<Step> steps, SimonChallenge c, InputLog log, long open, long deadline,
                                        ArenaQuery q) {
        long from = open;
        for (Step step : steps) {
            long done = completion(step, c, log, from, deadline, q);
            if (done < 0) {
                return false;
            }
            from = done + 1;
        }
        return true;
    }

    /** Tick at which a step was first completed at or after {@code from}, or -1. */
    static long completion(Step step, SimonChallenge c, InputLog log, long from, long deadline, ArenaQuery q) {
        SimonAction a = step.action();
        switch (a.kind()) {
            case EVENT -> {
                return log.nth(input(a), from, deadline, step.count());
            }
            case DISPLACEMENT -> {
                InputLog.Sample start = log.at(from);
                if (start == null) {
                    return -1;
                }
                for (InputLog.Sample s : log.between(from, deadline)) {
                    if (displacementOk(a, start, s)) {
                        return s.tick();
                    }
                }
                return -1;
            }
            case STATE -> {
                InputLog.Sample start = log.at(from);
                if (start == null) {
                    return -1;
                }
                for (InputLog.Sample s : log.between(from, deadline)) {
                    if (state(step, c, start, s, q)) {
                        return s.tick();
                    }
                }
                return -1;
            }
            default -> {
                return -1;
            }
        }
    }

    // ------------------------------------------------------------------ decoys

    static boolean obeyedDecoy(SimonChallenge c, InputLog log, long open, long deadline, ArenaQuery q) {
        long from = open + 2;
        return switch (c.requirement()) {
            case Requirement.Single s -> obeyed(s.step(), c, log, from, deadline, q);
            case Requirement.All a -> a.steps().stream().anyMatch(st -> obeyed(st, c, log, from, deadline, q));
            case Requirement.Sequence seq -> seq.steps().stream().anyMatch(st -> obeyed(st, c, log, from, deadline, q));
            case Requirement.SneakUntilBell b -> log.count(InputLog.Input.SNEAK_PRESS, from, deadline) > 0;
            case Requirement.StillUntilCue cue -> false;
            case Requirement.MoveWhileTone tone -> movedBetween(log, open + tone.from(), open + tone.to());
            case Requirement.MoveThenFreeze f -> movedBetween(log, open, deadline);
            case Requirement.Remember r -> false;
        };
    }

    /** Whether the player actively did what a decoy said. Doing nothing never counts. */
    static boolean obeyed(Step step, SimonChallenge c, InputLog log, long from, long deadline, ArenaQuery q) {
        SimonAction a = step.action();
        if (!a.fakeable()) {
            return false;
        }
        return switch (a.kind()) {
            case EVENT -> log.count(input(a), from, deadline) > 0;
            case DISPLACEMENT -> displaced(a, log, from, deadline);
            case STATE -> {
                InputLog.Sample start = log.at(from);
                InputLog.Sample end = log.at(deadline);
                yield start != null && end != null && state(step, c, start, end, q) && !state(step, c, start, start, q);
            }
            case STILL -> false;
        };
    }

    // ------------------------------------------------------------------ why a player failed (QA / debug)

    /**
     * A plain explanation of why {@link #evaluate} failed this player, for QA and debug logs:
     * "FREEZE FAIL moved 0.62, allowed 0.35 ..." or "JUMP FAIL no jump between ...". Never used to judge.
     */
    public static String explain(SimonChallenge c, InputLog log, long typedFrom, long open, long deadline, int grace,
                                 ArenaQuery q) {
        long from = Math.min(typedFrom, open);
        if (!c.real()) {
            List<Step> steps = decoySteps(c);
            for (Step st : steps) {
                if (obeyed(st, c, log, open + 1, deadline, q)) {
                    return "FAKE OBEYED: \"" + (c.prefix().isEmpty() ? "(no prefix)" : c.prefix())
                            + "\" is not SIMON SAYS, and you did " + st.text();
                }
            }
            return "FAKE OBEYED: \"" + c.prefix() + "\" is not SIMON SAYS (" + c.command() + ")";
        }
        return switch (c.requirement()) {
            case Requirement.Single s -> stepReason(s.step(), c, log, from, open, deadline, grace, q);
            case Requirement.All a -> {
                StringBuilder out = new StringBuilder();
                for (Step st : a.steps()) {
                    if (!satisfied(st, c, log, from, open, deadline, grace, q)) {
                        out.append(out.length() == 0 ? "" : " + ").append(stepReason(st, c, log, from, open, deadline, grace, q));
                    }
                }
                yield out.length() == 0 ? c.command() + " FAIL" : out.toString();
            }
            case Requirement.Sequence seq -> "SEQUENCE FAIL: " + c.command() + " was not done in that order in time";
            case Requirement.SneakUntilBell b -> "SNEAK UNTIL THE BELL FAIL: not sneaking the whole time before the bell";
            case Requirement.StillUntilCue cue -> freezeReason("DO NOT MOVE UNTIL GREEN", log, open + grace, open + cue.cueTick());
            case Requirement.MoveWhileTone tone -> movedBetween(log, open + tone.from(), open + tone.to())
                    ? freezeReason("STOP WHEN THE SOUND STOPS", log, open + tone.to() + grace, deadline)
                    : "MOVE WHILE THE SOUND PLAYS FAIL: did not move " + MOVE_DISTANCE + " blocks while it played";
            case Requirement.MoveThenFreeze f -> movedBetween(log, open, deadline - f.freezeTicks())
                    ? freezeReason("MOVE THEN FREEZE", log, deadline - f.freezeTicks() + Math.min(grace, f.freezeTicks() / 2), deadline)
                    : "MOVE THEN FREEZE FAIL: did not move " + MOVE_DISTANCE + " blocks before the freeze";
            case Requirement.Remember r -> "REMEMBER";
        };
    }

    private static List<Step> decoySteps(SimonChallenge c) {
        return switch (c.requirement()) {
            case Requirement.Single s -> List.of(s.step());
            case Requirement.All a -> a.steps();
            case Requirement.Sequence seq -> seq.steps();
            default -> List.of();
        };
    }

    private static String stepReason(Step step, SimonChallenge c, InputLog log, long from, long open, long deadline,
                                     int grace, ArenaQuery q) {
        SimonAction a = step.action();
        String name = step.text();
        return switch (a.kind()) {
            case EVENT -> {
                int got = log.count(input(a), from, deadline);
                String what = switch (a) {
                    case JUMP -> "no valid jump (upward take-off) detected";
                    case SNEAK -> "no sneak press detected";
                    case SPRINT -> "no sprint start detected";
                    case PUNCH, PUNCH_AIR -> "no punch (left click) detected";
                    case RIGHT_CLICK -> "no right click detected";
                    case SWITCH_SLOT -> "no hotbar slot change detected";
                    default -> "not detected";
                };
                yield name + " FAIL: " + (got > 0 ? got + " of " + step.count() + " needed" : what)
                        + " during the response window (" + (deadline - from) + " ticks)";
            }
            case STILL -> freezeReason(name, log, open + grace, deadline);
            case DISPLACEMENT -> {
                InputLog.Sample start = log.at(from);
                double best = 0;
                if (start != null) {
                    for (InputLog.Sample s : log.between(from, deadline)) {
                        best = Math.max(best, Math.hypot(s.x() - start.x(), s.z() - start.z()));
                    }
                }
                yield String.format(Locale.ROOT, "%s FAIL: moved %.2f blocks%s (needed %.1f)", name, best,
                        a == SimonAction.MOVE ? "" : " in total, not far enough that way", MOVE_DISTANCE);
            }
            case STATE -> {
                InputLog.Sample end = log.at(deadline);
                if (end == null) {
                    yield name + " FAIL: no position at the deadline";
                }
                String at = switch (a.channel()) {
                    case PITCH -> String.format(Locale.ROOT, "pitch %.0f at the deadline", end.pitch());
                    case YAW, VIEW -> String.format(Locale.ROOT, "yaw %.0f, pitch %.0f at the deadline",
                            end.yaw(), end.pitch());
                    case POSITION -> String.format(Locale.ROOT, "at %.1f %.1f %.1f (zone %s) at the deadline",
                            end.x(), end.y(), end.z(), q.zoneAt(end.x(), end.y(), end.z()));
                    case SLOT -> "slot " + (end.slot() + 1) + " at the deadline";
                    case POSTURE -> "sneaking " + end.sneaking() + " at the deadline";
                    case SPRINT -> "sprinting " + end.sprinting() + " at the deadline";
                    default -> "not done by the deadline";
                };
                yield name + " FAIL: " + at;
            }
        };
    }

    private static String freezeReason(String name, InputLog log, long from, long to) {
        StillCheck s = stillCheck(log, from, to);
        return String.format(Locale.ROOT,
                "%s FAIL: moved %.2f, allowed %.2f (%.2f + slide of %.3f b/t), jumps %d, measured from tick +%d"
                        + " (reaction grace and %d settle ticks before it)",
                name.toUpperCase(Locale.ROOT), s.drift(), s.allowed(), STILL_TOLERANCE, s.residualSpeed(),
                s.jumps(), s.anchorTick() - from, SETTLE_TICKS);
    }

    // ------------------------------------------------------------------ primitives

    static InputLog.Input input(SimonAction a) {
        return switch (a) {
            case JUMP -> InputLog.Input.JUMP;
            case SNEAK -> InputLog.Input.SNEAK_PRESS;
            case PUNCH, PUNCH_AIR -> InputLog.Input.PUNCH;
            case RIGHT_CLICK -> InputLog.Input.RIGHT_CLICK;
            case SPRINT -> InputLog.Input.SPRINT_START;
            case SWITCH_SLOT -> InputLog.Input.SLOT_CHANGE;
            default -> throw new IllegalArgumentException(a + " is not an event action");
        };
    }

    /** What a stillness check measured (logged as SIMON FREEZE PASS / FAIL). */
    public record StillCheck(boolean ok, double drift, double allowed, double residualSpeed, int jumps, long anchorTick) { }

    /** No horizontal drift beyond the tolerance and no jumps between {@code from} and {@code to}. */
    static boolean still(InputLog log, long from, long to) {
        return stillCheck(log, from, to).ok();
    }

    /**
     * Stillness means no deliberate movement of the feet; head rotation never counts. Measured from
     * the first moment after the grace and {@link #SETTLE_TICKS} the player is on the ground (a jump
     * made before the command may land first). The speed they still had then may slide out as vanilla friction allows: that
     * is momentum, not movement. Anything beyond that slide plus {@link #STILL_TOLERANCE}, or a jump
     * inside the window, fails.
     */
    public static StillCheck stillCheck(InputLog log, long graceEnd, long to) {
        if (to < graceEnd) {
            return new StillCheck(true, 0, STILL_TOLERANCE, 0, 0, graceEnd);
        }
        // 1. the landing: a player who stopped mid-jump (a sprint-jump at high ping lands well after the
        //    grace) comes down first; the first sample from the end of the grace whose height did not change
        long landed = Math.min(to, graceEnd + LANDING_WAIT_TICKS);
        for (InputLog.Sample s : log.between(graceEnd, Math.min(to, graceEnd + LANDING_WAIT_TICKS))) {
            // on the ground: the height has not changed for two ticks in a row (one late packet repeats a
            // position in mid-air; two in a row do not happen in a jump)
            InputLog.Sample before = log.at(s.tick() - 1);
            InputLog.Sample before2 = log.at(s.tick() - 2);
            if (before == null || before == s || before2 == null
                    || Math.abs(s.y() - before.y()) < 1.0E-3 && Math.abs(before.y() - before2.y()) < 1.0E-3) {
                landed = s.tick();
                break;
            }
        }
        // 2. the settle from the landing: the slide of the landing (or of the stop) dies out before anything
        //    is measured, so momentum, packet jitter and corrections from before the stop never count
        long settle = Math.min(SETTLE_TICKS, Math.max(0, to - landed - MIN_MEASURED_TICKS));
        long from = landed + settle;
        List<InputLog.Sample> window = log.between(from, to);
        if (window.isEmpty()) {
            return new StillCheck(true, 0, STILL_TOLERANCE, 0, 0, from);
        }
        InputLog.Sample anchor = window.get(0);
        InputLog.Sample previous = log.at(from - 1);
        double residual = 0;
        if (previous != null && previous != anchor && anchor.tick() > previous.tick()) {
            double dx = anchor.x() - previous.x();
            double dz = anchor.z() - previous.z();
            residual = Math.min(MAX_RESIDUAL_SPEED, Math.sqrt(dx * dx + dz * dz) / (anchor.tick() - previous.tick()));
        }
        double allowed = STILL_TOLERANCE + residual * GROUND_FRICTION / (1 - GROUND_FRICTION);
        double drift = 0;
        for (InputLog.Sample s : window) {
            if (s.tick() < anchor.tick()) {
                continue;
            }
            double dx = s.x() - anchor.x();
            double dz = s.z() - anchor.z();
            drift = Math.max(drift, Math.sqrt(dx * dx + dz * dz));
        }
        int jumps = log.count(InputLog.Input.JUMP, from, to);
        return new StillCheck(drift <= allowed && jumps == 0, drift, allowed, residual, jumps, anchor.tick());
    }

    static boolean movedBetween(InputLog log, long from, long to) {
        InputLog.Sample start = log.at(from);
        if (start == null) {
            return false;
        }
        for (InputLog.Sample s : log.between(from, to)) {
            double dx = s.x() - start.x();
            double dz = s.z() - start.z();
            if (dx * dx + dz * dz >= MOVE_DISTANCE * MOVE_DISTANCE) {
                return true;
            }
        }
        return false;
    }

    static boolean displaced(SimonAction a, InputLog log, long from, long deadline) {
        InputLog.Sample start = log.at(from);
        if (start == null) {
            return false;
        }
        if (a == SimonAction.MOVE) {
            return movedBetween(log, from, deadline);
        }
        // Directional moves count as soon as the player got far enough that way at any point,
        // so "back then forward" style inputs are still recognised.
        for (InputLog.Sample s : log.between(from, deadline)) {
            if (displacementOk(a, start, s)) {
                return true;
            }
        }
        return false;
    }

    static boolean displacementOk(SimonAction a, InputLog.Sample start, InputLog.Sample end) {
        double dx = end.x() - start.x();
        double dz = end.z() - start.z();
        if (a == SimonAction.MOVE) {
            return dx * dx + dz * dz >= MOVE_DISTANCE * MOVE_DISTANCE;
        }
        // Directions are judged against the facing at the start of the window and the current
        // facing, so "TURN AROUND AND MOVE LEFT" works however the player interprets it.
        return directional(a, dx, dz, start.yaw()) || directional(a, dx, dz, end.yaw());
    }

    private static boolean directional(SimonAction a, double dx, double dz, float yaw) {
        Vec3 forward = MathUtil.yawToDirection(yaw);
        double along = dx * forward.x() + dz * forward.z();
        // The player's right-hand side is (-forward.z, forward.x) in Minecraft's coordinate system.
        double right = dx * -forward.z() + dz * forward.x();
        return switch (a) {
            case MOVE_FORWARD -> along >= MOVE_DISTANCE;
            case MOVE_BACKWARD -> along <= -MOVE_DISTANCE;
            case MOVE_RIGHT -> right >= MOVE_DISTANCE;
            case MOVE_LEFT -> right <= -MOVE_DISTANCE;
            default -> false;
        };
    }

    /** Whether the state requested by the step holds at {@code end} (start is the window start). */
    static boolean state(Step step, SimonChallenge c, InputLog.Sample start, InputLog.Sample end, ArenaQuery q) {
        Vec3 pos = new Vec3(end.x(), end.y(), end.z());
        double centerDistance = Math.sqrt(pos.horizontalDistanceSquared(q.center()));
        double yawDelta = MathUtil.wrapDegrees(end.yaw() - start.yaw());
        return switch (step.action()) {
            case LOOK_UP -> end.pitch() <= LOOK_UP_PITCH;
            case LOOK_DOWN -> end.pitch() >= LOOK_DOWN_PITCH;
            case LOOK_RIGHT -> yawDelta >= TURN_DEGREES;
            case LOOK_LEFT -> yawDelta <= -TURN_DEGREES;
            case TURN_AROUND -> Math.abs(yawDelta) >= AROUND_DEGREES;
            case FACE_CENTER -> centerDistance < 1.5 || facingAngle(end, q.center()) <= FACE_DEGREES;
            case FACE_AWAY -> centerDistance >= 1.5 && facingAngle(end, q.center()) >= 180 - FACE_DEGREES;
            case LOOK_AT_SIMON -> viewAngle(end, q.simon()) <= SIMON_DEGREES;
            case LOOK_AWAY_SIMON -> viewAngle(end, q.simon()) >= 90;
            case STOP_SNEAKING -> !end.sneaking();
            case STOP_SPRINTING -> !end.sprinting();
            case SELECT_SLOT -> end.slot() == step.slot() - 1;
            case RECALL_SLOT -> c.recallSlot() > 0 && end.slot() == c.recallSlot() - 1;
            case STAND_ON -> q.zoneAt(end.x(), end.y(), end.z()) == step.color();
            case STAY_OFF -> q.zoneAt(end.x(), end.y(), end.z()) != step.color();
            case RECALL_COLOR -> c.recallColor() != null && q.zoneAt(end.x(), end.y(), end.z()) == c.recallColor();
            case GO_CENTER -> centerDistance <= q.centerRadius();
            case GO_EDGE -> centerDistance >= q.edgeRadius();
            case ENTER_CIRCLE, INSIDE_RING -> !Double.isNaN(q.circleRadius()) && centerDistance <= q.circleRadius();
            case LEAVE_CIRCLE, OUTSIDE_RING -> !Double.isNaN(q.circleRadius()) && centerDistance > q.circleRadius() + 0.3;
            // the marker is drawn as a square glass disc; judge that square
            case ENTER_MARKER -> q.marker() != null
                    && MathUtil.onSquareDisc(pos.x(), pos.z(), q.marker().x(), q.marker().z(), q.markerRadius());
            case LEAVE_MARKER -> q.marker() == null
                    || !MathUtil.onSquareDisc(pos.x(), pos.z(), q.marker().x(), q.marker().z(), q.markerRadius());
            default -> false;
        };
    }

    /** Horizontal angle in degrees between the player's facing and the direction to a point. */
    static double facingAngle(InputLog.Sample s, Vec3 target) {
        Vec3 facing = MathUtil.yawToDirection(s.yaw());
        Vec3 to = new Vec3(target.x() - s.x(), 0, target.z() - s.z()).normalize();
        return Math.toDegrees(Math.acos(MathUtil.clamp(facing.dot(to), -1, 1)));
    }

    /** 3D angle in degrees between the look vector and the direction to a point. */
    static double viewAngle(InputLog.Sample s, Vec3 target) {
        double yaw = Math.toRadians(s.yaw());
        double pitch = Math.toRadians(s.pitch());
        Vec3 look = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        Vec3 to = new Vec3(target.x() - s.x(), target.y() - (s.y() + 1.62), target.z() - s.z()).normalize();
        return Math.toDegrees(Math.acos(MathUtil.clamp(look.dot(to), -1, 1)));
    }
}
