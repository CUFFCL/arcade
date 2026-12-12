package com.cuffcl.arcade.session;

import com.cuffcl.arcade.util.ServerCompat;
import io.papermc.paper.scoreboard.numbers.NumberFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/**
 * Session scoped HUD: a private scoreboard (sidebar, collision-free teams, glow colours), one
 * boss bar and title/action bar helpers. Only participants ever see any of it.
 */
public final class SessionHud {

    /** Glow colours available to games. */
    public enum Glow { NONE, GOLD, RED, AQUA, GREEN, YELLOW, LIGHT_PURPLE, WHITE }

    private static final int MAX_LINES = 15;

    private final Scoreboard board;
    private final Objective sidebar;
    private final boolean formatted;
    private final List<String> plainEntries = new ArrayList<>();
    private final Map<Glow, Team> teams = new EnumMap<>(Glow.class);
    private final BossBar bossBar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
    private final BossBar skipBar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.PURPLE, BossBar.Overlay.NOTCHED_10);
    private final Set<UUID> skipBarViewers = new HashSet<>();
    private final Set<UUID> bossBarViewers = new HashSet<>();
    private final Map<UUID, Glow> glows = new HashMap<>();
    private List<Component> lastLines = List.of();
    private Component lastTitle = Component.empty();

    public SessionHud(Component sidebarTitle) {
        this.board = Bukkit.getScoreboardManager().getNewScoreboard();
        this.sidebar = board.registerNewObjective("arcade", Criteria.DUMMY, sidebarTitle);
        this.sidebar.setDisplaySlot(DisplaySlot.SIDEBAR);
        this.formatted = ServerCompat.supportsScoreFormatting();
        if (formatted) {
            this.sidebar.numberFormat(NumberFormat.blank());
        }
        for (Glow glow : Glow.values()) {
            Team team = board.registerNewTeam("arc_" + glow.name().toLowerCase(Locale.ROOT));
            team.setOption(Team.Option.COLLISION_RULE, Team.OptionStatus.NEVER);
            team.setCanSeeFriendlyInvisibles(false);
            team.setAllowFriendlyFire(true);
            team.color(color(glow));
            teams.put(glow, team);
        }
    }

    private static NamedTextColor color(Glow glow) {
        return switch (glow) {
            case NONE, WHITE -> NamedTextColor.WHITE;
            case GOLD -> NamedTextColor.GOLD;
            case RED -> NamedTextColor.RED;
            case AQUA -> NamedTextColor.AQUA;
            case GREEN -> NamedTextColor.GREEN;
            case YELLOW -> NamedTextColor.YELLOW;
            case LIGHT_PURPLE -> NamedTextColor.LIGHT_PURPLE;
        };
    }

    public void attach(Player player) {
        player.setScoreboard(board);
        teams.get(Glow.NONE).addEntry(player.getName());
        glows.put(player.getUniqueId(), Glow.NONE);
    }

    public void detach(Player player) {
        for (Team team : teams.values()) {
            team.removeEntry(player.getName());
        }
        glows.remove(player.getUniqueId());
        hideBossBar(player);
        hideSkipBar(player);
        player.setGlowing(false);
    }

    public void glow(Player player, Glow glow) {
        Glow current = glows.get(player.getUniqueId());
        if (current == glow) {
            return;
        }
        teams.get(glow).addEntry(player.getName());
        glows.put(player.getUniqueId(), glow);
        player.setGlowing(glow != Glow.NONE);
    }

    /** Updates the sidebar, touching the scoreboard only when something changed. */
    public void sidebar(Component title, List<Component> lines) {
        if (!title.equals(lastTitle)) {
            sidebar.displayName(title);
            lastTitle = title;
        }
        List<Component> capped = lines.size() > MAX_LINES ? lines.subList(0, MAX_LINES) : lines;
        if (capped.equals(lastLines)) {
            return;
        }
        if (formatted) {
            for (int i = 0; i < Math.max(capped.size(), lastLines.size()); i++) {
                String entry = "l" + i;
                if (i < capped.size()) {
                    var score = sidebar.getScore(entry);
                    score.customName(capped.get(i));
                    score.setScore(MAX_LINES - i);
                } else {
                    board.resetScores(entry);
                }
            }
        } else {
            for (String entry : plainEntries) {
                board.resetScores(entry);
            }
            plainEntries.clear();
            for (int i = 0; i < capped.size(); i++) {
                String entry = PlainTextComponentSerializer.plainText().serialize(capped.get(i)) + " ".repeat(i);
                sidebar.getScore(entry).setScore(MAX_LINES - i);
                plainEntries.add(entry);
            }
        }
        lastLines = new ArrayList<>(capped);
    }

    public BossBar bossBar() {
        return bossBar;
    }

    public void bossBar(Component name, float progress, BossBar.Color color) {
        bossBar.name(name);
        bossBar.progress(Math.max(0f, Math.min(1f, progress)));
        bossBar.color(color);
    }

    /** The second bar, right under the main one: cinematic skip votes during loading and the intro. */
    public void skipBar(Component name, float progress) {
        skipBar.name(name);
        skipBar.progress(Math.max(0f, Math.min(1f, progress)));
    }

    public void showSkipBar(Player player) {
        if (skipBarViewers.add(player.getUniqueId())) {
            player.showBossBar(skipBar);
        }
    }

    public void hideSkipBar(Player player) {
        if (skipBarViewers.remove(player.getUniqueId())) {
            player.hideBossBar(skipBar);
        }
    }

    public boolean showsSkipBar(Player player) {
        return skipBarViewers.contains(player.getUniqueId());
    }

    public void showBossBar(Player player) {
        if (bossBarViewers.add(player.getUniqueId())) {
            player.showBossBar(bossBar);
        }
    }

    public void hideBossBar(Player player) {
        if (bossBarViewers.remove(player.getUniqueId())) {
            player.hideBossBar(bossBar);
        }
    }

    public static void title(Iterable<? extends Player> players, Component title, Component subtitle,
                             int fadeInTicks, int stayTicks, int fadeOutTicks) {
        Title t = Title.title(title, subtitle, Title.Times.times(
                Duration.ofMillis(fadeInTicks * 50L), Duration.ofMillis(stayTicks * 50L), Duration.ofMillis(fadeOutTicks * 50L)));
        for (Player p : players) {
            p.showTitle(t);
        }
    }

    public static void title(Player player, Component title, Component subtitle, int fadeIn, int stay, int fadeOut) {
        title(List.of(player), title, subtitle, fadeIn, stay, fadeOut);
    }

    public Scoreboard scoreboard() {
        return board;
    }

    public void dispose(Iterable<? extends Player> online) {
        for (Player p : online) {
            hideBossBar(p);
            hideSkipBar(p);
        }
        bossBarViewers.clear();
        skipBarViewers.clear();
        for (Team team : teams.values()) {
            for (String entry : new ArrayList<>(team.getEntries())) {
                team.removeEntry(entry);
            }
        }
        sidebar.unregister();
        glows.clear();
    }
}
