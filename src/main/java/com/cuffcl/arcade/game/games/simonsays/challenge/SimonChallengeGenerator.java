package com.cuffcl.arcade.game.games.simonsays.challenge;

import com.cuffcl.arcade.game.ColorZone;
import com.cuffcl.arcade.util.WeightedPicker;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Deterministic, seeded procedural generator for Simon commands. Commands are composed from
 * actions, targets (colours, slots), sequences, conjunctions, timing cues, memory instructions
 * and decoy prefixes, scaled by difficulty phase. Every candidate is validated and recent
 * patterns are avoided, so players rarely see the same sequence twice. No network or machine
 * learning is involved: the same seed always yields the same commands.
 */
public final class SimonChallengeGenerator {

    /** Kinds of command templates. */
    enum Template { SINGLE, TWICE, SEQUENCE, BOTH, REMEMBER, RECALL, SNEAK_BELL, STILL_CUE, MOVE_TONE, MOVE_FREEZE, ALTERNATE }

    /*
     * Fake prefixes by difficulty. Only the exact "SIMON SAYS" ever makes a command real (see
     * SimonChallenge#isReal); everything here, however close, is a decoy. The tricks get closer to
     * the real thing as the game goes on, but always stay readable: plain capitals and digits, no
     * look-alike Unicode letters.
     */
    /** EASY: obviously not Simon. */
    static final List<String> DECOY_PREFIXES_EASY = List.of("", "PLEASE", "LIMON SAYS", "XIMON SAYS", "DO THIS",
            "COMMAND:", "SALMON SAYS", "LISTEN UP", "QUICK");
    /** NORMAL: the right name with the wrong words. */
    static final List<String> DECOY_PREFIXES_NORMAL = List.of("", "PLEASE", "LIMON SAYS", "SIMON SAY", "SIMON SAID",
            "SIMON WANTS YOU TO", "THE COMMAND IS", "SAYS SIMON", "SIMON ASKS YOU TO", "SIMON WOULD SAY",
            "SIMONE SAYS");
    /** HARD: digits for letters and extra titles; you have to read it. */
    static final List<String> DECOY_PREFIXES_HARD = List.of("SIMON SAY", "SIMON SAID", "S1MON SAYS", "SIM0N SAYS",
            "SIMON TELLS YOU TO", "SIMON THINKS YOU SHOULD", "CAPTAIN SIMON SAYS", "MR SIMON SAYS", "",
            "SIMEON SAYS", "SIMON ORDERS", "SIMON STAYS", "5IMON SAYS");
    /** NIGHTMARE: the closest ones (they also come with compounds, memory and faster commands). */
    static final List<String> DECOY_PREFIXES_NIGHTMARE = List.of("S1MON SAYS", "SIM0N SAYS", "S1M0N SAYS",
            "SIMON SAY", "SIMON SAID", "SAYS SIMON", "CAPTAIN SIMON SAYS", "MR SIMON SAYS", "XIMON SAYS",
            "SIMON 5AYS", "SIMON SAY5", "SIMONSAYS", "SIMON SAYZ", "SIMON PLAYS");
    /** FINAL: everything. */
    static final List<String> DECOY_PREFIXES_FINAL = Stream.of(DECOY_PREFIXES_EASY,
            DECOY_PREFIXES_NORMAL, DECOY_PREFIXES_HARD, DECOY_PREFIXES_NIGHTMARE).flatMap(List::stream).distinct().toList();

    /** The fake prefixes Simon may use at a difficulty level (1 EASY ... 5 FINAL). */
    public static List<String> decoyPrefixes(int level) {
        return switch (Math.max(1, Math.min(5, level))) {
            case 1 -> DECOY_PREFIXES_EASY;
            case 2 -> DECOY_PREFIXES_NORMAL;
            case 3 -> DECOY_PREFIXES_HARD;
            case 4 -> DECOY_PREFIXES_NIGHTMARE;
            default -> DECOY_PREFIXES_FINAL;
        };
    }
    static final String SNEAK_BELL_TEXT = "SNEAK UNTIL THE BELL";
    static final String STILL_CUE_TEXT = "DO NOT MOVE UNTIL GREEN";
    static final String MOVE_TONE_TEXT = "MOVE ONLY WHILE THE SOUND PLAYS";
    static final String MOVE_FREEZE_TEXT = "MOVE THEN FREEZE";
    static final String ALTERNATE_TEXT = "JUMP, SNEAK, JUMP";
    /** Command texts that are whole sentences of their own (one voice line each). */
    public static final List<String> FIXED_TEXTS = List.of(SNEAK_BELL_TEXT, STILL_CUE_TEXT, MOVE_TONE_TEXT,
            MOVE_FREEZE_TEXT, ALTERNATE_TEXT);
    private static final int[] SLOTS = {1, 3, 5, 9, 2, 7};

    public static String rememberColorText(ColorZone color) {
        return "REMEMBER " + color.label();
    }

    public static String rememberSlotText(int slot) {
        return "REMEMBER SLOT " + slot;
    }

    /** One line for a whole sentence. */
    private static List<String> said(String text) {
        return List.of(SimonVoiceLibrary.phraseToken(text));
    }
    private static final int HISTORY = 8;
    private static final int MAX_ATTEMPTS = 40;

    private final Random random;
    private final Deque<String> recent = new ArrayDeque<>();
    private int generated;
    private int rejected;

    public SimonChallengeGenerator(long seed) {
        this.random = new Random(seed);
    }

    /** Generates the next valid, non-repeating command for the context. */
    public SimonChallenge next(GenContext ctx) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            SimonChallenge candidate = candidate(ctx);
            if (candidate == null) {
                rejected++;
                continue;
            }
            if (!ChallengeValidator.validate(candidate, ctx).isEmpty() || recent.contains(candidate.signature())) {
                rejected++;
                continue;
            }
            remember(candidate.signature());
            generated++;
            return candidate;
        }
        SimonChallenge fallback = single(ctx, true, Step.of(random.nextBoolean() ? SimonAction.JUMP : SimonAction.SNEAK));
        remember(fallback.signature());
        generated++;
        return fallback;
    }

    private void remember(String signature) {
        recent.addLast(signature);
        while (recent.size() > HISTORY) {
            recent.removeFirst();
        }
    }

    private SimonChallenge candidate(GenContext ctx) {
        Template template = pickTemplate(ctx);
        boolean real = template == Template.REMEMBER || random.nextDouble() < ctx.phase().realChance();
        return switch (template) {
            case SINGLE -> single(ctx, real, randomStep(ctx, null));
            case TWICE -> single(ctx, real, Step.times(pick(List.of(SimonAction.JUMP, SimonAction.SNEAK, SimonAction.PUNCH)),
                    2));
            case SEQUENCE -> sequence(ctx, real);
            case BOTH -> both(ctx, real);
            case REMEMBER -> remember(ctx);
            case RECALL -> recall(ctx, real);
            case SNEAK_BELL -> timed(ctx, real, new Requirement.SneakUntilBell(25 + random.nextInt(25)),
                    SNEAK_BELL_TEXT, said(SNEAK_BELL_TEXT));
            case STILL_CUE -> timed(ctx, real, new Requirement.StillUntilCue(20 + random.nextInt(25)),
                    STILL_CUE_TEXT, said(STILL_CUE_TEXT));
            case MOVE_TONE -> {
                int from = 4;
                int to = from + 25 + random.nextInt(15);
                yield timed(ctx, real, new Requirement.MoveWhileTone(from, to), MOVE_TONE_TEXT, said(MOVE_TONE_TEXT));
            }
            case MOVE_FREEZE -> timed(ctx, real, new Requirement.MoveThenFreeze(20), MOVE_FREEZE_TEXT,
                    said(MOVE_FREEZE_TEXT));
            case ALTERNATE -> {
                List<Step> steps = List.of(Step.of(SimonAction.JUMP), Step.of(SimonAction.SNEAK), Step.of(SimonAction.JUMP));
                yield build(ctx, real, new Requirement.Sequence(steps), ALTERNATE_TEXT, said(ALTERNATE_TEXT), 3,
                        null, 0, null, 0);
            }
        };
    }

    private Template pickTemplate(GenContext ctx) {
        int level = ctx.phase().level();
        WeightedPicker<Template> picker = new WeightedPicker<>();
        picker.add(Template.SINGLE, level <= 1 ? 10 : 6);
        picker.add(Template.TWICE, level >= 1 ? 2 : 0);
        picker.add(Template.SEQUENCE, level >= 2 ? 3 + level : 0);
        picker.add(Template.BOTH, level >= 3 ? 2 + level : 0);
        picker.add(Template.REMEMBER, level >= 3 && ctx.rememberedColor() == null && ctx.rememberedSlot() == 0 ? 2 : 0);
        picker.add(Template.RECALL, level >= 3 && (ctx.rememberedColor() != null || ctx.rememberedSlot() > 0) ? 4 : 0);
        picker.add(Template.SNEAK_BELL, level >= 2 ? 1.5 : 0);
        picker.add(Template.STILL_CUE, level >= 3 ? 1.5 : 0);
        picker.add(Template.MOVE_TONE, level >= 3 ? 1.2 : 0);
        picker.add(Template.MOVE_FREEZE, level >= 2 ? 1.2 : 0);
        picker.add(Template.ALTERNATE, level >= 3 ? 1.0 : 0);
        return picker.pick(random).orElse(Template.SINGLE);
    }

    private <T> T pick(List<T> list) {
        return list.get(random.nextInt(list.size()));
    }

    /** Actions available for single commands at this phase. */
    List<SimonAction> pool(GenContext ctx) {
        int level = ctx.phase().level();
        Set<SimonAction> set = EnumSet.of(SimonAction.JUMP, SimonAction.SNEAK, SimonAction.PUNCH, SimonAction.PUNCH_AIR,
                SimonAction.RIGHT_CLICK, SimonAction.LOOK_UP, SimonAction.LOOK_DOWN, SimonAction.STAND_STILL,
                SimonAction.FREEZE, SimonAction.MOVE, SimonAction.SWITCH_SLOT, SimonAction.SELECT_SLOT);
        if (level >= 2) {
            set.addAll(EnumSet.of(SimonAction.LOOK_LEFT, SimonAction.LOOK_RIGHT, SimonAction.TURN_AROUND,
                    SimonAction.FACE_CENTER, SimonAction.FACE_AWAY, SimonAction.SPRINT, SimonAction.MOVE_FORWARD,
                    SimonAction.MOVE_BACKWARD, SimonAction.MOVE_LEFT, SimonAction.MOVE_RIGHT, SimonAction.STOP_MOVING,
                    SimonAction.STAND_ON, SimonAction.STAY_OFF, SimonAction.GO_CENTER, SimonAction.GO_EDGE,
                    SimonAction.ENTER_CIRCLE, SimonAction.LEAVE_CIRCLE, SimonAction.INSIDE_RING, SimonAction.OUTSIDE_RING,
                    SimonAction.LOOK_AT_SIMON, SimonAction.LOOK_AWAY_SIMON));
        }
        if (level >= 4) {
            set.addAll(EnumSet.of(SimonAction.ENTER_MARKER, SimonAction.LEAVE_MARKER));
        }
        if (ctx.playersSneaking()) {
            // players who already sneak cannot be asked to sneak (they would pass by doing nothing)
            set.add(SimonAction.STOP_SNEAKING);
            set.remove(SimonAction.SNEAK);
        }
        if (ctx.playersSprinting()) {
            set.add(SimonAction.STOP_SPRINTING);
            set.remove(SimonAction.SPRINT);
        }
        List<SimonAction> out = new ArrayList<>();
        for (SimonAction a : set) {
            if (ctx.has(a.capability())) {
                out.add(a);
            }
        }
        return out;
    }

    private Step randomStep(GenContext ctx, Set<SimonAction.Channel> excluded) {
        List<SimonAction> pool = pool(ctx);
        if (excluded != null) {
            pool.removeIf(a -> excluded.contains(a.channel()));
        }
        if (pool.isEmpty()) {
            return Step.of(SimonAction.JUMP);
        }
        SimonAction action = pick(pool);
        if (action.needsColor()) {
            return Step.color(action, pick(ctx.colors()));
        }
        if (action.needsSlot()) {
            return Step.slot(SLOTS[random.nextInt(SLOTS.length)]);
        }
        return Step.of(action);
    }

    private SimonChallenge single(GenContext ctx, boolean real, Step step) {
        return build(ctx, real, new Requirement.Single(step), step.text(), List.of(step.voiceToken()),
                difficulty(ctx, 0), null, 0, null, 0);
    }

    private SimonChallenge sequence(GenContext ctx, boolean real) {
        Step first = eventOrDisplacement(ctx);
        Step second = eventOrDisplacement(ctx);
        if (first.equals(second)) {
            second = Step.of(first.action() == SimonAction.JUMP ? SimonAction.SNEAK : SimonAction.JUMP);
        }
        if (random.nextInt(4) == 0 && ctx.has(Capability.COLOR_ZONES)) {
            first = Step.color(SimonAction.STAND_ON, pick(ctx.colors()));
            second = Step.of(pick(List.of(SimonAction.JUMP, SimonAction.SNEAK, SimonAction.PUNCH)));
        }
        List<String> tokens = List.of(first.voiceToken(), SimonVoiceLibrary.THEN, second.voiceToken());
        return build(ctx, real, new Requirement.Sequence(List.of(first, second)), first.text() + " THEN " + second.text(),
                tokens, difficulty(ctx, 1), null, 0, null, 0);
    }

    private Step eventOrDisplacement(GenContext ctx) {
        List<SimonAction> options = new ArrayList<>(List.of(SimonAction.JUMP, SimonAction.SNEAK, SimonAction.PUNCH,
                SimonAction.RIGHT_CLICK, SimonAction.SWITCH_SLOT));
        if (ctx.phase().level() >= 3) {
            options.addAll(List.of(SimonAction.MOVE, SimonAction.MOVE_FORWARD, SimonAction.MOVE_BACKWARD));
        }
        SimonAction action = pick(options);
        if (action.kind() == SimonAction.Kind.EVENT && ctx.phase().level() >= 4 && random.nextInt(3) == 0
                && action != SimonAction.SWITCH_SLOT) {
            return Step.times(action, 2);
        }
        return Step.of(action);
    }

    private SimonChallenge both(GenContext ctx, boolean real) {
        Step first = randomStep(ctx, null);
        Set<SimonAction.Channel> used = EnumSet.of(first.action().channel());
        if (first.action().channel() == SimonAction.Channel.VIEW) {
            used.add(SimonAction.Channel.PITCH);
            used.add(SimonAction.Channel.YAW);
        }
        if (first.action().channel() == SimonAction.Channel.PITCH || first.action().channel() == SimonAction.Channel.YAW) {
            used.add(SimonAction.Channel.VIEW);
        }
        if (first.action().kind() == SimonAction.Kind.STILL || first.action().movesFeet()) {
            used.add(SimonAction.Channel.BODY);
            used.add(SimonAction.Channel.SPRINT);
            used.add(SimonAction.Channel.POSITION);
        }
        if (first.action().movesFeet()) {
            used.add(SimonAction.Channel.VIEW);
        }
        if (first.action().aimsAtPoint()) {
            used.add(SimonAction.Channel.POSITION);
            used.add(SimonAction.Channel.BODY);
            used.add(SimonAction.Channel.SPRINT);
        }
        Step second = randomStep(ctx, used);
        if (second.action().kind() == SimonAction.Kind.STILL && first.action().movesFeet()
                || first.action().movesFeet() && second.action().aimsAtPoint()) {
            return null;
        }
        List<String> tokens = List.of(first.voiceToken(), SimonVoiceLibrary.AND, second.voiceToken());
        return build(ctx, real, new Requirement.All(List.of(first, second)), first.text() + " AND " + second.text(),
                tokens, difficulty(ctx, 1), null, 0, null, 0);
    }

    private SimonChallenge remember(GenContext ctx) {
        if (ctx.has(Capability.COLOR_ZONES) && random.nextBoolean()) {
            ColorZone color = pick(ctx.colors());
            String text = rememberColorText(color);
            return build(ctx, true, new Requirement.Remember(), text, said(text), difficulty(ctx, 0), color, 0, null, 0);
        }
        int slot = SLOTS[random.nextInt(SLOTS.length)];
        String text = rememberSlotText(slot);
        return build(ctx, true, new Requirement.Remember(), text, said(text), difficulty(ctx, 0), null, slot, null, 0);
    }

    private SimonChallenge recall(GenContext ctx, boolean real) {
        if (ctx.rememberedColor() != null && ctx.has(Capability.COLOR_ZONES)
                && (ctx.rememberedSlot() == 0 || random.nextBoolean())) {
            Step step = Step.of(SimonAction.RECALL_COLOR);
            return build(ctx, real, new Requirement.Single(step), step.text(), List.of(step.voiceToken()),
                    difficulty(ctx, 2), null, 0, ctx.rememberedColor(), 0);
        }
        if (ctx.rememberedSlot() > 0) {
            Step step = Step.of(SimonAction.RECALL_SLOT);
            return build(ctx, real, new Requirement.Single(step), step.text(), List.of(step.voiceToken()),
                    difficulty(ctx, 2), null, 0, null, ctx.rememberedSlot());
        }
        return null;
    }

    private SimonChallenge timed(GenContext ctx, boolean real, Requirement requirement, String text, List<String> tokens) {
        return build(ctx, real, requirement, text, tokens, difficulty(ctx, 1), null, 0, null, 0);
    }

    private int difficulty(GenContext ctx, int bonus) {
        return Math.min(5, ctx.phase().level() + bonus);
    }

    /** Assembles a command, its prefix, voice tokens, response window and signature. */
    private SimonChallenge build(GenContext ctx, boolean real, Requirement requirement, String text, List<String> tokens,
                                 int difficulty, ColorZone rememberColor, int rememberSlot, ColorZone recallColor,
                                 int recallSlot) {
        String prefix;
        List<String> voice = new ArrayList<>();
        if (real) {
            prefix = SimonChallenge.SIMON_PREFIX;
        } else {
            prefix = pick(decoyPrefixes(ctx.phase().level()));
        }
        // the prefix is spoken as shown (digit look-alikes are not spoken: see SimonVoiceLibrary)
        String prefixLine = SimonVoiceLibrary.prefixToken(prefix);
        if (prefixLine != null) {
            voice.add(prefixLine);
        }
        voice.addAll(tokens);
        int response = ctx.phase().baseResponseTicks() + ChallengeValidator.minimumTicks(requirement, ctx) / 2;
        response = Math.max(response, ChallengeValidator.minimumTicks(requirement, ctx) + 6);
        if (requirement instanceof Requirement.Remember) {
            response = ChallengeValidator.MIN_RESPONSE_TICKS + 10;
        }
        response = Math.min(ChallengeValidator.MAX_RESPONSE_TICKS, response);
        String signature = (real ? "R:" : "F:") + signatureOf(requirement) + (recallColor != null ? ":rc" : "")
                + (recallSlot > 0 ? ":rs" : "");
        return new SimonChallenge(real, prefix, text, voice, requirement, response, difficulty, signature, rememberColor,
                rememberSlot, recallColor, recallSlot);
    }

    static String signatureOf(Requirement requirement) {
        return switch (requirement) {
            case Requirement.Single s -> s.step().text();
            case Requirement.All a -> "ALL(" + String.join("+", a.steps().stream().map(Step::text).toList()) + ")";
            case Requirement.Sequence q -> "SEQ(" + String.join(">", q.steps().stream().map(Step::text).toList()) + ")";
            case Requirement.SneakUntilBell b -> "BELL";
            case Requirement.StillUntilCue c -> "CUE";
            case Requirement.MoveWhileTone m -> "TONE";
            case Requirement.MoveThenFreeze f -> "MOVEFREEZE";
            case Requirement.Remember r -> "REMEMBER";
        };
    }
}
