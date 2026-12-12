package com.cuffcl.arcade.fx;

import com.cuffcl.arcade.game.games.simonsays.challenge.SimonVoiceLibrary;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Logical sound identifiers and their built-in vanilla fallbacks. Every value can be overridden
 * in {@code sounds.yml}; the optional resource pack keys are documented in docs/RESOURCE_PACK.md.
 */
public final class SoundIds {

    public static final String INVITE = "invite";
    public static final String QUEUE_JOIN = "queue.join";
    public static final String QUEUE_LEAVE = "queue.leave";
    public static final String QUEUE_EXTEND = "queue.extend";
    public static final String QUEUE_CANCEL = "queue.cancel";
    public static final String LOADING_TICK = "loading.tick";
    public static final String LOADING_DONE = "loading.done";
    public static final String COUNTDOWN_TICK = "countdown.tick";
    public static final String COUNTDOWN_TITLE = "countdown.title";
    public static final String COUNTDOWN_GO = "countdown.go";
    public static final String CINEMATIC_WHOOSH = "cinematic.whoosh";
    public static final String CINEMATIC_STINGER = "cinematic.stinger";
    public static final String CINEMATIC_SKIP = "cinematic.skip";
    public static final String CINEMATIC_START = "cinematic.start";
    public static final String OVERTIME = "overtime";
    public static final String ELIMINATION = "elimination";
    public static final String ELIMINATION_SELF = "elimination.self";
    public static final String VICTORY = "victory";
    public static final String VICTORY_FANFARE = "victory.fanfare";
    public static final String REWARD = "reward";
    public static final String STRIKE = "strike";
    public static final String SUCCESS = "success";
    public static final String WARNING = "warning";
    public static final String UI_CLICK = "ui.click";
    public static final String UI_ERROR = "ui.error";
    public static final String RETURN_HOME = "return.home";
    public static final String FINAL_PHASE = "final.phase";

    private static final Map<String, SoundCue> DEFAULTS = new LinkedHashMap<>();

    static {
        put(INVITE, SoundCue.of("minecraft:block.note_block.pling", 0.9f, 1.2f).withPack("arcade:global.invite", 30));
        put(QUEUE_JOIN, SoundCue.of("minecraft:entity.experience_orb.pickup", 0.8f, 1.2f));
        put(QUEUE_LEAVE, SoundCue.of("minecraft:block.note_block.bass", 0.8f, 0.8f));
        put(QUEUE_EXTEND, SoundCue.of("minecraft:block.note_block.bit", 1.0f, 0.8f));
        put(QUEUE_CANCEL, SoundCue.of("minecraft:block.note_block.bass", 1.0f, 0.5f));
        put(LOADING_TICK, SoundCue.of("minecraft:block.note_block.hat", 0.35f, 1.6f)
                .withPriority(SoundCue.Priority.COSMETIC));
        put(LOADING_DONE, SoundCue.of("minecraft:block.note_block.chime", 0.8f, 1.4f)
                .custom("global.loading_done"));
        put(COUNTDOWN_TICK, SoundCue.critical("minecraft:block.note_block.pling", 1.0f, 1.0f)
                .withPack("arcade:global.countdown", 10));
        put(COUNTDOWN_TITLE, SoundCue.of("minecraft:block.beacon.activate", 0.8f, 1.4f));
        put(COUNTDOWN_GO, SoundCue.critical("minecraft:entity.player.levelup", 1.0f, 1.2f)
                .withPack("arcade:global.go", 20));
        put(CINEMATIC_WHOOSH, SoundCue.of("minecraft:entity.ender_dragon.flap", 0.6f, 1.2f)
                .withPriority(SoundCue.Priority.COSMETIC));
        put(CINEMATIC_STINGER, SoundCue.of("minecraft:block.beacon.power_select", 0.7f, 1.3f));
        put(CINEMATIC_SKIP, SoundCue.of("minecraft:ui.button.click", 0.6f, 1.0f));
        put(CINEMATIC_START, SoundCue.of("minecraft:block.beacon.ambient", 0.5f, 1.4f).custom("global.cinematic_start"));
        put(OVERTIME, SoundCue.critical("minecraft:block.beacon.power_select", 1.0f, 0.6f)
                .withPack("arcade:global.overtime", 40));
        put(ELIMINATION, SoundCue.of("minecraft:block.respawn_anchor.deplete", 0.8f, 0.8f)
                .custom("global.elimination"));
        put(ELIMINATION_SELF, SoundCue.critical("minecraft:block.beacon.deactivate", 1.0f, 0.8f));
        put(VICTORY, SoundCue.critical("minecraft:ui.toast.challenge_complete", 0.9f, 1.0f)
                .withPack("arcade:global.victory", 60));
        put(VICTORY_FANFARE, SoundCue.of("minecraft:entity.firework_rocket.twinkle", 1.0f, 1.0f));
        put(REWARD, SoundCue.of("minecraft:entity.experience_orb.pickup", 0.7f, 1.5f));
        put(STRIKE, SoundCue.critical("minecraft:block.note_block.bass", 1.0f, 0.6f));
        put(SUCCESS, SoundCue.of("minecraft:block.note_block.bell", 0.6f, 1.6f));
        put(WARNING, SoundCue.critical("minecraft:block.note_block.bit", 1.0f, 0.5f));
        put(UI_CLICK, SoundCue.of("minecraft:ui.button.click", 0.6f, 1.2f));
        put(UI_ERROR, SoundCue.of("minecraft:entity.villager.no", 0.7f, 1.0f));

        put(RETURN_HOME, SoundCue.of("minecraft:entity.enderman.teleport", 0.6f, 1.6f).custom("global.return_home"));
        put(FINAL_PHASE, SoundCue.critical("minecraft:block.beacon.power_select", 0.9f, 0.7f).custom("global.final_phase"));

        put("potato.tick", SoundCue.critical("minecraft:block.note_block.hat", 0.8f, 1.8f)
                .custom("hot_potato.fuse"));
        put("potato.pass", SoundCue.of("minecraft:entity.item.pickup", 1.0f, 0.8f)
                .custom("hot_potato.pass"));
        put("potato.receive", SoundCue.critical("minecraft:entity.blaze.shoot", 0.8f, 1.4f)
                .custom("hot_potato.receive"));
        put("potato.explode", SoundCue.critical("minecraft:entity.generic.explode", 1.0f, 0.9f)
                .withPack("arcade:hot_potato.explode", 30));
        put("potato.sudden_death", SoundCue.critical("minecraft:block.beacon.power_select", 1.0f, 0.5f)
                .custom("hot_potato.final_warning"));

        put("blast.spawn", SoundCue.of("minecraft:entity.tnt.primed", 1.0f, 1.0f));
        put("blast.warning", SoundCue.critical("minecraft:block.note_block.pling", 1.0f, 2.0f)
                .custom("blast_ball.incoming"));
        put("blast.deflect", SoundCue.critical("minecraft:entity.player.attack.strong", 1.0f, 1.4f)
                .custom("blast_ball.deflect"));
        put("blast.deflect_ring", SoundCue.of("minecraft:block.amethyst_block.hit", 1.0f, 1.2f)
                .withPriority(SoundCue.Priority.COSMETIC));
        put("blast.whiff", SoundCue.of("minecraft:entity.player.attack.nodamage", 0.6f, 1.0f));
        put("blast.boom", SoundCue.critical("minecraft:entity.generic.explode", 1.0f, 0.8f)
                .custom("blast_ball.boom"));
        put("blast.whoosh", SoundCue.of("minecraft:entity.breeze.wind_burst", 0.8f, 1.3f)
                .custom("blast_ball.whoosh"));
        put("blast.speed_up", SoundCue.of("minecraft:block.note_block.chime", 0.6f, 2.0f).custom("blast_ball.speed_up"));
        put("blast.deflect_confirm", SoundCue.of("minecraft:entity.firework_rocket.blast", 0.9f, 1.6f));

        put("pulse.push", SoundCue.of("minecraft:entity.breeze.shoot", 1.0f, 1.2f)
                .custom("pulse_tiles.push"));
        put("pulse.push-ready", SoundCue.of("minecraft:block.note_block.bit", 0.7f, 1.8f)
                .custom("pulse_tiles.push_ready"));
        put("pulse.safe", SoundCue.of("minecraft:block.note_block.chime", 0.5f, 2.0f).custom("pulse_tiles.safe"));
        put("pulse.reveal", SoundCue.critical("minecraft:block.note_block.bell", 1.0f, 1.2f)
                .custom("pulse_tiles.reveal"));
        put("pulse.shuffle", SoundCue.of("minecraft:block.note_block.hat", 0.5f, 2.0f)
                .withPriority(SoundCue.Priority.COSMETIC));
        put("pulse.countdown", SoundCue.critical("minecraft:block.note_block.pling", 0.8f, 1.5f));
        put("pulse.drop", SoundCue.critical("minecraft:block.piston.contract", 1.0f, 0.6f)
                .custom("pulse_tiles.drop"));
        put("pulse.restore", SoundCue.of("minecraft:block.piston.extend", 0.7f, 1.2f));

        put("hex.fade", SoundCue.of("minecraft:block.glass.hit", 0.5f, 0.7f)
                .custom("hexfall.fade")
                .withPriority(SoundCue.Priority.COSMETIC));
        put("hex.crack", SoundCue.of("minecraft:block.deepslate.hit", 0.35f, 1.6f)
                .custom("hexfall.crack"));
        put("hex.break", SoundCue.of("minecraft:block.glass.break", 0.3f, 1.4f)
                .custom("hexfall.fall"));
        put("hex.double_jump", SoundCue.of("minecraft:entity.firework_rocket.launch", 0.8f, 1.4f)
                .custom("hexfall.double_jump"));
        put("hex.restore", SoundCue.of("minecraft:block.amethyst_block.place", 1.0f, 1.2f));

        put("beacon.activate", SoundCue.critical("minecraft:block.beacon.activate", 1.0f, 1.2f));
        put("beacon.relocate", SoundCue.critical("minecraft:block.beacon.deactivate", 1.0f, 1.2f));
        put("beacon.point", SoundCue.of("minecraft:block.note_block.chime", 0.4f, 1.8f));
        put("beacon.point-shared", SoundCue.of("minecraft:block.note_block.chime", 0.25f, 1.5f));
        put("beacon.contested", SoundCue.of("minecraft:block.note_block.didgeridoo", 0.7f, 1.0f)
                .custom("beacon_blitz.contested"));
        put("beacon.capture-complete", SoundCue.critical("minecraft:ui.toast.challenge_complete", 0.8f, 1.4f)
                .custom("beacon_blitz.capture_complete"));
        put("beacon.golden", SoundCue.critical("minecraft:block.beacon.power_select", 1.0f, 1.5f));
        put("beacon.capture", SoundCue.of("minecraft:block.note_block.pling", 0.6f, 1.0f)
                .custom("beacon_blitz.capture"));

        put("core.instability", SoundCue.critical("minecraft:entity.warden.sonic_charge", 1.0f, 1.0f)
                .withPack("arcade:core_collapse.charge", 30));
        put("core.wave", SoundCue.critical("minecraft:entity.warden.sonic_boom", 0.8f, 1.4f)
                .custom("core_collapse.wave"));
        put("core.hit", SoundCue.of("minecraft:entity.generic.explode", 0.7f, 1.5f));
        put("core.meltdown", SoundCue.critical("minecraft:entity.wither.spawn", 0.5f, 0.6f)
                .custom("core_collapse.escalation"));

        put("meteor.warning", SoundCue.critical("minecraft:block.note_block.bit", 1.0f, 0.7f)
                .custom("meteor_panic.warning"));
        put("meteor.fall", SoundCue.of("minecraft:entity.blaze.shoot", 1.0f, 0.5f)
                .custom("meteor_panic.whistle"));
        put("meteor.impact", SoundCue.critical("minecraft:entity.generic.explode", 1.2f, 0.7f)
                .custom("meteor_panic.impact"));
        put("meteor.extinction", SoundCue.critical("minecraft:entity.ender_dragon.growl", 0.8f, 0.8f));

        put("simon.type", SoundCue.of("minecraft:block.note_block.hat", 0.25f, 1.8f)
                .withPriority(SoundCue.Priority.COSMETIC));
        put("simon.success", SoundCue.of("minecraft:block.note_block.chime", 0.5f, 1.6f).withPack("arcade:simon_says.correct", 6));
        put("simon.fail", SoundCue.critical("minecraft:entity.elder_guardian.curse", 0.6f, 0.7f));
        put("simon.wrong", SoundCue.critical("minecraft:block.note_block.bass", 1.0f, 0.5f).custom("simon_says.wrong_buzz"));
        put("simon.bell", SoundCue.critical("minecraft:block.bell.use", 1.0f, 1.0f));
        put("simon.gate_tone", SoundCue.critical("minecraft:block.note_block.didgeridoo", 0.8f, 1.0f));
        put("simon.final", SoundCue.critical("minecraft:block.end_portal.spawn", 0.7f, 0.8f));
        put("simon.lights", SoundCue.of("minecraft:block.redstone_torch.burnout", 0.6f, 0.6f));
        put("simon.difficulty-swell", SoundCue.critical("minecraft:block.beacon.deactivate", 0.9f, 0.5f)
                .custom("simon_says.difficulty_swell"));
        put("simon.difficulty-hit", SoundCue.critical("minecraft:entity.warden.sonic_boom", 0.5f, 0.6f)
                .custom("simon_says.difficulty_hit"));
        put("simon.next-difficulty", SoundCue.of("minecraft:block.note_block.bass", 0.8f, 0.5f));
        put("simon.final-heartbeat", SoundCue.ambient("minecraft:entity.warden.heartbeat", 0.8f, 0.8f)
                .custom("simon_says.heartbeat"));

        put("gaze.cover-warn", SoundCue.critical("minecraft:block.sculk_sensor.clicking", 1.0f, 0.7f)
                .custom("void_gaze.cover_warn"));
        put("gaze.cover-tremble", SoundCue.of("minecraft:block.deepslate.hit", 0.8f, 0.6f)
                .withPriority(SoundCue.Priority.COSMETIC));
        put("gaze.cover-crack", SoundCue.critical("minecraft:block.glass.break", 0.9f, 0.6f));
        put("gaze.cover-vanish", SoundCue.critical("minecraft:entity.enderman.teleport", 1.0f, 0.5f)
                .custom("void_gaze.cover_vanish"));
        put("gaze.cover-restore", SoundCue.of("minecraft:block.respawn_anchor.set_spawn", 0.5f, 1.3f)
                .custom("void_gaze.cover_restore"));
        put("gaze.exposed", SoundCue.critical("minecraft:block.amethyst_cluster.hit", 0.9f, 0.6f).custom("void_gaze.exposed"));
        put("gaze.heartbeat", SoundCue.critical("minecraft:entity.warden.heartbeat", 1.0f, 1.0f));
        put("gaze.open", SoundCue.critical("minecraft:entity.elder_guardian.curse", 1.0f, 0.5f)
                .custom("void_gaze.eye_open"));
        put("gaze.close", SoundCue.of("minecraft:block.respawn_anchor.deplete", 0.8f, 1.0f)
                .custom("void_gaze.eye_close"));
        put("gaze.caught", SoundCue.critical("minecraft:entity.warden.sonic_boom", 0.8f, 0.8f));

        put("rift.enter", SoundCue.of("minecraft:block.portal.travel", 0.35f, 1.8f)
                .custom("rift_run.enter"));
        put("core.charge-pulse", SoundCue.of("minecraft:block.beacon.ambient", 1.0f, 0.8f));
        put("simon.ambience", SoundCue.ambient("minecraft:ambient.cave", 0.8f, 0.6f)
                .custom("simon_says.ambience"));
        put("simon.activate", SoundCue.critical("minecraft:block.respawn_anchor.deplete", 1.0f, 0.5f)
                .custom("simon_says.activate"));
        put("rift.open", SoundCue.of("minecraft:block.portal.trigger", 0.25f, 1.6f)
                .custom("rift_run.spawn"));
        put("rift.pulse", SoundCue.of("minecraft:block.beacon.ambient", 0.9f, 1.6f).custom("rift_run.pulse"));
        put("rift.prompt", SoundCue.critical("minecraft:block.note_block.bell", 1.0f, 1.0f));
        put("rift.collapse", SoundCue.critical("minecraft:entity.enderman.teleport", 1.0f, 0.6f)
                .custom("rift_run.wrong"));
        put("rift.swap", SoundCue.of("minecraft:entity.enderman.teleport", 0.6f, 1.4f));

        put("clock.fragment-spawn", SoundCue.of("minecraft:block.amethyst_block.chime", 0.6f, 1.6f));
        put("clock.tick", SoundCue.critical("minecraft:block.note_block.hat", 0.6f, 2.0f)
                .custom("time_bomb.tick"));
        put("clock.fragment", SoundCue.of("minecraft:entity.experience_orb.pickup", 1.0f, 1.6f)
                .custom("time_bomb.pickup"));
        put("clock.steal", SoundCue.of("minecraft:block.amethyst_block.chime", 1.0f, 1.4f));
        put("clock.low", SoundCue.critical("minecraft:block.note_block.bit", 0.8f, 1.6f).custom("time_bomb.low_warning"));
        put("clock.danger", SoundCue.critical("minecraft:block.note_block.bit", 1.0f, 2.0f).custom("time_bomb.danger"));
        put("clock.zero", SoundCue.critical("minecraft:entity.generic.explode", 1.0f, 1.1f));
        put("clock.collapse", SoundCue.critical("minecraft:block.beacon.power_select", 1.0f, 0.8f)
                .custom("time_bomb.overtime"));

        // Simon's lines (SimonVoiceLibrary): voice.<line> is arcade:simon_voice.<line>, at full volume. Players
        // without the pack hear a short tone on the same beat instead (the command is always on screen).
        float[] pitches = {0.55f, 0.6f, 0.65f, 0.7f, 0.5f};
        int i = 0;
        for (Map.Entry<String, String> line : SimonVoiceLibrary.lines().entrySet()) {
            String token = line.getKey();
            boolean grand = token.startsWith("prefix_") || List.of("let_the_games_begin", "intro", "final_round",
                    "nightmare", "difficulty_increased", "you_win").contains(token);
            SoundCue base = grand ? SoundCue.critical("minecraft:entity.elder_guardian.ambient", 1.0f, 0.55f)
                    : SoundCue.critical("minecraft:block.note_block.bass", 1.0f, pitches[i++ % pitches.length]);
            // until the pack's index gives the real length: about 14 characters a second
            int estimate = Math.max(8, (int) Math.ceil(line.getValue().length() * 20 / 14.0));
            put("voice." + token, base.withPack("arcade:simon_voice." + token, estimate));
        }
    }

    private SoundIds() {
    }

    private static void put(String id, SoundCue cue) {
        DEFAULTS.put(id, cue);
    }

    public static Map<String, SoundCue> defaults() {
        return Collections.unmodifiableMap(DEFAULTS);
    }
}
