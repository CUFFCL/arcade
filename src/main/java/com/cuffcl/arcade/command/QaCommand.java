package com.cuffcl.arcade.command;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.QaRequest;
import com.cuffcl.arcade.game.games.simonsays.challenge.SimonVoiceLibrary;
import com.cuffcl.arcade.qa.QaMenus;
import com.cuffcl.arcade.qa.QaService;
import com.cuffcl.arcade.qa.SimonVoiceReview;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** {@code /minigame qa ...}: staff-only visual QA previews (staging and development). */
final class QaCommand implements SubCommand {

    static final List<String> SIMON_MODES = List.of("basic", "freeze", "fake", "fast", "compound", "memory", "color", "final",
            "wrong", "random", "difficulty-1", "difficulty-2", "difficulty-3", "difficulty-4", "intro", "victory");
    private static final List<String> ACTIONS = List.of("cinematic", "elimination", "overtime", "victory", "effects",
            "sounds", "sound", "simon", "game", "full", "entities", "cleanup", "next", "replay", "stop", "exit", "report", "help");
    /** {@code /minigame qa help}: every QA command in one place. */
    static final List<String> HELP = List.of(
            "/minigame qa - the QA menu (help: this list)",
            "/minigame qa cinematic|elimination|overtime|victory [game|all] - preview one effect",
            "/minigame qa game|full <game> - play a game alone (full: loading to victory)",
            "/minigame qa effects <game> [low|normal|high] - one seed on every effects level",
            "/minigame qa sounds | sound <id|key> [custom|fallback] [volume] [pitch]",
            "/minigame qa simon <mode> - " + String.join(", ", SIMON_MODES),
            "/minigame qa simon voice [next|back|replay|all|<line>] - hear Simon's lines with key, file and length",
            "/minigame qa next | replay | stop - step or leave the current preview",
            "/minigame qa entities | cleanup - list or remove orphaned arcade entities",
            "/minigame qa report <text> - write what looks wrong to the QA log");

    static List<String> actions() {
        return ACTIONS;
    }

    private final ArcadeCore core;
    private final QaService qa;
    private final SimonVoiceReview voiceReview;

    QaCommand(ArcadeCore core, QaService qa) {
        this.core = core;
        this.qa = qa;
        this.voiceReview = new SimonVoiceReview(core);
    }

    @Override
    public String name() {
        return "qa";
    }

    @Override
    public String permission() {
        return Permissions.QA;
    }

    @Override
    public boolean playerOnly() {
        return true;
    }

    @Override
    public void execute(CommandSender sender, String[] args) {
        Player player = (Player) sender;
        Messages m = core.messages();
        if (args.length == 0) {
            new QaMenus.Main(core, qa).open(player);
            return;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        String target = args.length > 1 ? args[1] : null;
        switch (action) {
            case "cinematic", "cinematics" -> preview(player, QaRequest.Kind.CINEMATIC, target);
            case "elimination", "eliminations" -> preview(player, QaRequest.Kind.ELIMINATION, target);
            case "overtime" -> preview(player, QaRequest.Kind.OVERTIME, target);
            case "victory", "victories" -> preview(player, QaRequest.Kind.VICTORY, target);
            case "game" -> preview(player, QaRequest.Kind.GAME, target);
            case "full" -> preview(player, QaRequest.Kind.FULL, target);
            case "effects" -> effects(player, args);
            case "sounds" -> new QaMenus.Sounds(core, qa).open(player);
            case "sound" -> {
                if (target == null) {
                    player.sendMessage(m.prefixed("command.usage", Messages.ph("usage",
                            "/minigame qa sound <id|key> [custom|fallback] [volume] [pitch]")));
                    return;
                }
                if (target.equalsIgnoreCase("replay")) {
                    qa.replaySound(player);
                    return;
                }
                String mode = args.length > 2 ? args[2].toLowerCase(Locale.ROOT) : "";
                Float volume = args.length > 3 ? parseFloat(args[3], 0.05f, 4f) : null;
                Float pitch = args.length > 4 ? parseFloat(args[4], 0.5f, 2f) : null;
                qa.playSound(player, target, mode.equals("fallback"), mode.equals("pack") || mode.equals("custom"),
                        volume, pitch);
            }
            case "simon" -> {
                if (target != null && target.equalsIgnoreCase("voice")) {
                    // listen to Simon's narration without a match (next | back | replay | all | <line>)
                    voiceReview.handle(player, args.length > 2 ? args[2] : null);
                } else {
                    simon(player, target);
                }
            }
            case "help" -> HELP.forEach(line -> player.sendMessage(Component.text(line, NamedTextColor.GRAY)));
            case "entities" -> qa.listEntities(player);
            case "cleanup" -> player.sendMessage(m.prefixed("qa.cleaned", Messages.ph("count", qa.cleanupOrphans())));
            case "next" -> qa.next(player);
            case "replay" -> qa.replay(player);
            case "stop", "exit" -> qa.stop(player);
            case "report" -> {
                if (args.length < 2) {
                    player.sendMessage(m.prefixed("command.usage", Messages.ph("usage", "/minigame qa report <what looks wrong>")));
                    return;
                }
                qa.report(player, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
            }
            default -> player.sendMessage(m.prefixed("command.unknown-subcommand", Messages.ph("input", args[0])));
        }
    }

    private void preview(Player player, QaRequest.Kind kind, String target) {
        if (target == null) {
            new QaMenus.Picker(core, qa, kind).open(player);
            return;
        }
        qa.begin(player, kind, qa.resolveGames(target), null, null, false);
    }

    private void effects(Player player, String[] args) {
        if (args.length < 2) {
            new QaMenus.Picker(core, qa, QaRequest.Kind.EFFECTS).open(player);
            return;
        }
        List<String> games = qa.resolveGames(args[1]);
        if (games.size() != 1) {
            player.sendMessage(core.messages().prefixed("qa.unknown-game"));
            return;
        }
        if (args.length < 3) {
            new QaMenus.Effects(core, qa, games.get(0)).open(player);
            return;
        }
        EffectsProfile profile;
        try {
            profile = EffectsProfile.valueOf(args[2].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            player.sendMessage(core.messages().prefixed("command.usage",
                    Messages.ph("usage", "/minigame qa effects <game> <low|normal|high>")));
            return;
        }
        qa.begin(player, QaRequest.Kind.EFFECTS, games, null, profile, true);
    }

    private void simon(Player player, String mode) {
        if (mode == null) {
            new QaMenus.Simon(core, qa).open(player);
            return;
        }
        String m = mode.toLowerCase(Locale.ROOT);
        switch (m) {
            case "intro" -> qa.begin(player, QaRequest.Kind.CINEMATIC, List.of("simon_says"), null, null, false);
            case "victory" -> qa.begin(player, QaRequest.Kind.VICTORY, List.of("simon_says"), null, null, false);
            default -> {
                if (!SIMON_MODES.contains(m)) {
                    player.sendMessage(core.messages().prefixed("command.usage",
                            Messages.ph("usage", "/minigame qa simon <" + String.join("|", SIMON_MODES) + ">")));
                    return;
                }
                qa.begin(player, QaRequest.Kind.SIMON, List.of("simon_says"), m, null, false);
            }
        }
    }

    @Override
    public List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1) {
            return ACTIONS;
        }
        if (args.length == 2) {
            String action = args[0].toLowerCase(Locale.ROOT);
            List<String> games = new ArrayList<>();
            for (GameDefinition d : core.games().all()) {
                games.add(d.id().replace("_", ""));
            }
            return switch (action) {
                case "cinematic", "elimination", "overtime", "victory", "game", "full" -> {
                    games.add("all");
                    yield games;
                }
                case "effects" -> games;
                case "simon" -> {
                    List<String> modes = new ArrayList<>(SIMON_MODES);
                    modes.add("voice");
                    yield modes;
                }
                case "sound" -> new ArrayList<>(core.sounds().ids());
                default -> List.of();
            };
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("effects")) {
            return List.of("low", "normal", "high");
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("simon") && args[1].equalsIgnoreCase("voice")) {
            List<String> out = new ArrayList<>(List.of("next", "back", "replay", "all"));
            out.addAll(SimonVoiceLibrary.lines().keySet());
            return out;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("sound")) {
            return List.of("pack", "fallback");
        }
        return List.of();
    }

    private static Float parseFloat(String raw, float min, float max) {
        try {
            float v = Float.parseFloat(raw);
            return Float.isFinite(v) ? Math.max(min, Math.min(max, v)) : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
