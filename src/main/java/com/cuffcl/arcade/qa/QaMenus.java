package com.cuffcl.arcade.qa;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.fx.SoundCue;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.game.QaRequest;
import com.cuffcl.arcade.ui.menu.ItemBuilder;
import com.cuffcl.arcade.ui.menu.Menu;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** The staff QA menus: main screen, game picker, sound tester, Simon Says screen, effects comparison. */
public final class QaMenus {

    private QaMenus() {
    }

    private static Component title(String text) {
        return Component.text(text, NamedTextColor.GOLD).decorate(TextDecoration.BOLD);
    }

    private static Component name(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    private static Component lore(String text) {
        return Component.text(text, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false);
    }

    /** ARCADE QA. */
    public static final class Main extends Menu {
        private final ArcadeCore core;
        private final QaService qa;

        public Main(ArcadeCore core, QaService qa) {
            super(4, title("ARCADE QA"));
            this.core = core;
            this.qa = qa;
        }

        @Override
        protected void render() {
            button(10, Material.ENDER_EYE, "Cinematics", "Play every intro, one by one", c -> pick(c.player(), QaRequest.Kind.CINEMATIC));
            button(11, Material.SKELETON_SKULL, "Eliminations", "Signature elimination effects", c -> pick(c.player(), QaRequest.Kind.ELIMINATION));
            button(12, Material.CLOCK, "Overtime", "Overtime banners and transitions", c -> pick(c.player(), QaRequest.Kind.OVERTIME));
            button(13, Material.GOLD_BLOCK, "Victories", "Victory animation and results (nothing paid)", c -> pick(c.player(), QaRequest.Kind.VICTORY));
            button(14, Material.NOTE_BLOCK, "Sounds", "Resource pack and fallback sounds", c -> new Sounds(core, qa).open(c.player()));
            button(15, Material.SKELETON_SKULL, "Simon Says", "Typewriter, commands, debug", c -> new Simon(core, qa).open(c.player()));
            button(16, Material.BLAZE_POWDER, "Effects comparison", "Same seed on LOW / NORMAL / HIGH", c -> new Picker(core, qa, QaRequest.Kind.EFFECTS).open(c.player()));
            button(19, Material.GRAY_DYE, "Effects LOW", "Render previews on LOW", c -> qa.setViewProfile(c.player(), EffectsProfile.LOW));
            button(20, Material.LIME_DYE, "Effects NORMAL", "Render previews on NORMAL", c -> qa.setViewProfile(c.player(), EffectsProfile.NORMAL));
            button(21, Material.MAGENTA_DYE, "Effects HIGH", "Render previews on HIGH", c -> qa.setViewProfile(c.player(), EffectsProfile.HIGH));
            button(23, Material.IRON_SWORD, "Test Game", "Play one game alone with QA overlays", c -> pick(c.player(), QaRequest.Kind.GAME));
            button(24, Material.DIAMOND_SWORD, "Test All Games", "All 11 games, NEXT between them", c -> {
                c.player().closeInventory();
                qa.begin(c.player(), QaRequest.Kind.GAME, qa.resolveGames("all"), null, null, false);
            });
            button(22, Material.ENDER_PEARL, "Full Player Run", "Loading, intro, countdown, game, overtime, victory", c -> pick(c.player(), QaRequest.Kind.FULL));
            button(25, Material.SPONGE, "Cleanup", "Remove orphaned arcade entities only", c -> {
                int removed = qa.cleanupOrphans();
                c.player().sendMessage(core.messages().prefixed("qa.cleaned", Messages.ph("count", removed)));
            });
            button(31, Material.BARRIER, "Exit QA", "Stop the current preview", c -> {
                c.player().closeInventory();
                if (qa.hasRun(c.player())) {
                    qa.stop(c.player());
                }
            });
        }

        private void pick(Player player, QaRequest.Kind kind) {
            new Picker(core, qa, kind).open(player);
        }

        private void button(int slot, Material icon, String label, String hint, Consumer<Click> action) {
            set(slot, ItemBuilder.of(icon).name(name(label, NamedTextColor.YELLOW)).lore(lore(hint)).build(), action);
        }
    }

    /** Chooses a game (or all games) for a preview kind. */
    public static final class Picker extends Menu {
        private final ArcadeCore core;
        private final QaService qa;
        private final QaRequest.Kind kind;

        public Picker(ArcadeCore core, QaService qa, QaRequest.Kind kind) {
            super(3, title("QA " + kind.name()));
            this.core = core;
            this.qa = qa;
            this.kind = kind;
        }

        @Override
        protected void render() {
            int slot = 0;
            for (GameDefinition d : core.games().all()) {
                String id = d.id();
                set(slot++, ItemBuilder.of(d.icon()).name(name(d.displayName(), NamedTextColor.YELLOW)).lore(lore(id)).build(), c -> {
                    c.player().closeInventory();
                    if (kind == QaRequest.Kind.EFFECTS) {
                        new Effects(core, qa, id).open(c.player());
                    } else {
                        qa.begin(c.player(), kind, List.of(id), null, null, false);
                    }
                });
            }
            if (kind != QaRequest.Kind.EFFECTS) {
                set(22, ItemBuilder.of(Material.NETHER_STAR).name(name("ALL GAMES", NamedTextColor.GOLD))
                        .lore(lore("One after another, NEXT between them")).build(), c -> {
                    c.player().closeInventory();
                    qa.begin(c.player(), kind, qa.resolveGames("all"), null, null, false);
                });
            }
            set(26, ItemBuilder.of(Material.ARROW).name(name("Back", NamedTextColor.GRAY)).build(),
                    c -> new Main(core, qa).open(c.player()));
        }
    }

    /** LOW / NORMAL / HIGH with the same seed, so the same moments are compared. */
    public static final class Effects extends Menu {
        private final ArcadeCore core;
        private final QaService qa;
        private final String game;

        public Effects(ArcadeCore core, QaService qa, String game) {
            super(1, title("QA EFFECTS " + game));
            this.core = core;
            this.qa = qa;
            this.game = game;
        }

        @Override
        protected void render() {
            int slot = 2;
            for (EffectsProfile p : EffectsProfile.values()) {
                set(slot, ItemBuilder.of(p == EffectsProfile.LOW ? Material.GRAY_DYE : p == EffectsProfile.NORMAL
                        ? Material.LIME_DYE : Material.MAGENTA_DYE).name(name(p.name(), NamedTextColor.YELLOW))
                        .lore(lore("Elimination, overtime and victory, same seed")).build(), c -> {
                    c.player().closeInventory();
                    qa.begin(c.player(), QaRequest.Kind.EFFECTS, List.of(game), null, p, true);
                });
                slot += 2;
            }
            set(8, ItemBuilder.of(Material.ARROW).name(name("Back", NamedTextColor.GRAY)).build(),
                    c -> new Picker(core, qa, QaRequest.Kind.EFFECTS).open(c.player()));
        }
    }

    /** Sound tester: categories, then the sounds of a category. */
    public static final class Sounds extends Menu {
        private final ArcadeCore core;
        private final QaService qa;
        private final String category;
        private final int page;

        public Sounds(ArcadeCore core, QaService qa) {
            this(core, qa, null, 0);
        }

        Sounds(ArcadeCore core, QaService qa, String category, int page) {
            super(6, title(category == null ? "QA SOUNDS" : "QA SOUNDS " + category));
            this.core = core;
            this.qa = qa;
            this.category = category;
            this.page = page;
        }

        @Override
        protected void render() {
            if (category == null) {
                int slot = 19;
                for (String c : QaService.CATEGORIES) {
                    int count = qa.soundsIn(c).size();
                    set(slot++, ItemBuilder.of(Material.JUKEBOX).name(name(c, NamedTextColor.YELLOW))
                            .lore(lore(count + " sounds")).build(), click -> new Sounds(core, qa, c, 0).open(click.player()));
                }
                set(49, ItemBuilder.of(Material.ARROW).name(name("Back", NamedTextColor.GRAY)).build(),
                        click -> new Main(core, qa).open(click.player()));
                return;
            }
            List<String> ids = qa.soundsIn(category);
            int from = page * 45;
            for (int i = from; i < Math.min(ids.size(), from + 45); i++) {
                String id = ids.get(i);
                SoundCue cue = core.sounds().cue(id);
                String status = qa.status(id);
                Material icon = switch (status) {
                    case "CUSTOM AVAILABLE" -> Material.JUKEBOX;
                    case "MISSING" -> Material.BARRIER;
                    default -> Material.NOTE_BLOCK;
                };
                set(i - from, ItemBuilder.of(icon)
                        .name(name(id, NamedTextColor.YELLOW))
                        .lore(List.of(lore(status + " • " + cue.priority().name().toLowerCase(Locale.ROOT)),
                                lore("custom: " + (cue.packSound() == null ? "-" : cue.packSound().asString())),
                                lore("fallback: " + cue.fallback().asString()),
                                lore("length: " + core.sounds().duration(id) + " ticks"),
                                Component.text("[OPEN]", NamedTextColor.GREEN).decoration(TextDecoration.ITALIC, false)))
                        .build(), click -> new SoundDetail(core, qa, id, category, page).open(click.player()));
            }
            if (page > 0) {
                set(45, ItemBuilder.of(Material.ARROW).name(name("Previous", NamedTextColor.GRAY)).build(),
                        click -> new Sounds(core, qa, category, page - 1).open(click.player()));
            }
            if (from + 45 < ids.size()) {
                set(53, ItemBuilder.of(Material.ARROW).name(name("Next", NamedTextColor.GRAY)).build(),
                        click -> new Sounds(core, qa, category, page + 1).open(click.player()));
            }
            set(49, ItemBuilder.of(Material.ARROW).name(name("Categories", NamedTextColor.GRAY)).build(),
                    click -> new Sounds(core, qa).open(click.player()));
        }
    }

    /** One sound: play custom or fallback, replay, volume and pitch tests. */
    public static final class SoundDetail extends Menu {
        private final ArcadeCore core;
        private final QaService qa;
        private final String id;
        private final String category;
        private final int page;

        SoundDetail(ArcadeCore core, QaService qa, String id, String category, int page) {
            super(3, title("QA SOUND " + id));
            this.core = core;
            this.qa = qa;
            this.id = id;
            this.category = category;
            this.page = page;
        }

        @Override
        protected void render() {
            SoundCue cue = core.sounds().cue(id);
            boolean hasCustom = cue.packSound() != null;
            set(4, ItemBuilder.of(Material.PAPER).name(name(id, NamedTextColor.YELLOW))
                    .lore(List.of(lore(qa.status(id)), lore("custom: " + (hasCustom ? cue.packSound().asString() : "-")),
                            lore("fallback: " + cue.fallback().asString()),
                            lore("volume " + cue.volume() + " • pitch " + cue.pitch() + " • " + cue.priority()),
                            lore("your pack: " + (viewerOrNull() == null ? "?"
                                    : core.sounds().hasPack(viewerOrNull()) ? "loaded" : "not loaded"))))
                    .build(), null);
            set(10, ItemBuilder.of(hasCustom ? Material.JUKEBOX : Material.GRAY_DYE)
                    .name(name("PLAY CUSTOM", hasCustom ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY))
                    .lore(lore(hasCustom ? cue.packSound().asString() : "no custom sound")).build(),
                    click -> qa.playSound(click.player(), id, false, true));
            set(11, ItemBuilder.of(Material.NOTE_BLOCK).name(name("PLAY FALLBACK", NamedTextColor.AQUA))
                    .lore(lore(cue.fallback().asString())).build(), click -> qa.playSound(click.player(), id, true, false));
            set(12, ItemBuilder.of(Material.REPEATER).name(name("REPLAY", NamedTextColor.YELLOW)).build(),
                    click -> qa.replaySound(click.player()));
            set(14, ItemBuilder.of(Material.BELL).name(name("VOLUME TEST", NamedTextColor.GOLD))
                    .lore(lore("quiet, configured, loud")).build(), click -> qa.sweepSound(click.player(), id, hasCustom, true));
            set(15, ItemBuilder.of(Material.AMETHYST_SHARD).name(name("PITCH TEST", NamedTextColor.LIGHT_PURPLE))
                    .lore(lore("low, configured, high")).build(), click -> qa.sweepSound(click.player(), id, hasCustom, false));
            set(22, ItemBuilder.of(Material.ARROW).name(name("Back", NamedTextColor.GRAY)).build(),
                    click -> new Sounds(core, qa, category, page).open(click.player()));
        }

        private Player viewerOrNull() {
            return getInventory().getViewers().isEmpty() ? null
                    : (Player) getInventory().getViewers().get(0);
        }
    }

    /** Simon Says QA screen. */
    public static final class Simon extends Menu {
        private final ArcadeCore core;
        private final QaService qa;

        public Simon(ArcadeCore core, QaService qa) {
            super(4, title("QA SIMON SAYS"));
            this.core = core;
            this.qa = qa;
        }

        @Override
        protected void render() {
            kind(10, Material.ENDER_EYE, "Intro", QaRequest.Kind.CINEMATIC);
            mode(11, Material.PAPER, "Basic Command", "basic");
            mode(12, Material.REDSTONE, "Fake Command", "fake");
            mode(13, Material.FEATHER, "Fast Command", "fast");
            mode(14, Material.IRON_CHAIN, "Compound Command", "compound");
            mode(15, Material.BOOK, "Memory Command", "memory");
            mode(16, Material.WHITE_WOOL, "Color Command", "color");
            mode(19, Material.WITHER_SKELETON_SKULL, "Final Round", "final");
            mode(20, Material.BARRIER, "Wrong Answer", "wrong");
            kind(21, Material.GOLD_BLOCK, "Victory", QaRequest.Kind.VICTORY);
            mode(22, Material.COMPARATOR, "Random 20 Commands", "random");
            set(23, ItemBuilder.of(Material.GOAT_HORN).name(name("Voice Review", NamedTextColor.YELLOW))
                    .lore(lore("/minigame qa simon voice all")).build(), c -> {
                        c.player().closeInventory();
                        c.player().performCommand("minigame qa simon voice all");
                    });
            mode(24, Material.LIME_CONCRETE, "Difficulty 1", "difficulty-1");
            mode(25, Material.YELLOW_CONCRETE, "Difficulty 2", "difficulty-2");
            mode(33, Material.ORANGE_CONCRETE, "Difficulty 3", "difficulty-3");
            mode(34, Material.RED_CONCRETE, "Difficulty 4", "difficulty-4");
            set(31, ItemBuilder.of(Material.ARROW).name(name("Back", NamedTextColor.GRAY)).build(),
                    c -> new Main(core, qa).open(c.player()));
        }

        private void mode(int slot, Material icon, String label, String mode) {
            set(slot, ItemBuilder.of(icon).name(name(label, NamedTextColor.YELLOW)).lore(lore("/minigame qa simon " + mode)).build(),
                    c -> {
                        c.player().closeInventory();
                        qa.begin(c.player(), QaRequest.Kind.SIMON, List.of("simon_says"), mode, null, false);
                    });
        }

        private void kind(int slot, Material icon, String label, QaRequest.Kind kind) {
            set(slot, ItemBuilder.of(icon).name(name(label, NamedTextColor.YELLOW)).build(), c -> {
                c.player().closeInventory();
                qa.begin(c.player(), kind, List.of("simon_says"), null, null, false);
            });
        }
    }
}
