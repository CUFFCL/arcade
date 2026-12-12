package com.cuffcl.arcade.ui.studio;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.command.Permissions;
import com.cuffcl.arcade.reward.studio.ItemCodec;
import com.cuffcl.arcade.reward.studio.Placeholders;
import com.cuffcl.arcade.reward.studio.RewardCondition;
import com.cuffcl.arcade.reward.studio.RewardStudio;
import com.cuffcl.arcade.reward.studio.RewardType;
import com.cuffcl.arcade.reward.studio.StudioConfig;
import com.cuffcl.arcade.reward.studio.StudioDelivery;
import com.cuffcl.arcade.reward.studio.StudioReward;
import com.cuffcl.arcade.ui.menu.ItemBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Shared parts of the Reward Studio menus: who may do what, item rendering and saving. */
public final class StudioUi {

    private final ArcadeCore core;
    private final RewardStudio studio;
    private final ChatPrompt prompt;

    public StudioUi(ArcadeCore core, RewardStudio studio, ChatPrompt prompt) {
        this.core = core;
        this.studio = studio;
        this.prompt = prompt;
    }

    public ArcadeCore core() {
        return core;
    }

    public RewardStudio studio() {
        return studio;
    }

    public ChatPrompt prompt() {
        return prompt;
    }

    public void open(Player player) {
        if (!player.hasPermission(Permissions.REWARDS)) {
            player.sendMessage(Component.text("You do not have permission to edit rewards.", NamedTextColor.RED));
            return;
        }
        new StudioMenus.Home(this).open(player);
    }

    static boolean canEdit(Player p) {
        return p.hasPermission(Permissions.REWARDS);
    }

    /** Command, permission and custom-action rewards run with server rights: they need their own permission. */
    static boolean canEditTrusted(Player p) {
        return p.hasPermission(Permissions.REWARDS_COMMANDS);
    }

    String scopeName(String scopeId) {
        if (StudioConfig.DEFAULTS.equals(scopeId)) {
            return "Global defaults";
        }
        return core.games().find(scopeId).map(d -> d.displayName()).orElse(scopeId);
    }

    /** Saves a reward (new or changed) into a scope and condition; returns false when it is not valid yet. */
    boolean save(Player who, String scopeId, RewardCondition condition, StudioReward reward) {
        if (!reward.valid()) {
            return false;
        }
        boolean ok = studio.edit(c -> c.editRewards(scopeId, condition, list -> {
            List<StudioReward> out = new ArrayList<>(list);
            boolean replaced = false;
            for (int i = 0; i < out.size(); i++) {
                if (out.get(i).id().equals(reward.id())) {
                    out.set(i, reward);
                    replaced = true;
                }
            }
            if (!replaced) {
                out.add(reward);
            }
            return out;
        }), who.getName(), "save " + scopeId + "/" + condition.key() + "/" + reward.id() + " " + reward.type() + " amount="
                + reward.amount() + " chance=" + reward.chance() + " enabled=" + reward.enabled());
        if (!ok) {
            who.sendMessage(Component.text("reward-studio.yml could not be read at startup; fix it before editing.", NamedTextColor.RED));
        }
        return ok;
    }

    void delete(Player who, String scopeId, RewardCondition condition, String id) {
        studio.edit(c -> c.editRewards(scopeId, condition, list -> {
            List<StudioReward> out = new ArrayList<>(list);
            out.removeIf(r -> r.id().equals(id));
            return out;
        }), who.getName(), "delete " + scopeId + "/" + condition.key() + "/" + id);
    }

    // ------------------------------------------------------------------ rendering

    /** Longest menu title that fits a chest at GUI scale 4 (a longer one runs past the frame). */
    static final int TITLE_MAX = 28;

    static Component title(String s) {
        return Component.text(s.length() <= TITLE_MAX ? s : s.substring(0, TITLE_MAX - 1).trim() + "…");
    }

    /** The name shown for a reward: its own name, the item's custom name, the item, or the reward type. */
    static Component displayName(StudioReward r) {
        if (!r.label().isEmpty()) {
            return Component.text(r.label());
        }
        if (r.type() == RewardType.ITEM) {
            ItemStack item = ItemCodec.decode(r.data());
            if (item != null) {
                if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
                    return item.getItemMeta().displayName();
                }
                return Component.text(pretty(item.getType()));
            }
        }
        return Component.text(r.type().label());
    }

    static Component text(String s, NamedTextColor color) {
        return Component.text(s, color).decoration(TextDecoration.ITALIC, false);
    }

    static ItemStack button(Material m, String name, NamedTextColor color, String... lore) {
        ItemBuilder b = ItemBuilder.of(m).name(text(name, color).decorate(TextDecoration.BOLD));
        for (String line : lore) {
            b.lore(text(line, NamedTextColor.GRAY));
        }
        return b.build();
    }

    static String percent(double chance) {
        double p = chance * 100;
        return (Math.abs(p - Math.rint(p)) < 1e-9 ? String.valueOf((long) Math.rint(p)) : String.format(Locale.ROOT, "%.1f", p)) + "%";
    }

    /** What a player is told they earned, for rewards without a name. */
    public static String describeForPlayer(StudioReward r) {
        return switch (r.type()) {
            case ITEM, XP, MONEY -> summary(r);
            default -> "a special reward";
        };
    }

    /** One line describing what a reward gives. */
    static String summary(StudioReward r) {
        return switch (r.type()) {
            case ITEM -> {
                ItemStack item = ItemCodec.decode(r.data());
                yield r.amount() + "x " + (item == null ? "(no item yet)" : pretty(item.getType()));
            }
            case XP -> r.amount() + " experience points";
            case MONEY -> r.amount() + " money";
            case PERMISSION -> "permission " + (r.data().isEmpty() ? "(not set)" : r.data());
            case CONSOLE_COMMAND -> "console: " + (r.data().isEmpty() ? "(not set)" : r.data());
            case PLAYER_COMMAND -> "as player: " + (r.data().isEmpty() ? "(not set)" : r.data());
            case CUSTOM_ACTION -> "action: " + (r.data().isEmpty() ? "(not set)" : r.data()) + (r.params().isEmpty() ? "" : " " + r.params());
        };
    }

    static String pretty(Material m) {
        String s = m.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** The icon of a reward in lists: the item itself for item rewards. */
    static ItemStack icon(StudioReward r, List<String> extraLore) {
        ItemStack base = null;
        if (r.type() == RewardType.ITEM) {
            base = ItemCodec.decode(r.data());
        }
        ItemStack icon = base == null ? new ItemStack(r.type().icon()) : base.clone();
        icon.setAmount((int) Math.max(1, Math.min(icon.getMaxStackSize(), r.amount())));
        List<Component> lore = new ArrayList<>();
        lore.add(text(r.type().label(), NamedTextColor.DARK_AQUA));
        lore.add(text(summary(r), NamedTextColor.WHITE));
        lore.add(text("Chance " + percent(r.chance()) + (r.enabled() ? "" : "  •  DISABLED"), r.enabled() ? NamedTextColor.GRAY
                : NamedTextColor.RED));
        for (String p : r.problems()) {
            lore.add(text("✘ " + p, NamedTextColor.RED));
        }
        for (String line : extraLore) {
            lore.add(text(line, NamedTextColor.YELLOW));
        }
        icon.editMeta(meta -> {
            meta.displayName(displayName(r).colorIfAbsent(r.enabled() ? NamedTextColor.GOLD : NamedTextColor.DARK_GRAY)
                    .decoration(TextDecoration.ITALIC, false).decorate(TextDecoration.BOLD));
            List<Component> existing = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            if (!existing.isEmpty()) {
                existing.add(Component.empty());
            }
            existing.addAll(lore);
            meta.lore(existing);
        });
        return icon;
    }

    /** Runs a reward as a test for the staff member and reports what happened, without the ledger. */
    StudioDelivery.Outcome test(Player admin, StudioReward reward, String gameId) {
        Placeholders.Values v = new Placeholders.Values(admin.getName(), admin.getUniqueId(),
                StudioConfig.DEFAULTS.equals(gameId) ? "hot_potato" : gameId, "test-" + Long.toHexString(System.nanoTime()), 1, "");
        StudioDelivery.Outcome outcome = StudioDelivery.deliver(reward, v, core.rewards().studioEnv(), true);
        studio.audit("TEST by " + admin.getName() + " " + reward.type() + " " + reward.id() + " -> " + outcome.result() + " "
                + outcome.detail());
        return outcome;
    }
}
