package com.cuffcl.arcade.game.games.balley;

import com.cuffcl.arcade.util.MathUtil;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.ToIntFunction;

/**
 * Server-authoritative Balley simulation. Pure: no server objects, so every rule can be tested without a world.
 *
 * <p>A ball always chases one player, its target, at a fixed height and a constant speed. Each tick it turns
 * towards the target by at most its turn rate, which grows the longer the same chase lasts: a player cannot
 * escape by running in circles, only by hitting the ball back. Blocks play no part at all: the ball flies
 * through walls and is never stopped, turned or relaunched by them.
 *
 * <p>Only the target interacts with the ball. When it reaches them it stays on them for a short, ping-capped
 * grace in which they can still hit it; otherwise it blows up. A hit speeds the ball up, sends it off along the
 * hitter's horizontal aim and sets it chasing the player nearest that aim. A new target cannot be hit for
 * {@link BalleyTuning#reactionTicks()} ticks, so nobody is caught without a chance to react. A ball whose target
 * leaves or is eliminated another way picks a new target at once and keeps flying; a ball that blew someone up
 * is replaced by a fresh one from the middle at the base speed.
 */
public final class BalleyField {

    /** Something that happened during a tick or a swing. */
    public record Event(Type type, int ballId, UUID player, Vec3 at) {
        public enum Type {
            /** A fresh ball appeared in the middle. */
            SPAWNED,
            /** A ball started chasing {@code player}. */
            TARGETED,
            /** {@code player} hit the ball back. */
            DEFLECTED,
            /** {@code player} swung too early or facing away, and is briefly locked out. */
            WHIFF,
            /** The ball blew {@code player} up. */
            BOOM,
            /** A ball that got too far from the arena (its target out of reach) was brought back to the middle. */
            RETURNED
        }
    }

    /** Mutable state of one ball. */
    public static final class Ball {
        private final int id;
        private final int sequence;
        private Vec3 position;
        /** Unit horizontal direction of flight, or {@code null} before its first move. */
        private Vec3 heading;
        private double speed;
        private UUID target;
        private long chaseStart;
        private UUID lastDeflector;
        private int deflections;
        private long graceUntil = -1;
        private long stallUntil;
        private boolean active;
        private long respawnAt;

        Ball(int id, int sequence, Vec3 position, double speed) {
            this.id = id;
            this.sequence = sequence;
            this.position = position;
            this.speed = speed;
        }

        public int id() {
            return id;
        }

        /** Which ball this is in its slot: every ball that replaces a blown-up one counts up. */
        public int sequence() {
            return sequence;
        }

        public Vec3 position() {
            return position;
        }

        /** Unit horizontal direction of flight, or {@code null} before the ball first moved. */
        public Vec3 heading() {
            return heading;
        }

        /** Velocity in blocks per tick, or {@code null} before the ball first moved. */
        public Vec3 velocity() {
            return heading == null ? null : heading.multiply(speed);
        }

        public double speed() {
            return speed;
        }

        public UUID target() {
            return target;
        }

        public UUID lastDeflector() {
            return lastDeflector;
        }

        public int deflections() {
            return deflections;
        }

        public boolean active() {
            return active;
        }

        public boolean inGrace() {
            return graceUntil >= 0;
        }

        /** Ticks the current chase has lasted. */
        public long chaseTicks(long now) {
            return Math.max(0, now - chaseStart);
        }
    }

    /** Half the width of the drawn ball. */
    public static final double BALL_RADIUS = 0.45;
    /** How far apart, in height, a player's chest and the ball can be and still touch. */
    public static final double VERTICAL_REACH = 1.35;
    /** Clear of the ball by this much past the impact distance when the grace ends: the player got away. */
    public static final double ESCAPE_MARGIN = 0.3;
    /** Longest step checked at once, so a fast ball cannot pass through its target between ticks. */
    static final double SUB_STEP = 0.25;
    /** The sharpest a ball ever turns in one tick. */
    static final double MAX_TURN = Math.PI;
    /** Turn rate multiplier in overtime. */
    static final double OVERTIME_TURN = 1.25;
    /** Ticks a ball waits in the middle after being brought back. */
    static final int RETURN_PAUSE_TICKS = 10;

    private final BalleyTuning tuning;
    private final Random random;
    private final Vec3 spawn;
    private final double maxDistance;
    private final List<Ball> balls = new ArrayList<>();
    private final Map<UUID, Long> whiffLockUntil = new HashMap<>();
    private final Map<UUID, Integer> timesTargeted = new HashMap<>();
    private boolean overtime;

    /**
     * @param spawn       where new balls appear; its height is the flight height of every ball
     * @param maxDistance a ball further than this from {@code spawn} is brought back to it
     */
    public BalleyField(BalleyTuning tuning, Random random, Vec3 spawn, double maxDistance) {
        this.tuning = tuning;
        this.random = random;
        this.spawn = spawn;
        this.maxDistance = maxDistance;
    }

    public List<Ball> balls() {
        return Collections.unmodifiableList(balls);
    }

    public boolean overtime() {
        return overtime;
    }

    public void setOvertime(boolean value) {
        if (value && !overtime) {
            for (Ball b : balls) {
                b.speed = Math.min(maxSpeed(true), b.speed * tuning.overtimeSpeedMultiplier());
            }
        }
        overtime = value;
    }

    double maxSpeed(boolean ot) {
        return ot ? tuning.maxSpeed() * tuning.overtimeSpeedMultiplier() : tuning.maxSpeed();
    }

    double baseSpeed() {
        return overtime ? tuning.baseSpeed() * tuning.overtimeSpeedMultiplier() : tuning.baseSpeed();
    }

    /** Adds a ball that appears in the middle on the next tick. */
    public Ball addBall(long now) {
        Ball ball = new Ball(balls.size(), 0, spawn, baseSpeed());
        ball.respawnAt = now;
        balls.add(ball);
        return ball;
    }

    /** Distance at which the target may hit the ball back; it grows with speed so it is never impossible. */
    public double windowDistance(double speed) {
        return Math.max(tuning.windowMinDistance(), speed * tuning.windowTicks());
    }

    public static double nextSpeed(double speed, double increase, double max) {
        return Math.min(max, speed * (1 + increase));
    }

    /** The direction a hit sends the ball: the view's horizontal direction. The pitch plays no part. */
    public static Vec3 launchDirection(Vec3 look) {
        double horizontal = Math.sqrt(look.x() * look.x() + look.z() * look.z());
        if (horizontal < 1.0E-6) {
            return new Vec3(1, 0, 0);
        }
        return new Vec3(look.x() / horizontal, 0, look.z() / horizontal);
    }

    /** How sharply the ball may turn this tick: the turn rate, sharper the longer the chase lasts. */
    double turnRate(Ball ball, long now) {
        double rate = tuning.turnRate() + tuning.turnRateRamp() * ball.chaseTicks(now) / 20.0;
        return Math.min(MAX_TURN, overtime ? rate * OVERTIME_TURN : rate);
    }

    /** {@code heading} turned towards {@code desired} by at most {@code maxAngle} radians, in the horizontal plane. */
    static Vec3 steer(Vec3 heading, Vec3 desired, double maxAngle) {
        double from = Math.atan2(heading.z(), heading.x());
        double to = Math.atan2(desired.z(), desired.x());
        double turn = MathUtil.wrapRadians(to - from);
        double angle = from + Math.max(-maxAngle, Math.min(maxAngle, turn));
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }

    private static double flatDistance(Vec3 a, Vec3 b) {
        return Math.sqrt(a.horizontalDistanceSquared(b));
    }

    // ------------------------------------------------------------------ targets

    private Set<UUID> busyTargets(Ball except) {
        Set<UUID> busy = new HashSet<>();
        for (Ball b : balls) {
            if (b != except && b.active && b.target != null) {
                busy.add(b.target);
            }
        }
        return busy;
    }

    /**
     * A fair pick among the candidates: not {@code exclude} unless nobody else is left, not a player another ball
     * is already after unless everyone is, and among those the players chased least so far.
     */
    UUID chooseTarget(List<UUID> candidates, UUID exclude, Set<UUID> busy) {
        List<UUID> pool = new ArrayList<>();
        for (UUID id : candidates) {
            if (!id.equals(exclude) && !busy.contains(id)) {
                pool.add(id);
            }
        }
        if (pool.isEmpty()) {
            for (UUID id : candidates) {
                if (!busy.contains(id)) {
                    pool.add(id);
                }
            }
        }
        if (pool.isEmpty()) {
            pool.addAll(candidates);
        }
        if (pool.isEmpty()) {
            return null;
        }
        int least = Integer.MAX_VALUE;
        for (UUID id : pool) {
            least = Math.min(least, timesTargeted.getOrDefault(id, 0));
        }
        List<UUID> fair = new ArrayList<>();
        for (UUID id : pool) {
            if (timesTargeted.getOrDefault(id, 0) <= least + 1) {
                fair.add(id);
            }
        }
        return fair.get(random.nextInt(fair.size()));
    }

    /** The player, other than the hitter, whose direction from the ball is closest to the aim; free players first. */
    UUID nearestToAim(Ball ball, Vec3 aim, UUID hitter, Map<UUID, Vec3> positions) {
        Set<UUID> busy = busyTargets(ball);
        UUID best = null;
        double bestScore = Double.MAX_VALUE;
        for (Map.Entry<UUID, Vec3> e : positions.entrySet()) {
            if (e.getKey().equals(hitter)) {
                continue;
            }
            Vec3 to = new Vec3(e.getValue().x() - ball.position.x(), 0, e.getValue().z() - ball.position.z());
            double angle = to.lengthSquared() < 1.0E-9 ? 0 : Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(aim))));
            double score = angle + (busy.contains(e.getKey()) ? 10 : 0);
            if (score < bestScore) {
                bestScore = score;
                best = e.getKey();
            }
        }
        return best;
    }

    private void chase(Ball ball, UUID target, long now, List<Event> events) {
        ball.target = target;
        ball.chaseStart = now;
        ball.graceUntil = -1;
        if (target != null) {
            timesTargeted.merge(target, 1, Integer::sum);
            events.add(new Event(Event.Type.TARGETED, ball.id, target, ball.position));
        }
    }

    // ------------------------------------------------------------------ tick

    /**
     * Advances every ball one tick.
     *
     * @param targets    current chest positions of the players still in the match
     * @param graceTicks ping-based grace for a player; capped by {@link BalleyTuning#maxGraceTicks()}
     */
    public List<Event> tick(long now, Map<UUID, Vec3> targets, ToIntFunction<UUID> graceTicks) {
        List<Event> events = new ArrayList<>();
        List<UUID> alive = new ArrayList<>(targets.keySet());
        for (int slot = 0; slot < balls.size(); slot++) {
            Ball ball = balls.get(slot);
            if (!ball.active) {
                if (now >= ball.respawnAt && !alive.isEmpty()) {
                    // a fresh object for every new ball: nothing of the one that blew up carries over
                    Ball fresh = new Ball(ball.id, ball.sequence + 1, spawn, baseSpeed());
                    fresh.active = true;
                    fresh.stallUntil = now + 2;
                    balls.set(slot, fresh);
                    events.add(new Event(Event.Type.SPAWNED, fresh.id, null, fresh.position));
                    chase(fresh, chooseTarget(alive, null, busyTargets(fresh)), now, events);
                }
                continue;
            }
            if (ball.target != null && !alive.contains(ball.target)) {
                // the target left or was eliminated another way: the ball goes after someone else at once
                chase(ball, chooseTarget(alive, null, busyTargets(ball)), now, events);
            } else if (ball.target == null && !alive.isEmpty()) {
                chase(ball, chooseTarget(alive, ball.lastDeflector, busyTargets(ball)), now, events);
            }
            if (ball.target == null) {
                continue;
            }
            if (ball.graceUntil >= 0) {
                if (now < ball.graceUntil) {
                    continue;
                }
                UUID victim = ball.target;
                if (resolveGrace(ball, now, targets.get(victim), events)) {
                    // out of the match from now on: no other ball may pick them during the rest of this tick
                    alive.remove(victim);
                    continue;
                }
            }
            if (now < ball.stallUntil) {
                continue;
            }
            fly(ball, now, targets.get(ball.target), graceTicks);
            if (flatDistance(ball.position, spawn) > maxDistance) {
                events.add(new Event(Event.Type.RETURNED, ball.id, ball.target, ball.position));
                ball.position = spawn;
                ball.heading = null;
                ball.stallUntil = now + RETURN_PAUSE_TICKS;
            }
        }
        return events;
    }

    /** One tick of flight: turn towards the target, then move in small steps, checking for the target. */
    private void fly(Ball ball, long now, Vec3 at, ToIntFunction<UUID> graceTicks) {
        Vec3 toTarget = new Vec3(at.x() - ball.position.x(), 0, at.z() - ball.position.z());
        if (toTarget.lengthSquared() > 1.0E-9) {
            Vec3 desired = toTarget.normalize();
            ball.heading = ball.heading == null ? desired : steer(ball.heading, desired, turnRate(ball, now));
        } else if (ball.heading == null) {
            ball.heading = new Vec3(1, 0, 0);
        }
        boolean armed = ball.chaseTicks(now) >= tuning.reactionTicks();
        int steps = Math.max(1, (int) Math.ceil(ball.speed / SUB_STEP));
        Vec3 step = ball.heading.multiply(ball.speed / steps);
        for (int i = 0; i < steps; i++) {
            ball.position = ball.position.add(step);
            if (armed && touches(ball, at)) {
                ball.graceUntil = now + Math.min(tuning.maxGraceTicks(), Math.max(1, graceTicks.applyAsInt(ball.target)));
                return;
            }
        }
    }

    private boolean touches(Ball ball, Vec3 at) {
        return Math.abs(at.y() - ball.position.y()) <= VERTICAL_REACH && flatDistance(ball.position, at) <= tuning.impactDistance();
    }

    /** The grace ran out: a target still on the ball is blown up; one who got clear is chased on. True on a blast. */
    private boolean resolveGrace(Ball ball, long now, Vec3 at, List<Event> events) {
        ball.graceUntil = -1;
        boolean stillThere = at != null && Math.abs(at.y() - ball.position.y()) <= VERTICAL_REACH
                && flatDistance(ball.position, at) <= tuning.impactDistance() + ESCAPE_MARGIN;
        if (!stillThere) {
            return false;
        }
        events.add(new Event(Event.Type.BOOM, ball.id, ball.target, ball.position));
        ball.active = false;
        ball.respawnAt = now + tuning.respawnDelayTicks();
        ball.target = null;
        return true;
    }

    // ------------------------------------------------------------------ swings

    /**
     * Handles a swing. Only the player a ball is chasing can hit it. Returns DEFLECTED when they hit it, WHIFF
     * when it was out of reach or behind them (which briefly locks out further swings), or {@code null} when the
     * swing played no part.
     *
     * @param positions chest positions of the players still in the match, to pick who the ball chases next
     */
    public Event swing(UUID player, Vec3 eye, Vec3 look, long now, Map<UUID, Vec3> positions) {
        Ball ball = chasing(player, eye);
        if (ball == null || now < whiffLockUntil.getOrDefault(player, 0L)) {
            return null;
        }
        double distance = Math.sqrt(ball.position.distanceSquared(eye));
        boolean inWindow = ball.graceUntil >= 0 || distance <= windowDistance(ball.speed);
        Vec3 toBall = new Vec3(ball.position.x() - eye.x(), 0, ball.position.z() - eye.z());
        boolean facing = toBall.lengthSquared() < 1.0E-9 || launchDirection(look).dot(toBall.normalize()) > -0.2;
        if (!inWindow || !facing) {
            whiffLockUntil.put(player, now + tuning.whiffLockoutTicks());
            return new Event(Event.Type.WHIFF, ball.id, player, ball.position);
        }
        Vec3 aim = launchDirection(look);
        ball.deflections++;
        ball.lastDeflector = player;
        ball.speed = nextSpeed(ball.speed, tuning.speedIncrease(), maxSpeed(overtime));
        ball.heading = aim;
        // one tick of hit-stop for the punch, then it leaves along the aim and turns after its new target. The
        // caller announces the new target from the DEFLECTED event, so the chase's own event is not returned.
        ball.stallUntil = now + 1;
        chase(ball, nearestToAim(ball, aim, player, positions), now + 1, new ArrayList<>());
        return new Event(Event.Type.DEFLECTED, ball.id, player, ball.position);
    }

    /** The ball chasing this player, the one on them or else the nearest, or {@code null}. */
    private Ball chasing(UUID player, Vec3 eye) {
        Ball best = null;
        double bestRank = Double.MAX_VALUE;
        for (Ball ball : balls) {
            if (!ball.active || !player.equals(ball.target)) {
                continue;
            }
            double rank = ball.graceUntil >= 0 ? -1 : ball.position.distanceSquared(eye);
            if (rank < bestRank) {
                best = ball;
                bestRank = rank;
            }
        }
        return best;
    }

    /** Forgets a player who left or was eliminated; a ball chasing them picks someone else on its next tick. */
    public void forget(UUID player) {
        whiffLockUntil.remove(player);
        for (Ball ball : balls) {
            if (player.equals(ball.target)) {
                ball.target = null;
                ball.graceUntil = -1;
            }
            if (player.equals(ball.lastDeflector)) {
                ball.lastDeflector = null;
            }
        }
    }

    public int activeBalls() {
        int n = 0;
        for (Ball b : balls) {
            if (b.active) {
                n++;
            }
        }
        return n;
    }
}
