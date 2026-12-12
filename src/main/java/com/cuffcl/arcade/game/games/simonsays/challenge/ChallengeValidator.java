package com.cuffcl.arcade.game.games.simonsays.challenge;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Checks the invariants every Simon command must satisfy: valid text, the exact prefix rule,
 * detectable actions only, a finite and achievable deadline, available arena features, known
 * memory, and no self-contradictions. The generator rejects any candidate that violates one.
 */
public final class ChallengeValidator {

    public static final int MIN_RESPONSE_TICKS = 20;
    public static final int MAX_RESPONSE_TICKS = 200;
    /** Minimum time an action needs after reading, in ticks. */
    static final int EVENT_TICKS = 10;
    static final int DISPLACEMENT_TICKS = 25;
    static final int STILL_TICKS = 20;
    static final int STATE_TICKS = 12;

    private ChallengeValidator() {
    }

    /** Minimum response time for a step in this context. */
    public static int minimumTicks(Step step, GenContext ctx) {
        return switch (step.action().kind()) {
            case EVENT -> EVENT_TICKS + (step.count() - 1) * 8;
            case DISPLACEMENT -> DISPLACEMENT_TICKS;
            case STILL -> STILL_TICKS;
            case STATE -> step.action().needsTravel() ? Math.max(STATE_TICKS, ctx.travelTicks()) : STATE_TICKS;
        };
    }

    public static int minimumTicks(Requirement requirement, GenContext ctx) {
        return switch (requirement) {
            case Requirement.Single s -> minimumTicks(s.step(), ctx);
            case Requirement.All a -> a.steps().stream().mapToInt(st -> minimumTicks(st, ctx)).max().orElse(0);
            case Requirement.Sequence q -> q.steps().stream().mapToInt(st -> minimumTicks(st, ctx)).sum();
            case Requirement.SneakUntilBell b -> b.bellTick() + 4;
            case Requirement.StillUntilCue c -> c.cueTick() + 4;
            case Requirement.MoveWhileTone m -> m.to() + STILL_TICKS;
            case Requirement.MoveThenFreeze f -> DISPLACEMENT_TICKS + f.freezeTicks();
            case Requirement.Remember r -> 0;
        };
    }

    private static List<Step> steps(Requirement requirement) {
        return switch (requirement) {
            case Requirement.Single s -> List.of(s.step());
            case Requirement.All a -> a.steps();
            case Requirement.Sequence q -> q.steps();
            default -> List.of();
        };
    }

    public static List<String> validate(SimonChallenge c, GenContext ctx) {
        List<String> problems = new ArrayList<>();
        if (c.command() == null || c.command().isBlank()) {
            problems.add("empty command text");
        }
        if (c.requirement() == null) {
            problems.add("missing requirement");
            return problems;
        }
        if (c.real() != c.hasSimonPrefix()) {
            problems.add("real flag does not match the exact Simon prefix");
        }
        if (!c.real() && c.prefix().toUpperCase(Locale.ROOT).equals(SimonChallenge.SIMON_PREFIX)) {
            problems.add("decoy uses the real Simon prefix");
        }
        if (c.voiceTokens().isEmpty()) {
            problems.add("no voice tokens");
        }
        for (String token : c.voiceTokens()) {
            if (!SimonVoiceLibrary.has(token)) {
                problems.add("unknown voice line '" + token + "'");
            }
        }
        // what players hear is what they read (a prefix that is not spoken is a trick for the eye only)
        String shown = SimonVoiceLibrary.spoken(c.prefix()) ? c.fullText() : c.command();
        String said = SimonVoiceLibrary.spokenText(c.voiceTokens());
        if (!SimonVoiceLibrary.normalize(said).equals(SimonVoiceLibrary.normalize(shown))) {
            problems.add("Simon says '" + said + "' but the screen shows '" + c.fullText() + "'");
        }
        if (c.responseTicks() < MIN_RESPONSE_TICKS || c.responseTicks() > MAX_RESPONSE_TICKS) {
            problems.add("response time " + c.responseTicks() + " outside " + MIN_RESPONSE_TICKS + ".." + MAX_RESPONSE_TICKS);
        }
        if (c.responseTicks() < minimumTicks(c.requirement(), ctx)) {
            problems.add("response time " + c.responseTicks() + " is shorter than the minimum "
                    + minimumTicks(c.requirement(), ctx) + " needed");
        }
        List<Step> steps = steps(c.requirement());
        if ((c.requirement() instanceof Requirement.All || c.requirement() instanceof Requirement.Sequence) && steps.size() < 2) {
            problems.add("compound command with fewer than two parts");
        }
        for (Step step : steps) {
            if (!ctx.has(step.action().capability())) {
                problems.add(step.action() + " needs " + step.action().capability());
            }
            if (step.color() != null && !ctx.colors().contains(step.color())) {
                problems.add("colour " + step.color() + " has no zone in this arena");
            }
            if (step.action() == SimonAction.STOP_SNEAKING && !ctx.playersSneaking()) {
                problems.add("STOP SNEAKING without players sneaking");
            }
            if (step.action() == SimonAction.STOP_SPRINTING && !ctx.playersSprinting()) {
                problems.add("STOP SPRINTING without players sprinting");
            }
            if (step.action() == SimonAction.SNEAK && step.count() <= 1 && ctx.playersSneaking()) {
                problems.add("SNEAK while players already sneak");
            }
            if (step.action() == SimonAction.SPRINT && ctx.playersSprinting()) {
                problems.add("SPRINT while players already sprint");
            }
            if (step.action() == SimonAction.RECALL_COLOR && (c.recallColor() == null || ctx.rememberedColor() == null
                    || c.recallColor() != ctx.rememberedColor())) {
                problems.add("colour recall without a matching remembered colour");
            }
            if (step.action() == SimonAction.RECALL_SLOT && (c.recallSlot() == 0 || c.recallSlot() != ctx.rememberedSlot())) {
                problems.add("slot recall without a matching remembered slot");
            }
        }
        if (c.requirement() instanceof Requirement.All all) {
            Set<SimonAction.Channel> channels = EnumSet.noneOf(SimonAction.Channel.class);
            boolean still = false;
            boolean moves = false;
            for (Step step : all.steps()) {
                if (!channels.add(step.action().channel())) {
                    problems.add("contradiction: two parts use the " + step.action().channel() + " channel");
                }
                still |= step.action().kind() == SimonAction.Kind.STILL;
                moves |= step.action().movesFeet();
            }
            boolean view = channels.contains(SimonAction.Channel.VIEW);
            if (view && (channels.contains(SimonAction.Channel.PITCH) || channels.contains(SimonAction.Channel.YAW))) {
                problems.add("contradiction: looking at/away from Simon combined with another look direction");
            }
            if (still && moves) {
                problems.add("contradiction: stand still combined with movement");
            }
            boolean aims = all.steps().stream().anyMatch(st -> st.action().aimsAtPoint());
            boolean relocates = all.steps().stream().anyMatch(st -> st.action().channel() == SimonAction.Channel.POSITION
                    && st.action().kind() != SimonAction.Kind.STILL);
            if (aims && relocates) {
                problems.add("contradiction: aiming at a point combined with moving to another place");
            }
        }
        if (c.requirement() instanceof Requirement.Sequence seq) {
            for (int i = 0; i < seq.steps().size(); i++) {
                Step step = seq.steps().get(i);
                if (step.action().kind() == SimonAction.Kind.STILL) {
                    problems.add("stillness cannot be part of a sequence");
                }
                if (i > 0 && step.equals(seq.steps().get(i - 1))) {
                    problems.add("sequence repeats the same step twice in a row");
                }
            }
        }
        if (c.requirement() instanceof Requirement.Remember && !c.real()) {
            problems.add("memory instructions must be real commands");
        }
        if (c.requirement() instanceof Requirement.Remember && c.rememberColor() == null && c.rememberSlot() == 0) {
            problems.add("memory instruction without anything to remember");
        }
        if (c.rememberColor() != null && !ctx.colors().contains(c.rememberColor())) {
            problems.add("remembered colour has no zone in this arena");
        }
        if (c.requirement() instanceof Requirement.SneakUntilBell b && (b.bellTick() < 20 || b.bellTick() >= c.responseTicks())) {
            problems.add("bell must ring inside the response window");
        }
        if (c.requirement() instanceof Requirement.StillUntilCue cue && (cue.cueTick() < 15 || cue.cueTick() >= c.responseTicks())) {
            problems.add("green cue must appear inside the response window");
        }
        if (c.requirement() instanceof Requirement.MoveWhileTone tone
                && (tone.from() < 0 || tone.to() - tone.from() < 20 || tone.to() + STILL_TICKS > c.responseTicks())) {
            problems.add("tone window does not fit the response window");
        }
        if (c.requirement() instanceof Requirement.MoveThenFreeze f && f.freezeTicks() < 15) {
            problems.add("freeze part is too short to be fair");
        }
        if (c.signature() == null || c.signature().isBlank()) {
            problems.add("missing signature");
        }
        return problems;
    }
}
