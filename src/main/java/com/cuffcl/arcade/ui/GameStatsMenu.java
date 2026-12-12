package com.cuffcl.arcade.ui;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.storage.ProfileData;
import com.cuffcl.arcade.ui.menu.ItemBuilder;
import com.cuffcl.arcade.ui.menu.Menu;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Per-game statistics of the viewing player. */
public final class GameStatsMenu extends Menu {

    private final ArcadeCore core;
    private final Player viewer;
    private final Menu parent;

    public GameStatsMenu(ArcadeCore core, Player viewer, Menu parent) {
        super(4, core.messages().get("menu.games-title"));
        this.core = core;
        this.viewer = viewer;
        this.parent = parent;
    }

    @Override
    protected void render() {
        Messages m = core.messages();
        ProfileData profile = core.profiles().get(viewer);
        int slot = 10;
        for (GameDefinition def : core.games().all()) {
            if (slot % 9 == 8) {
                slot += 2;
            }
            if (slot >= 27) {
                break;
            }
            ProfileData.GameStat stat = profile.games.getOrDefault(def.id(), new ProfileData.GameStat());
            set(slot++, ItemBuilder.of(def.icon())
                    .name(m.get("games." + def.id() + ".title"))
                    .lore(m.lines("menu.game-stat-lore", Messages.ph("played", stat.played), Messages.ph("wins", stat.wins),
                            Messages.ph("top3", stat.top3),
                            Messages.ph("best", stat.bestPlacement == 0 ? "-" : "#" + stat.bestPlacement),
                            Messages.comp("tagline", m.get("games." + def.id() + ".tagline"))))
                    .build());
        }
        if (parent != null) {
            set(31, ItemBuilder.of(Material.ARROW).name(m.get("menu.back")).build(),
                    click -> parent.open(click.player()));
        }
    }
}
