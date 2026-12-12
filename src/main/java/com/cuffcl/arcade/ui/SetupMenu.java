package com.cuffcl.arcade.ui;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaSize;
import com.cuffcl.arcade.arena.ValidationReport;
import com.cuffcl.arcade.arena.setup.SetupService;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.ui.menu.ItemBuilder;
import com.cuffcl.arcade.ui.menu.Menu;
import java.util.Locale;
import java.util.function.BiConsumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** The {@code /minigame setup} staff menu and its arena/game pickers. */
public final class SetupMenu extends Menu {

    /** What clicking an arena in the arena list does. */
    public enum Mode { EDIT, VALIDATE, TEST, CLONE, TOGGLE, DELETE, SIZE }

    private final ArcadeCore core;
    private final SetupService setup;
    private final BiConsumer<Player, Arena> tester;

    public SetupMenu(ArcadeCore core, SetupService setup, BiConsumer<Player, Arena> tester) {
        super(3, core.messages().get("setup-menu.title"));
        this.core = core;
        this.setup = setup;
        this.tester = tester;
    }

    @Override
    protected void render() {
        Messages m = core.messages();
        set(10, ItemBuilder.of(Material.EMERALD).name(m.get("setup-menu.create")).lore(m.lines("setup-menu.create-lore")).build(),
                click -> new GamePicker().open(click.player()));
        set(11, ItemBuilder.of(Material.WRITABLE_BOOK).name(m.get("setup-menu.edit")).lore(m.lines("setup-menu.edit-lore")).build(),
                click -> new ArenaList(Mode.EDIT).open(click.player()));
        set(12, ItemBuilder.of(Material.SPYGLASS).name(m.get("setup-menu.validate")).lore(m.lines("setup-menu.validate-lore")).build(),
                click -> new ArenaList(Mode.VALIDATE).open(click.player()));
        set(13, ItemBuilder.of(Material.TARGET).name(m.get("setup-menu.test")).lore(m.lines("setup-menu.test-lore")).build(),
                click -> new ArenaList(Mode.TEST).open(click.player()));
        set(14, ItemBuilder.of(Material.STRUCTURE_VOID).name(m.get("setup-menu.clone")).lore(m.lines("setup-menu.clone-lore")).build(),
                click -> new ArenaList(Mode.CLONE).open(click.player()));
        set(15, ItemBuilder.of(Material.LEVER).name(m.get("setup-menu.toggle")).lore(m.lines("setup-menu.toggle-lore")).build(),
                click -> new ArenaList(Mode.TOGGLE).open(click.player()));
        set(16, ItemBuilder.of(Material.LAVA_BUCKET).name(m.get("setup-menu.delete")).lore(m.lines("setup-menu.delete-lore")).build(),
                click -> new ArenaList(Mode.DELETE).open(click.player()));
        set(21, ItemBuilder.of(Material.SLIME_BLOCK).name(m.get("setup-menu.sizes")).lore(m.lines("setup-menu.sizes-lore")).build(),
                click -> new ArenaList(Mode.SIZE).open(click.player()));
        set(22, ItemBuilder.of(Material.BLAZE_ROD).name(m.get("setup-menu.wand")).lore(m.lines("setup-menu.wand-lore")).build(),
                click -> {
                    click.player().closeInventory();
                    setup.giveWand(click.player());
                });
    }

    /** Lists registered games; clicking one prepares the create command. */
    final class GamePicker extends Menu {
        GamePicker() {
            super(3, core.messages().get("setup-menu.pick-game"));
        }

        @Override
        protected void render() {
            int slot = 0;
            for (GameDefinition def : core.games().all()) {
                if (slot >= 27) {
                    break;
                }
                set(slot++, ItemBuilder.of(def.icon()).name(core.messages().get("games." + def.id() + ".title"))
                        .lore(core.messages().lines("setup-menu.pick-game-lore", Messages.ph("game", def.id()),
                                Messages.ph("arenas", core.arenas().forGame(def.id()).size())))
                        .build(), click -> {
                            click.player().closeInventory();
                            click.player().sendMessage(core.messages().prefixed("setup-menu.type-id",
                                    Messages.ph("game", def.id()))
                                    .clickEvent(ClickEvent.suggestCommand(
                                            "/minigame setup create " + def.id() + " ")));
                        });
            }
        }
    }

    /** Lists arenas and applies the mode's action on click. */
    final class ArenaList extends Menu {
        private final Mode mode;

        ArenaList(Mode mode) {
            super(6, core.messages().get("setup-menu.arenas-title", Messages.ph("mode", mode.name())));
            this.mode = mode;
        }

        @Override
        protected void render() {
            Messages m = core.messages();
            int slot = 0;
            for (Arena arena : core.arenas().all()) {
                if (slot >= 45) {
                    break;
                }
                ValidationReport report = core.arenas().validate(arena);
                Material icon = !arena.enabled() ? Material.GRAY_CONCRETE
                        : report.isValid() ? Material.LIME_CONCRETE : Material.RED_CONCRETE;
                set(slot++, ItemBuilder.of(icon).name(Component.text(arena.id()))
                        .lore(m.lines("setup-menu.arena-lore", Messages.ph("game", arena.gameId()),
                                Messages.ph("world", arena.worldName()),
                                Messages.ph("enabled", arena.enabled() ? "yes" : "no"),
                                Messages.ph("valid", report.isValid() ? "yes" : "no (" + report.failures().size() + " problem(s))"),
                                Messages.ph("size", arena.profile().size().name()),
                                Messages.ph("capacity", core.arenas().capacityOf(arena).min() + "-" + core.arenas().capacityOf(arena).max()),
                                Messages.ph("availability", core.arenas().isInUse(arena.id()) ? "in use" : "free"),
                                Messages.ph("action", mode.name().toLowerCase(Locale.ROOT))))
                        .build(), click -> act(click, arena, report));
            }
            set(49, ItemBuilder.of(Material.ARROW).name(m.get("menu.back")).build(),
                    click -> SetupMenu.this.open(click.player()));
        }

        private void act(Click click, Arena arena, ValidationReport report) {
            Player player = click.player();
            Messages m = core.messages();
            switch (mode) {
                case EDIT -> {
                    player.closeInventory();
                    setup.edit(player, arena);
                }
                case VALIDATE -> {
                    player.closeInventory();
                    setup.printReport(player, report);
                }
                case TEST -> {
                    player.closeInventory();
                    tester.accept(player, arena);
                }
                case CLONE -> {
                    player.closeInventory();
                    player.sendMessage(m.prefixed("setup-menu.clone-hint", Messages.ph("arena", arena.id()))
                            .clickEvent(ClickEvent.suggestCommand(
                                    "/minigame setup clone " + arena.id() + " ")));
                }
                case TOGGLE -> {
                    if (!arena.enabled() && !report.isValid()) {
                        player.sendMessage(m.prefixed("setup.cannot-enable"));
                        return;
                    }
                    core.arenas().put(arena.withEnabled(!arena.enabled()));
                    core.arenas().save();
                    refresh();
                }
                case SIZE -> {
                    // left click: next size. Capacity by command, because a menu is a poor place to type numbers.
                    var sizes = ArenaSize.values();
                    var next = sizes[(arena.profile().size().ordinal() + 1) % sizes.length];
                    core.arenas().put(arena.withProfile(arena.profile().withSize(next)));
                    core.arenas().save();
                    refresh();
                }
                case DELETE -> {
                    if (!click.isShift()) {
                        player.sendMessage(m.prefixed("setup-menu.delete-confirm", Messages.ph("arena", arena.id())));
                        return;
                    }
                    if (core.arenas().isInUse(arena.id())) {
                        player.sendMessage(m.prefixed("setup.arena-busy", Messages.ph("arena", arena.id())));
                        return;
                    }
                    core.arenas().remove(arena.id());
                    core.arenas().save();
                    player.sendMessage(m.prefixed("setup.deleted", Messages.ph("arena", arena.id())));
                    refresh();
                }
                default -> throw new IllegalStateException();
            }
        }
    }
}
