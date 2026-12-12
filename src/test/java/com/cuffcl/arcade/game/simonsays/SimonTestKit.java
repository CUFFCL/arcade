package com.cuffcl.arcade.game.simonsays;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.game.games.simonsays.challenge.ArenaQuery;
import com.cuffcl.arcade.game.games.simonsays.challenge.InputLog;
import com.cuffcl.arcade.game.games.simonsays.challenge.Requirement;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonAction;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonChallenge;
import com.cuffcl.arcade.game.games.simonsays.challenge.Step;
import com.cuffcl.arcade.util.Cuboid;
import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Fake arena, simulated players and log builders for Simon Says tests. */
final class SimonTestKit {

    static final Vec3 START = new Vec3(3.5, 64, 0.5);
    static final Map<ColorZone, Cuboid> ZONES = new EnumMap<>(ColorZone.class);

    static {
        ZONES.put(ColorZone.RED, new Cuboid(5, 63, 5, 9, 63, 9));
        ZONES.put(ColorZone.BLUE, new Cuboid(-9, 63, 5, -5, 63, 9));
        ZONES.put(ColorZone.GREEN, new Cuboid(5, 63, -9, 9, 63, -5));
        ZONES.put(ColorZone.YELLOW, new Cuboid(-9, 63, -9, -5, 63, -5));
    }

    private SimonTestKit() {
    }

    /** Arena: centre at origin, four colour zones, circle radius 4, Simon overhead, marker in the north. */
    static final class FakeArena implements ArenaQuery {
        @Override
        public ColorZone zoneAt(double x, double y, double z) {
            for (Map.Entry<ColorZone, Cuboid> e : ZONES.entrySet()) {
                if (e.getValue().isStandingOn(x, y, z, 0.6)) {
                    return e.getKey();
                }
            }
            return null;
        }

        @Override
        public Vec3 center() {
            return new Vec3(0, 64, 0);
        }

        @Override
        public double centerRadius() {
            return 2.5;
        }

        @Override
        public double edgeRadius() {
            return 12;
        }

        @Override
        public double circleRadius() {
            return 4;
        }

        @Override
        public Vec3 simon() {
            return new Vec3(0, 71, 0);
        }

        @Override
        public Vec3 marker() {
            return new Vec3(0, 64, -12);
        }

        @Override
        public double markerRadius() {
            return 2.5;
        }
    }

    static Vec3 zoneCenter(ColorZone c) {
        Cuboid z = ZONES.get(c);
        return new Vec3(z.center().x(), z.maxY() + 1, z.center().z());
    }

    /** Mutable simulated body. Changes are scheduled at ticks and replayed into samples. */
    static final class Body {
        double x = START.x();
        double y = START.y();
        double z = START.z();
        float yaw;
        float pitch;
        boolean sneaking;
        boolean sprinting;
        int slot;

        Body copy() {
            Body b = new Body();
            b.x = x;
            b.y = y;
            b.z = z;
            b.yaw = yaw;
            b.pitch = pitch;
            b.sneaking = sneaking;
            b.sprinting = sprinting;
            b.slot = slot;
            return b;
        }
    }

    /** Timeline of body changes and input events, rendered into an {@link InputLog}. */
    static final class Script {
        final Body initial;
        final TreeMap<Long, List<Consumer<Body>>> changes = new TreeMap<>();
        final InputLog log = new InputLog();

        Script(Body initial) {
            this.initial = initial;
        }

        Script at(long tick, Consumer<Body> change) {
            changes.computeIfAbsent(tick, k -> new ArrayList<>()).add(change);
            return this;
        }

        Script event(long tick, InputLog.Input input) {
            log.record(input, tick);
            return this;
        }

        InputLog render(long from, long to) {
            Body body = initial.copy();
            for (long t = from; t <= to; t++) {
                for (Consumer<Body> c : changes.getOrDefault(t, List.of())) {
                    c.accept(body);
                }
                log.sample(new InputLog.Sample(t, body.x, body.y, body.z, body.yaw, body.pitch, body.sneaking,
                        body.sprinting, body.slot));
            }
            return log;
        }
    }

    /** Builds the input a player who performs the command perfectly would produce. */
    static InputLog perfect(SimonChallenge c, long open, long deadline, boolean sneakingAtStart, boolean sprintingAtStart) {
        Body start = new Body();
        start.sneaking = sneakingAtStart;
        start.sprinting = sprintingAtStart;
        Script s = new Script(start);
        FakeArena arena = new FakeArena();
        switch (c.requirement()) {
            case Requirement.Single single -> perform(s, single.step(), c, open + 3, arena);
            case Requirement.All all -> {
                for (Step step : all.steps()) {
                    perform(s, step, c, open + 3, arena);
                }
            }
            case Requirement.Sequence seq -> {
                long t = open + 3;
                for (Step step : seq.steps()) {
                    perform(s, step, c, t, arena);
                    t += 4 + 4L * step.count();
                }
            }
            case Requirement.SneakUntilBell bell -> {
                s.event(open + 3, InputLog.Input.SNEAK_PRESS).at(open + 3, b -> b.sneaking = true)
                        .at(open + bell.bellTick() + 2, b -> b.sneaking = false);
            }
            case Requirement.StillUntilCue cue -> {
                // Standing still is the whole task.
            }
            case Requirement.MoveWhileTone tone -> s.at(open + tone.from() + 3, b -> b.x += 2);
            case Requirement.MoveThenFreeze f -> s.at(open + 3, b -> b.x += 2);
            case Requirement.Remember r -> {
                // Nothing to do.
            }
        }
        return s.render(open - 5, deadline);
    }

    static void perform(Script s, Step step, SimonChallenge c, long t, FakeArena arena) {
        SimonAction a = step.action();
        switch (a) {
            case JUMP -> repeat(s, t, step.count(), InputLog.Input.JUMP);
            case SNEAK -> {
                repeat(s, t, step.count(), InputLog.Input.SNEAK_PRESS);
                s.at(t, b -> b.sneaking = true);
            }
            case PUNCH, PUNCH_AIR -> repeat(s, t, step.count(), InputLog.Input.PUNCH);
            case RIGHT_CLICK -> repeat(s, t, step.count(), InputLog.Input.RIGHT_CLICK);
            case SPRINT -> {
                repeat(s, t, step.count(), InputLog.Input.SPRINT_START);
                s.at(t, b -> b.sprinting = true);
            }
            case SWITCH_SLOT -> {
                repeat(s, t, step.count(), InputLog.Input.SLOT_CHANGE);
                s.at(t, b -> b.slot = (b.slot + 1) % 9);
            }
            case SELECT_SLOT -> {
                s.event(t, InputLog.Input.SLOT_CHANGE).at(t, b -> b.slot = step.slot() - 1);
            }
            case RECALL_SLOT -> s.event(t, InputLog.Input.SLOT_CHANGE).at(t, b -> b.slot = c.recallSlot() - 1);
            case LOOK_UP -> s.at(t, b -> b.pitch = -70);
            case LOOK_DOWN -> s.at(t, b -> b.pitch = 70);
            case LOOK_LEFT -> s.at(t, b -> b.yaw -= 90);
            case LOOK_RIGHT -> s.at(t, b -> b.yaw += 90);
            case TURN_AROUND -> s.at(t, b -> b.yaw += 180);
            case FACE_CENTER -> s.at(t, b -> b.yaw = (float) MathUtil.yawTowards(new Vec3(b.x, b.y, b.z), arena.center()));
            case FACE_AWAY -> s.at(t, b -> b.yaw = (float) MathUtil.yawTowards(new Vec3(b.x, b.y, b.z), arena.center()) + 180);
            case LOOK_AT_SIMON -> s.at(t, b -> {
                Vec3 eye = new Vec3(b.x, b.y + 1.62, b.z);
                b.yaw = (float) MathUtil.yawTowards(eye, arena.simon());
                b.pitch = (float) MathUtil.pitchTowards(eye, arena.simon());
            });
            case LOOK_AWAY_SIMON -> s.at(t, b -> {
                b.yaw = (float) MathUtil.yawTowards(new Vec3(b.x, b.y, b.z), arena.simon()) + 180;
                b.pitch = 60;
            });
            case STOP_SNEAKING -> s.at(t, b -> b.sneaking = false);
            case STOP_SPRINTING -> s.at(t, b -> b.sprinting = false);
            case STAND_STILL, FREEZE, STOP_MOVING -> {
                // Do nothing at all.
            }
            case MOVE -> s.at(t, b -> b.x += 2);
            case MOVE_FORWARD, MOVE_BACKWARD, MOVE_LEFT, MOVE_RIGHT -> s.at(t, b -> {
                Vec3 f = MathUtil.yawToDirection(b.yaw);
                Vec3 right = new Vec3(-f.z(), 0, f.x());
                Vec3 dir = switch (a) {
                    case MOVE_FORWARD -> f;
                    case MOVE_BACKWARD -> f.multiply(-1);
                    case MOVE_RIGHT -> right;
                    default -> right.multiply(-1);
                };
                b.x += dir.x() * 2;
                b.z += dir.z() * 2;
            });
            case STAND_ON -> moveTo(s, t, zoneCenter(step.color()));
            case RECALL_COLOR -> moveTo(s, t, zoneCenter(c.recallColor()));
            case STAY_OFF -> {
                // The start position is on no colour.
            }
            case GO_CENTER -> moveTo(s, t, new Vec3(0.3, 64, 0.3));
            case GO_EDGE -> moveTo(s, t, new Vec3(13, 64, 0));
            case ENTER_CIRCLE, INSIDE_RING -> moveTo(s, t, new Vec3(1.5, 64, 0));
            case LEAVE_CIRCLE, OUTSIDE_RING -> moveTo(s, t, new Vec3(6, 64, 0));
            case ENTER_MARKER -> moveTo(s, t, arena.marker());
            case LEAVE_MARKER -> {
                // The start position is outside the marker.
            }
        }
    }

    private static void repeat(Script s, long t, int count, InputLog.Input input) {
        for (int i = 0; i < count; i++) {
            s.event(t + i * 3L, input);
        }
    }

    private static void moveTo(Script s, long t, Vec3 to) {
        s.at(t, b -> {
            b.x = to.x();
            b.y = to.y();
            b.z = to.z();
        });
    }

    /** A player who does absolutely nothing. */
    static InputLog idle(long open, long deadline, boolean sneaking, boolean sprinting) {
        Body body = new Body();
        body.sneaking = sneaking;
        body.sprinting = sprinting;
        return new Script(body).render(open - 5, deadline);
    }
}
