package com.cuffcl.arcade.game.balley;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.game.games.balley.BalleyField;
import com.cuffcl.arcade.game.games.balley.BalleyTuning;
import com.cuffcl.arcade.util.Vec3;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Balley's ball: it chases one player through everything, until that player hits it back, is blown up or leaves.
 * Running cannot escape it; hitting it back always can.
 */
class BalleyFieldTest {

    private static final double HEIGHT = 1.1;
    private static final double SPRINT = 0.28;
    private final BalleyTuning t = BalleyTuning.defaults();
    private long tick;

    private BalleyField field(long seed) {
        BalleyField f = new BalleyField(t, new Random(seed), new Vec3(0, HEIGHT, 0), 60);
        f.addBall(0);
        return f;
    }

    private static Map<UUID, Vec3> ring(int n, double radius) {
        Map<UUID, Vec3> out = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            out.put(UUID.randomUUID(), new Vec3(Math.cos(a) * radius, HEIGHT, Math.sin(a) * radius));
        }
        return out;
    }

    private List<BalleyField.Event> step(BalleyField f, Map<UUID, Vec3> players) {
        return f.tick(tick++, players, id -> 1);
    }

    private static boolean has(List<BalleyField.Event> events, BalleyField.Event.Type type) {
        return events.stream().anyMatch(e -> e.type() == type);
    }

    /** Runs until the ball is within its target's reach; returns the target. */
    private UUID untilInReach(BalleyField f, Map<UUID, Vec3> players) {
        for (int guard = 0; guard < 600; guard++) {
            BalleyField.Ball ball = f.balls().get(0);
            if (ball.active() && ball.target() != null && ball.velocity() != null
                    && Math.sqrt(ball.position().distanceSquared(players.get(ball.target()))) <= f.windowDistance(ball.speed())) {
                return ball.target();
            }
            step(f, players);
        }
        throw new AssertionError("the ball never reached its target");
    }

    private BalleyField.Event hit(BalleyField f, UUID player, Vec3 aim, Map<UUID, Vec3> players) {
        return f.swing(player, players.get(player), aim, tick, players);
    }

    private static Vec3 flat(Vec3 v) {
        return new Vec3(v.x(), 0, v.z());
    }

    private static double angle(Vec3 a, Vec3 b) {
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, flat(a).normalize().dot(flat(b).normalize())))));
    }

    // ------------------------------------------------------------------ chasing

    @Test
    void aNewBallChasesOneOfThePlayersInTheMatch() {
        for (long seed = 0; seed < 20; seed++) {
            tick = 0;
            BalleyField f = field(seed);
            Map<UUID, Vec3> players = ring(5, 10);
            List<BalleyField.Event> first = step(f, players);
            assertTrue(has(first, BalleyField.Event.Type.SPAWNED));
            BalleyField.Ball ball = f.balls().get(0);
            assertTrue(players.containsKey(ball.target()), "chases a player in the match");
            assertEquals(t.baseSpeed(), ball.speed(), 1.0E-12);
            assertEquals(new Vec3(0, HEIGHT, 0), ball.position());
        }
    }

    @Test
    void theChaseLastsUntilAHitABlastOrALeave() {
        BalleyField f = field(1);
        Map<UUID, Vec3> players = ring(4, 12);
        step(f, players);
        BalleyField.Ball ball = f.balls().get(0);
        UUID target = ball.target();
        // the others stand right next to the ball's path; it never switches to them
        for (int i = 0; i < 400 && ball.active() && !ball.inGrace(); i++) {
            step(f, players);
            if (ball.active()) {
                assertEquals(target, ball.target(), "tick " + i);
            }
        }
        assertTrue(!ball.active() || ball.inGrace(), "it reached its target");
    }

    @ParameterizedTest(name = "circle radius {0}")
    @ValueSource(doubles = {1.0, 2.0, 3.5, 6.0, 10.0})
    void runningInCirclesNeverEscapesIt(double radius) {
        for (long seed = 0; seed < 4; seed++) {
            tick = 0;
            BalleyField f = field(seed);
            UUID runner = UUID.randomUUID();
            Map<UUID, Vec3> players = new LinkedHashMap<>();
            players.put(runner, new Vec3(radius + 8, HEIGHT, 0));
            step(f, players);
            BalleyField.Ball ball = f.balls().get(0);
            double phase = 0;
            int caught = -1;
            for (int i = 0; i < 20 * 20 && caught < 0; i++) {
                // sprinting round a circle centred 8 blocks away, both directions over the seeds
                phase += (seed % 2 == 0 ? 1 : -1) * SPRINT / radius;
                players.put(runner, new Vec3(8 + Math.cos(phase) * radius, HEIGHT, Math.sin(phase) * radius));
                step(f, players);
                if (ball.inGrace() || !ball.active()) {
                    caught = i;
                }
            }
            assertTrue(caught >= 0, "radius " + radius + " seed " + seed + ": a runner in circles escaped for 20 s");
            assertTrue(caught < 20 * 12, "caught within 12 s, took " + caught + " ticks");
        }
    }

    @Test
    void suddenChangesOfDirectionDoNotEscapeItEither() {
        for (long seed = 0; seed < 12; seed++) {
            tick = 0;
            BalleyField f = field(seed);
            Random r = new Random(seed);
            UUID runner = UUID.randomUUID();
            Map<UUID, Vec3> players = new LinkedHashMap<>();
            players.put(runner, new Vec3(10, HEIGHT, 0));
            step(f, players);
            BalleyField.Ball ball = f.balls().get(0);
            double heading = 0;
            int caught = -1;
            for (int i = 0; i < 20 * 20 && caught < 0; i++) {
                if (i % 6 == 0) {
                    // a hard cut every 0.3 s, often straight back past the ball
                    heading += Math.PI / 2 + r.nextDouble() * Math.PI;
                }
                Vec3 at = players.get(runner);
                players.put(runner, new Vec3(at.x() + Math.cos(heading) * SPRINT, HEIGHT, at.z() + Math.sin(heading) * SPRINT));
                step(f, players);
                if (ball.inGrace() || !ball.active()) {
                    caught = i;
                }
            }
            assertTrue(caught >= 0 && caught < 20 * 12, "seed " + seed + ": zig-zagging escaped, caught at " + caught);
        }
    }

    @Test
    void itFliesStraightThroughEverythingOnTheWayTheBlocksPlayNoPart() {
        // the simulation has no notion of blocks at all: the only thing that bends its path is its target
        BalleyField f = field(3);
        UUID target = UUID.randomUUID();
        Map<UUID, Vec3> players = new LinkedHashMap<>();
        players.put(target, new Vec3(20, HEIGHT, 0));
        step(f, players);
        BalleyField.Ball ball = f.balls().get(0);
        Vec3 before = null;
        for (int i = 0; i < 30 && !ball.inGrace(); i++) {
            step(f, players);
            if (before != null && ball.velocity() != null && !ball.inGrace()) {
                assertTrue(angle(ball.position().subtract(before), new Vec3(1, 0, 0)) < 1.0E-6, "straight at the target");
            }
            before = ball.position();
        }
    }

    @Test
    void theHeightNeverChangesAndTheBallNeverLeavesAnywhereNear() {
        for (long seed = 0; seed < 10; seed++) {
            tick = 0;
            BalleyField f = field(seed);
            f.addBall(0);
            Map<UUID, Vec3> players = ring(6, 12);
            Random r = new Random(seed);
            for (int i = 0; i < 2000; i++) {
                for (Map.Entry<UUID, Vec3> e : players.entrySet()) {
                    Vec3 at = e.getValue();
                    e.setValue(new Vec3(Math.max(-15, Math.min(15, at.x() + (r.nextDouble() - 0.5) * 0.5)), HEIGHT,
                            Math.max(-15, Math.min(15, at.z() + (r.nextDouble() - 0.5) * 0.5))));
                }
                List<BalleyField.Event> events = step(f, players);
                for (BalleyField.Event e : events) {
                    if (e.type() == BalleyField.Event.Type.BOOM) {
                        // the victim is out; a replacement player keeps the lobby going
                        players.remove(e.player());
                        players.put(UUID.randomUUID(), new Vec3(r.nextDouble() * 20 - 10, HEIGHT, r.nextDouble() * 20 - 10));
                    }
                }
                for (BalleyField.Ball b : f.balls()) {
                    assertEquals(HEIGHT, b.position().y(), 0, "one flight height");
                    assertFalse(Double.isNaN(b.position().x()) || Double.isNaN(b.position().z()));
                    assertTrue(Math.hypot(b.position().x(), b.position().z()) <= 60, "stays near the arena");
                    if (b.active()) {
                        assertTrue(b.target() == null || players.containsKey(b.target()), "never chases someone out of the match: seed "
                                + seed + " tick " + i + " ball " + b.id() + " grace " + b.inGrace() + " events " + events);
                    }
                }
            }
        }
    }

    @Test
    void aTargetFarOutOfTheArenaIsNotFollowedForever() {
        BalleyField f = field(4);
        UUID far = UUID.randomUUID();
        Map<UUID, Vec3> players = new LinkedHashMap<>();
        players.put(far, new Vec3(500, HEIGHT, 0));
        boolean returned = false;
        for (int i = 0; i < 400; i++) {
            returned |= has(step(f, players), BalleyField.Event.Type.RETURNED);
            assertTrue(Math.hypot(f.balls().get(0).position().x(), f.balls().get(0).position().z()) <= 60 + 1.2);
        }
        assertTrue(returned, "brought back to the middle");
    }

    // ------------------------------------------------------------------ fairness

    @Test
    void aNewTargetAlwaysHasTimeToReact() {
        BalleyField f = field(5);
        Map<UUID, Vec3> players = ring(3, 6);
        step(f, players);
        UUID hitter = untilInReach(f, players);
        BalleyField.Ball ball = f.balls().get(0);
        // the player it will chase next stands right on the ball
        UUID next = players.keySet().stream().filter(id -> !id.equals(hitter)).findFirst().orElseThrow();
        players.put(next, ball.position());
        Vec3 aim = flat(players.get(next).subtract(players.get(hitter)));
        hit(f, hitter, aim.lengthSquared() < 1.0E-9 ? new Vec3(1, 0, 0) : aim, players);
        assertEquals(next, ball.target());
        long chased = tick;
        for (int i = 0; i < t.reactionTicks() && ball.active(); i++) {
            players.put(next, ball.position());
            step(f, players);
            assertFalse(ball.inGrace(), "no hit " + (tick - chased) + " ticks into a new chase");
        }
    }

    @ParameterizedTest(name = "speed {0}")
    @ValueSource(doubles = {0.42, 0.7, 1.15, 1.38})
    void fromEnteringReachToContactThereIsAlwaysTimeToSwing(double speed) {
        BalleyTuning fast = new BalleyTuning(speed, 0, Math.max(speed, t.maxSpeed()), 1.2, t.windowTicks(), t.windowMinDistance(),
                t.impactDistance(), t.maxGraceTicks(), t.whiffLockoutTicks(), t.turnRate(), t.turnRateRamp(), 0, 75, 6, 30, 60, 12);
        BalleyField f = new BalleyField(fast, new Random(1), new Vec3(0, HEIGHT, 0), 60);
        f.addBall(0);
        UUID target = UUID.randomUUID();
        Map<UUID, Vec3> players = Map.of(target, new Vec3(25, HEIGHT, 0));
        long entered = -1;
        long contact = -1;
        for (long now = 0; now < 200 && contact < 0; now++) {
            f.tick(now, players, id -> 1);
            BalleyField.Ball ball = f.balls().get(0);
            if (entered < 0 && Math.sqrt(ball.position().distanceSquared(players.get(target))) <= f.windowDistance(ball.speed())) {
                entered = now;
            }
            if (ball.inGrace()) {
                contact = now;
            }
        }
        assertTrue(contact > 0);
        assertTrue(contact - entered >= 5, "ticks to swing between reach and contact: " + (contact - entered));
    }

    // ------------------------------------------------------------------ hits

    @Test
    void aHitSpeedsItUpAndSendsItAfterThePlayerNearestTheAim() {
        BalleyField f = field(6);
        Map<UUID, Vec3> players = ring(6, 10);
        step(f, players);
        for (int rally = 0; rally < 8; rally++) {
            UUID hitter = untilInReach(f, players);
            BalleyField.Ball ball = f.balls().get(0);
            // a hit needs the player to face the ball: aim at it, turned a little either way
            Vec3 toBall = flat(ball.position().subtract(players.get(hitter))).normalize();
            double turn = Math.toRadians((rally % 2 == 0 ? 1 : -1) * (10 + rally * 6));
            Vec3 aim = new Vec3(toBall.x() * Math.cos(turn) - toBall.z() * Math.sin(turn), 0,
                    toBall.x() * Math.sin(turn) + toBall.z() * Math.cos(turn));
            UUID expected = null;
            double best = Double.MAX_VALUE;
            for (Map.Entry<UUID, Vec3> p : players.entrySet()) {
                double a = angle(p.getValue().subtract(ball.position()), aim);
                if (!p.getKey().equals(hitter) && a < best) {
                    best = a;
                    expected = p.getKey();
                }
            }
            double before = ball.speed();
            BalleyField.Event e = hit(f, hitter, aim, players);
            assertNotNull(e);
            assertEquals(BalleyField.Event.Type.DEFLECTED, e.type(), "rally " + rally);
            assertEquals(Math.min(t.maxSpeed(), before * (1 + t.speedIncrease())), ball.speed(), 1.0E-12, "rally speed");
            assertEquals(expected, ball.target(), "rally " + rally + ": the player nearest the aim");
            assertNotEquals(hitter, ball.target());
            assertTrue(angle(ball.heading(), aim) < 1.0E-6, "it leaves along the aim");
            assertEquals(rally + 1, ball.deflections());
        }
    }

    @Test
    void rallySpeedStopsAtTheMaximumAndAFreshBallStartsSlowAgain() {
        BalleyField f = field(7);
        Map<UUID, Vec3> players = ring(4, 8);
        step(f, players);
        for (int i = 0; i < 40; i++) {
            UUID hitter = untilInReach(f, players);
            BalleyField.Ball ball = f.balls().get(0);
            assertEquals(BalleyField.Event.Type.DEFLECTED,
                    hit(f, hitter, flat(ball.position().subtract(players.get(hitter))), players).type());
            assertTrue(ball.speed() <= t.maxSpeed() + 1.0E-12);
        }
        BalleyField.Ball fast = f.balls().get(0);
        assertEquals(t.maxSpeed(), fast.speed(), 1.0E-12);
        // nobody hits it now: it blows its target up and a new ball comes from the middle
        boolean boom = false;
        for (int i = 0; i < 200 && !boom; i++) {
            boom = has(step(f, players), BalleyField.Event.Type.BOOM);
        }
        assertTrue(boom);
        for (int i = 0; i < t.respawnDelayTicks() + 3; i++) {
            step(f, players);
        }
        BalleyField.Ball fresh = f.balls().get(0);
        assertTrue(fresh.active());
        assertEquals(fast.sequence() + 1, fresh.sequence());
        assertEquals(t.baseSpeed(), fresh.speed(), 1.0E-12, "base speed again");
        assertEquals(0, fresh.deflections());
    }

    @Test
    void onlyThePlayerItChasesCanHitItAndASwingTooEarlyLocksOut() {
        BalleyField f = field(8);
        Map<UUID, Vec3> players = ring(3, 14);
        step(f, players);
        step(f, players);
        BalleyField.Ball ball = f.balls().get(0);
        UUID target = ball.target();
        UUID bystander = players.keySet().stream().filter(id -> !id.equals(target)).findFirst().orElseThrow();
        assertNull(hit(f, bystander, new Vec3(1, 0, 0), players), "a swing by someone it does not chase plays no part");
        Vec3 toBall = flat(ball.position().subtract(players.get(target)));
        BalleyField.Event early = hit(f, target, toBall, players);
        assertEquals(BalleyField.Event.Type.WHIFF, early.type(), "far out of reach");
        assertNull(hit(f, target, toBall, players), "locked out right after a whiff");
    }

    @Test
    void aTargetWhoStaysOnItIsBlownUpOneWhoGetsClearIsChasedOn() {
        // stays: blown up
        BalleyField f = field(9);
        Map<UUID, Vec3> players = ring(3, 8);
        step(f, players);
        BalleyField.Ball ball = f.balls().get(0);
        UUID target = ball.target();
        boolean boom = false;
        for (int i = 0; i < 300 && !boom; i++) {
            for (BalleyField.Event e : step(f, players)) {
                if (e.type() == BalleyField.Event.Type.BOOM) {
                    boom = true;
                    assertEquals(target, e.player());
                    assertTrue(Math.sqrt(e.at().horizontalDistanceSquared(players.get(target)))
                            <= t.impactDistance() + BalleyField.ESCAPE_MARGIN, "the ball is on the victim");
                }
            }
        }
        assertTrue(boom);
        // gets clear during the grace: chased on, same ball
        tick = 0;
        BalleyField g = field(9);
        Map<UUID, Vec3> others = ring(3, 8);
        g.tick(tick++, others, id -> 4);
        BalleyField.Ball b = g.balls().get(0);
        UUID runner = b.target();
        while (!b.inGrace()) {
            g.tick(tick++, others, id -> 4);
        }
        others.put(runner, others.get(runner).add(3, 0, 0));
        for (int i = 0; i < 6; i++) {
            assertFalse(has(g.tick(tick++, others, id -> 4), BalleyField.Event.Type.BOOM), "got clear in time");
        }
        assertTrue(b.active());
        assertEquals(runner, b.target(), "still after them");
    }

    @Test
    void aHitAtFullSpeedIsNeverSkippedBetweenTicks() {
        BalleyTuning fast = new BalleyTuning(1.38, 0, 1.38, 1.2, 7, 3.2, 0.9, 4, 5, 0.2, 0.12, 0, 75, 6, 30, 60, 12);
        for (double offset = 0; offset < 1.38; offset += 0.07) {
            BalleyField f = new BalleyField(fast, new Random(1), new Vec3(offset, HEIGHT, 0), 60);
            f.addBall(0);
            UUID target = UUID.randomUUID();
            Map<UUID, Vec3> players = Map.of(target, new Vec3(20, HEIGHT, 0));
            boolean contact = false;
            for (long now = 0; now < 60 && !contact; now++) {
                f.tick(now, players, id -> 1);
                contact = f.balls().get(0).inGrace();
                assertTrue(f.balls().get(0).position().x() <= 20 + 0.9, "flew past the target, offset " + offset);
            }
            assertTrue(contact, "offset " + offset);
        }
    }

    // ------------------------------------------------------------------ leaving

    @Test
    void whenTheTargetLeavesTheBallGoesAfterSomeoneElseAtOnceAndKeepsItsSpeed() {
        BalleyField f = field(10);
        Map<UUID, Vec3> players = ring(4, 10);
        step(f, players);
        UUID hitter = untilInReach(f, players);
        BalleyField.Ball ball = f.balls().get(0);
        assertEquals(BalleyField.Event.Type.DEFLECTED, hit(f, hitter, flat(ball.position().subtract(players.get(hitter))), players).type());
        UUID gone = ball.target();
        double speed = ball.speed();
        players.remove(gone);
        f.forget(gone);
        List<BalleyField.Event> events = step(f, players);
        assertTrue(has(events, BalleyField.Event.Type.TARGETED));
        assertTrue(ball.active(), "the same ball");
        assertTrue(players.containsKey(ball.target()), "after someone still in the match");
        assertEquals(speed, ball.speed(), 1.0E-12);
    }

    @Test
    void aTargetDroppedFromTheMatchWithoutNoticeIsReplacedToo() {
        BalleyField f = field(11);
        Map<UUID, Vec3> players = ring(3, 10);
        step(f, players);
        BalleyField.Ball ball = f.balls().get(0);
        UUID gone = ball.target();
        players.remove(gone);
        step(f, players);
        assertNotEquals(gone, ball.target());
        assertTrue(players.containsKey(ball.target()));
    }

    // ------------------------------------------------------------------ several balls, overtime

    @Test
    void twoBallsNeverChaseTheSamePlayerWhileOthersAreFree() {
        BalleyField f = field(12);
        f.addBall(0);
        Map<UUID, Vec3> players = ring(6, 12);
        for (int i = 0; i < 1500; i++) {
            step(f, players);
            BalleyField.Ball a = f.balls().get(0);
            BalleyField.Ball b = f.balls().get(1);
            if (a.active() && b.active() && a.target() != null) {
                assertNotEquals(a.target(), b.target(), "tick " + i);
            }
        }
    }

    @Test
    void overtimeSpeedsUpBallsInFlightAndNewOnesAndTurnsSharper() {
        BalleyField f = field(13);
        Map<UUID, Vec3> players = ring(4, 10);
        step(f, players);
        BalleyField.Ball ball = f.balls().get(0);
        double before = ball.speed();
        f.setOvertime(true);
        assertEquals(before * t.overtimeSpeedMultiplier(), ball.speed(), 1.0E-12);
        f.setOvertime(true);
        assertEquals(before * t.overtimeSpeedMultiplier(), ball.speed(), 1.0E-12, "only once");
        BalleyField.Ball extra = f.addBall(tick);
        assertEquals(t.baseSpeed() * t.overtimeSpeedMultiplier(), extra.speed(), 1.0E-12);
    }

    @Test
    void theFieldStaysCheapAndNeverLoops() {
        BalleyField f = field(14);
        f.addBall(0);
        f.addBall(0);
        Map<UUID, Vec3> players = ring(40, 18);
        long start = System.nanoTime();
        for (int i = 0; i < 4000; i++) {
            step(f, players);
        }
        double perTick = (System.nanoTime() - start) / 1_000_000.0 / 4000;
        assertTrue(perTick < 0.5, "ms per tick " + perTick);
        // degenerate positions: everyone on the spawn point
        Map<UUID, Vec3> stacked = new LinkedHashMap<>();
        for (int i = 0; i < 3; i++) {
            stacked.put(UUID.randomUUID(), new Vec3(0, HEIGHT, 0));
        }
        BalleyField g = field(15);
        for (int i = 0; i < 200; i++) {
            g.tick(i, stacked, id -> 1);
        }
        assertFalse(Double.isNaN(g.balls().get(0).position().x()));
    }

    @Test
    void aSoloQaPlayerCanRallyAlone() {
        BalleyField f = field(16);
        UUID solo = UUID.randomUUID();
        Map<UUID, Vec3> players = new LinkedHashMap<>();
        players.put(solo, new Vec3(8, HEIGHT, 0));
        step(f, players);
        untilInReach(f, players);
        BalleyField.Ball ball = f.balls().get(0);
        assertEquals(BalleyField.Event.Type.DEFLECTED, hit(f, solo, flat(ball.position().subtract(players.get(solo))), players).type());
        step(f, players);
        step(f, players);
        assertEquals(solo, ball.target(), "with nobody else it comes back for the same player");
        List<UUID> seen = new ArrayList<>();
        seen.add(ball.target());
        assertFalse(seen.isEmpty());
    }
}
