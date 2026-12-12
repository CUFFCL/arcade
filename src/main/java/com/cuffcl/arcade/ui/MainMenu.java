package com.cuffcl.arcade.ui;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.queue.QueueService;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.GameSession;
import com.cuffcl.arcade.stats.StreakPolicy;
import com.cuffcl.arcade.storage.ProfileData;
import com.cuffcl.arcade.ui.menu.ItemBuilder;
import com.cuffcl.arcade.ui.menu.Menu;
import java.util.Optional;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** The player facing {@code /minigames} menu: current/next event, stats, streak, tokens, settings. */
public final class MainMenu extends Menu {

    private final ArcadeCore core;
    private final QueueService queue;
    private final EventScheduler scheduler;
    private final Player viewer;

    public MainMenu(ArcadeCore core, QueueService queue, EventScheduler scheduler, Player viewer) {
        super(5, core.messages().get("menu.title"));
        this.core = core;
        this.queue = queue;
        this.scheduler = scheduler;
        this.viewer = viewer;
    }

    private static ItemStack filler() {
        return ItemBuilder.of(Material.BLACK_STAINED_GLASS_PANE).name(Component.space()).build();
    }

    @Override
    protected void render() {
        Messages m = core.messages();
        ProfileData profile = core.profiles().get(viewer);
        Optional<GameSession> open = core.sessions().openQueue(null);
        if (open.isPresent()) {
            GameSession s = open.get();
            set(11, ItemBuilder.of(s.definition().icon())
                    .name(m.get("menu.current-name", Messages.ph("game", s.displayName())))
                    .lore(m.lines("menu.current-lore", Messages.ph("seconds", s.secondsUntilStart()),
                            Messages.ph("joined", s.queued().size()), Messages.ph("max", s.maxPlayers()),
                            Messages.comp("tagline", m.get("games." + s.gameId() + ".tagline"))))
                    .glow(true).build(), click -> {
                        click.player().closeInventory();
                        queue.join(click.player(), s.gameId());
                    });
        } else {
            set(11, ItemBuilder.of(Material.GRAY_DYE).name(m.get("menu.no-event-name"))
                    .lore(m.lines("menu.no-event-lore")).build());
        }
        set(13, ItemBuilder.of(Material.CLOCK).name(m.get("menu.next-name"))
                .lore(scheduler.automaticEnabled()
                        ? m.lines("menu.next-lore", Messages.ph("minutes", scheduler.minutesUntilNext()))
                        : m.lines("menu.next-lore-paused")).build());
        int winRate = profile.gamesPlayed == 0 ? 0 : Math.round(profile.wins * 100f / profile.gamesPlayed);
        set(15, ItemBuilder.of(Material.NETHER_STAR).name(m.get("menu.stats-name"))
                .lore(m.lines("menu.stats-lore", Messages.ph("games", profile.gamesPlayed), Messages.ph("wins", profile.wins),
                        Messages.ph("top3", profile.top3), Messages.ph("winrate", winRate))).build(),
                click -> new GameStatsMenu(core, click.player(), this).open(click.player()));
        int streak = StreakPolicy.current(profile, System.currentTimeMillis(), core.config().current().rewards().streak());
        int bonus = core.config().current().rewards().streak().bonusFor(streak + 1);
        set(29, ItemBuilder.of(Material.BLAZE_POWDER).name(m.get("menu.streak-name"))
                .lore(m.lines("menu.streak-lore", Messages.ph("streak", streak), Messages.ph("bonus", bonus),
                        Messages.ph("mystery", core.config().current().rewards().streak().mysteryAt()))).build());
        set(31, ItemBuilder.of(Material.SUNFLOWER).name(m.get("menu.tokens-name"))
                .lore(m.lines("menu.tokens-lore", Messages.ph("tokens", profile.tokens))).build());
        set(33, ItemBuilder.of(Material.FILLED_MAP).name(m.get("menu.games-name"))
                .lore(m.lines("menu.games-lore")).build(),
                click -> new GameStatsMenu(core, click.player(), this).open(click.player()));
        // intros play every match; the only way past one is the skip vote, so this is information only
        set(37, ItemBuilder.of(Material.ENDER_EYE).name(m.get("menu.intros-name"))
                .lore(m.lines("menu.intros-lore")).build());
        set(39, ItemBuilder.of(Material.FIREWORK_STAR).name(m.get("menu.setting-effects",
                        Messages.ph("value", profile.effects.name()))).lore(m.lines("menu.setting-effects-lore")).build(),
                click -> {
                    EffectsProfile[] values = EffectsProfile.values();
                    profile.effects = values[(profile.effects.ordinal() + 1) % values.length];
                    changed(click.player());
                });
        set(41, ItemBuilder.of(Material.NOTE_BLOCK).name(m.get("menu.setting-sounds",
                        Messages.ph("value", profile.sounds ? "ON" : "OFF"))).lore(m.lines("menu.setting-sounds-lore")).build(),
                click -> {
                    profile.sounds = !profile.sounds;
                    changed(click.player());
                });
        set(43, ItemBuilder.of(Material.PAPER).name(m.get("menu.setting-invites",
                        Messages.ph("value", profile.invites ? "ON" : "OFF"))).lore(m.lines("menu.setting-invites-lore")).build(),
                click -> {
                    profile.invites = !profile.invites;
                    changed(click.player());
                });
        fill(filler());
    }

    private void changed(Player player) {
        core.profiles().markDirty(player.getUniqueId());
        core.sounds().play(player, SoundIds.UI_CLICK);
        refresh();
    }
}
