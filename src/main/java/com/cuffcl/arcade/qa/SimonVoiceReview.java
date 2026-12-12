package com.cuffcl.arcade.qa;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.fx.SoundCue;
import com.cuffcl.arcade.fx.SoundService;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonVoiceLibrary;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * {@code /minigame qa simon voice}: listen to Simon's narration without starting a match. Steps
 * through the kinds of lines a game uses (intro, difficulty, a real and a fake command, a colour,
 * freeze, the judgements, the final round) or plays any single line; for each clip it shows the text,
 * the sound key, the file in the pack, its real length and whether this player hears the pack's voice
 * or the vanilla fallback.
 */
public final class SimonVoiceReview {

    /** One step of the review: what it shows and the lines it plays back to back. */
    record Item(String label, List<String> tokens) { }

    static final List<Item> ITEMS = List.of(
            new Item("Intro", List.of("let_the_games_begin")),
            new Item("Intro (rules)", List.of("intro")),
            new Item("Difficulty", List.of("easy")),
            new Item("Difficulty", List.of("normal")),
            new Item("Difficulty", List.of("hard")),
            new Item("Difficulty", List.of("nightmare")),
            new Item("Real command", List.of("prefix_simon_says", "cmd_jump")),
            new Item("Fake command (EASY)", List.of("prefix_limon_says", "cmd_sneak")),
            new Item("Fake command (NORMAL)", List.of("prefix_simon_said", "cmd_look_up")),
            new Item("Fake command (HARD)", List.of("prefix_captain_simon_says", "cmd_jump")),
            new Item("Colour command", List.of("prefix_simon_says", "cmd_stand_on_red")),
            new Item("Freeze", List.of("prefix_simon_says", "cmd_freeze")),
            new Item("Compound", List.of("prefix_simon_says", "cmd_look_down", SimonVoiceLibrary.AND, "cmd_sneak")),
            new Item("Sequence", List.of("cmd_jump", SimonVoiceLibrary.THEN, "cmd_punch")),
            new Item("Memory", List.of("prefix_simon_says", "cmd_remember_blue")),
            new Item("Judgement", List.of("correct")),
            new Item("Judgement", List.of("wrong")),
            new Item("Judgement", List.of("too_slow")),
            new Item("Elimination", List.of("eliminated")),
            new Item("Final round", List.of("final_round")),
            new Item("Winner", List.of("you_win")));

    private final ArcadeCore core;
    private final Map<UUID, Integer> position = new HashMap<>();

    public SimonVoiceReview(ArcadeCore core) {
        this.core = core;
    }

    /** {@code [next|back|replay|all|<line>]}; nothing (or next) plays the next step. */
    public void handle(Player player, String arg) {
        String a = arg == null ? "next" : arg.toLowerCase(Locale.ROOT);
        int at = position.getOrDefault(player.getUniqueId(), -1);
        switch (a) {
            case "next" -> play(player, Math.floorMod(at + 1, ITEMS.size()));
            case "back" -> play(player, Math.floorMod(at - 1, ITEMS.size()));
            case "replay" -> play(player, Math.max(0, at));
            case "all" -> {
                long delay = 0;
                for (int i = 0; i < ITEMS.size(); i++) {
                    int index = i;
                    Bukkit.getScheduler().runTaskLater(core.plugin(), () -> {
                        if (player.isOnline()) {
                            play(player, index);
                        }
                    }, delay);
                    delay += length(ITEMS.get(i).tokens()) + 20;
                }
            }
            default -> {
                if (!SimonVoiceLibrary.has(a)) {
                    player.sendMessage(Component.text("[QA] No Simon line '" + a + "'. Lines: "
                            + "resourcepack/simon-voice-lines.json; or next | back | replay | all", NamedTextColor.RED));
                    return;
                }
                speak(player, new Item("Line", List.of(a)), -1);
            }
        }
    }

    private void play(Player player, int index) {
        position.put(player.getUniqueId(), index);
        speak(player, ITEMS.get(index), index);
    }

    private int length(List<String> tokens) {
        SoundService sounds = core.sounds();
        int total = 0;
        for (String token : tokens) {
            total += Math.max(4, sounds.duration("voice." + token)) + 1;
        }
        return total;
    }

    private void speak(Player player, Item item, int index) {
        SoundService sounds = core.sounds();
        String head = index >= 0 ? "[" + (index + 1) + "/" + ITEMS.size() + "] " + item.label() : item.label();
        player.sendMessage(Component.text("[QA] Simon voice " + head + ": ", NamedTextColor.GOLD)
                .append(Component.text(SimonVoiceLibrary.spokenText(item.tokens()), NamedTextColor.WHITE)
                        .decorate(TextDecoration.BOLD)));
        boolean pack = sounds.hasPack(player);
        long delay = 0;
        for (String token : item.tokens()) {
            String id = "voice." + token;
            SoundCue cue = sounds.cue(id);
            int ticks = sounds.duration(id);
            String key = cue == null || cue.packSound() == null ? "-" : cue.packSound().asString();
            String file = key.startsWith("arcade:") ? "sounds/" + key.substring(8).replace('.', '/') + ".ogg" : "-";
            player.sendMessage(Component.text(String.format(Locale.ROOT,
                    "  %s -> %s (%s), %d ticks (%.2f s), %s: \"%s\"", id, key, file, ticks, ticks / 20.0,
                    pack ? "you hear the pack's voice" : "you hear the vanilla fallback (no pack)",
                    SimonVoiceLibrary.lines().get(token)), NamedTextColor.GRAY));
            Bukkit.getScheduler().runTaskLater(core.plugin(), () -> {
                if (player.isOnline()) {
                    sounds.play(player, id);
                }
            }, delay);
            delay += Math.max(4, ticks) + 1;
        }
    }
}
