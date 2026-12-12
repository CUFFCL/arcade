package com.cuffcl.arcade.ui.studio;

import com.cuffcl.arcade.game.GameDefinition;
import com.cuffcl.arcade.reward.studio.ItemCodec;
import com.cuffcl.arcade.reward.studio.Placeholders;
import com.cuffcl.arcade.reward.studio.RewardCondition;
import com.cuffcl.arcade.reward.studio.RewardType;
import com.cuffcl.arcade.reward.studio.StudioConfig;
import com.cuffcl.arcade.reward.studio.StudioDelivery;
import com.cuffcl.arcade.reward.studio.StudioReward;
import com.cuffcl.arcade.ui.menu.ItemBuilder;
import com.cuffcl.arcade.ui.menu.Menu;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** The Reward Studio menus: game, condition, rewards, type, editor, confirmation. */
public final class StudioMenus {

    private StudioMenus() {
    }

    private static final ItemStack FILLER = ItemBuilder.of(Material.GRAY_STAINED_GLASS_PANE).name(Component.text(" ")).build();

    private static boolean guard(Player p) {
        if (!StudioUi.canEdit(p)) {
            p.closeInventory();
            p.sendMessage(Component.text("You no longer have permission to edit rewards.", NamedTextColor.RED));
            return false;
        }
        return true;
    }

    private static void say(Player p, String text, NamedTextColor color) {
        p.sendMessage(Component.text("[Rewards] ", NamedTextColor.GOLD).append(Component.text(text, color)));
    }

    // ------------------------------------------------------------------ 1. pick a game

    /** Every game, plus the global defaults. */
    public static final class Home extends Menu {

        private final StudioUi ui;

        public Home(StudioUi ui) {
            super(6, Component.text("Reward Studio • pick a game"));
            this.ui = ui;
        }

        @Override
        protected void render() {
            StudioConfig config = ui.studio().config();
            set(4, StudioUi.button(Material.NETHER_STAR, "Global defaults", NamedTextColor.AQUA,
                    "Rewards every game pays,", "unless a game switches them off.",
                    config.scope(StudioConfig.DEFAULTS).count() + " reward(s)", "", "Click to edit"),
                    c -> new Scope(ui, StudioConfig.DEFAULTS).open(c.player()));
            List<GameDefinition> games = new ArrayList<>(ui.core().games().all());
            games.sort(Comparator.comparing(GameDefinition::displayName));
            int slot = 19;
            for (GameDefinition def : games) {
                StudioConfig.Scope scope = config.scope(def.id());
                set(slot, ItemBuilder.of(def.icon()).name(StudioUi.text(def.displayName(), NamedTextColor.GOLD))
                        .lore(StudioUi.text(scope.count() + " reward(s) of its own", NamedTextColor.GRAY))
                        .lore(StudioUi.text(scope.useDefaults() ? "Also pays the global defaults" : "Global defaults OFF",
                                scope.useDefaults() ? NamedTextColor.GRAY : NamedTextColor.RED))
                        .lore(Component.empty()).lore(StudioUi.text("Click to edit", NamedTextColor.YELLOW)).build(),
                        c -> new Scope(ui, def.id()).open(c.player()));
                slot += slot % 9 == 7 ? 3 : 1;
            }
            set(49, StudioUi.button(Material.BOOK, "How it works", NamedTextColor.WHITE,
                    "1. Pick a game (or the defaults)", "2. Pick when a reward is earned", "3. Add a reward and set it up",
                    "Changes save by themselves.", "Rewards are paid once per match,", "only for matches that count."), null);
            if (!ui.studio().issues().isEmpty()) {
                set(45, StudioUi.button(Material.BARRIER, ui.studio().issues().size() + " problem(s) in the file",
                        NamedTextColor.RED, ui.studio().issues().stream().limit(6).toArray(String[]::new)), null);
            }
            fill(FILLER);
        }
    }

    // ------------------------------------------------------------------ 2. pick a condition

    /** The conditions of one game (or the defaults). */
    public static final class Scope extends Menu {

        private final StudioUi ui;
        private final String scopeId;

        public Scope(StudioUi ui, String scopeId) {
            super(5, StudioUi.title("Rewards • " + ui.scopeName(scopeId)));
            this.ui = ui;
            this.scopeId = scopeId;
        }

        @Override
        protected void render() {
            StudioConfig config = ui.studio().config();
            Set<RewardCondition> conditions = new LinkedHashSet<>(RewardCondition.MENU);
            for (String key : config.scope(scopeId).rewards().keySet()) {
                RewardCondition c = RewardCondition.parse(key);
                if (c != null) {
                    conditions.add(c);
                }
            }
            int slot = 10;
            for (RewardCondition condition : conditions) {
                List<StudioReward> own = config.scope(scopeId).under(condition);
                ItemBuilder b = ItemBuilder.of(condition.icon(), Math.max(1, own.size()))
                        .name(StudioUi.text(condition.label(), NamedTextColor.GOLD))
                        .lore(StudioUi.text(condition.explanation(), NamedTextColor.GRAY));
                for (StudioReward r : own.stream().limit(5).toList()) {
                    b.lore(StudioUi.text("• " + StudioUi.summary(r) + (r.enabled() ? "" : " (off)"), NamedTextColor.WHITE));
                }
                if (own.size() > 5) {
                    b.lore(StudioUi.text("… and " + (own.size() - 5) + " more", NamedTextColor.GRAY));
                }
                if (!StudioConfig.DEFAULTS.equals(scopeId) && config.scope(scopeId).useDefaults()
                        && !config.scope(StudioConfig.DEFAULTS).under(condition).isEmpty()) {
                    b.lore(StudioUi.text("+ " + config.scope(StudioConfig.DEFAULTS).under(condition).size()
                            + " from the global defaults", NamedTextColor.AQUA));
                }
                b.lore(Component.empty()).lore(StudioUi.text("Click to open", NamedTextColor.YELLOW));
                set(slot, b.build(), c -> new Rewards(ui, scopeId, condition).open(c.player()));
                slot += slot % 9 == 7 ? 3 : 1;
            }
            if (!StudioConfig.DEFAULTS.equals(scopeId)) {
                boolean on = config.scope(scopeId).useDefaults();
                set(40, StudioUi.button(on ? Material.LIME_DYE : Material.GRAY_DYE, on ? "Global defaults: ON" : "Global defaults: OFF",
                        on ? NamedTextColor.GREEN : NamedTextColor.RED, "Whether this game also pays", "the global default rewards.",
                        "", "Click to switch"), c -> {
                    if (guard(c.player())) {
                        ui.studio().edit(cfg -> cfg.setUseDefaults(scopeId, !on), c.player().getName(),
                                "use-defaults " + scopeId + " " + !on);
                        refresh();
                    }
                });
            }
            set(36, StudioUi.button(Material.ARROW, "Back", NamedTextColor.WHITE), c -> new Home(ui).open(c.player()));
            fill(FILLER);
        }
    }

    // ------------------------------------------------------------------ 3. the rewards of a condition

    /** The rewards of one condition, with Add. */
    public static final class Rewards extends Menu {

        private final StudioUi ui;
        private final String scopeId;
        private final RewardCondition condition;

        public Rewards(StudioUi ui, String scopeId, RewardCondition condition) {
            super(6, StudioUi.title(ui.scopeName(scopeId) + " • " + condition.label()));
            this.ui = ui;
            this.scopeId = scopeId;
            this.condition = condition;
        }

        @Override
        protected void render() {
            List<StudioReward> list = ui.studio().config().scope(scopeId).under(condition);
            for (int i = 0; i < Math.min(36, list.size()); i++) {
                StudioReward r = list.get(i);
                set(i, StudioUi.icon(r, List.of("", "Click to edit")), c -> new Editor(ui, scopeId, condition, r, false).open(c.player()));
            }
            if (list.isEmpty()) {
                set(22, StudioUi.button(Material.PAPER, "No rewards yet", NamedTextColor.GRAY, "Click Add reward below."), null);
            }
            set(49, StudioUi.button(Material.LIME_CONCRETE, "Add reward", NamedTextColor.GREEN, condition.explanation(),
                    "earns it. Click to choose what it gives."), c -> {
                if (guard(c.player())) {
                    new Types(ui, scopeId, condition).open(c.player());
                }
            });
            set(45, StudioUi.button(Material.ARROW, "Back", NamedTextColor.WHITE), c -> new Scope(ui, scopeId).open(c.player()));
            fill(FILLER);
        }
    }

    // ------------------------------------------------------------------ 4. what kind of reward

    /** Choose the reward type of a new reward. */
    public static final class Types extends Menu {

        private final StudioUi ui;
        private final String scopeId;
        private final RewardCondition condition;

        public Types(StudioUi ui, String scopeId, RewardCondition condition) {
            super(3, StudioUi.title("Choose a reward type"));
            this.ui = ui;
            this.scopeId = scopeId;
            this.condition = condition;
        }

        @Override
        protected void render() {
            int slot = 10;
            for (RewardType type : RewardType.values()) {
                String why = switch (type) {
                    case ITEM -> "Any item, exactly as you hold it";
                    case XP -> "Vanilla experience points";
                    case MONEY -> "Money through your economy plugin";
                    case PERMISSION -> "A permission node through Vault";
                    case CONSOLE_COMMAND -> "Any command, run by the console";
                    case PLAYER_COMMAND -> "A command the player runs, at home";
                    case CUSTOM_ACTION -> "Hands it to a plugin or Skript script";
                };
                set(slot, StudioUi.button(type.icon(), type.label(), NamedTextColor.GOLD, why,
                        type.trusted() ? "Needs the rewards.commands permission" : ""), c -> {
                    if (!guard(c.player())) {
                        return;
                    }
                    if (type.trusted() && !StudioUi.canEditTrusted(c.player())) {
                        say(c.player(), "Command, permission and action rewards need arcade.rewards.commands.",
                                NamedTextColor.RED);
                        return;
                    }
                    StudioReward fresh = new StudioReward(ui.studio().newId(), type, "", true, 1, 1.0, "", Map.of());
                    new Editor(ui, scopeId, condition, fresh, true).open(c.player());
                });
                slot++;
            }
            set(18, StudioUi.button(Material.ARROW, "Back", NamedTextColor.WHITE), c -> new Rewards(ui, scopeId, condition).open(c.player()));
            fill(FILLER);
        }
    }

    // ------------------------------------------------------------------ 5. the editor

    /** Edits one reward. Every valid change is saved at once. */
    public static final class Editor extends Menu {

        private static final int ITEM_SLOT = 13;
        private final StudioUi ui;
        private final String scopeId;
        private final RewardCondition condition;
        private StudioReward reward;
        private boolean fresh;

        public Editor(StudioUi ui, String scopeId, RewardCondition condition, StudioReward reward, boolean fresh) {
            super(6, StudioUi.title("Edit reward"));
            this.ui = ui;
            this.scopeId = scopeId;
            this.condition = condition;
            this.reward = reward;
            this.fresh = fresh;
        }

        StudioReward reward() {
            return reward;
        }

        private boolean mayEdit(Player p) {
            if (!guard(p)) {
                return false;
            }
            if (reward.type().trusted() && !StudioUi.canEditTrusted(p)) {
                say(p, "Only staff with arcade.rewards.commands may change this reward.", NamedTextColor.RED);
                return false;
            }
            return true;
        }

        private void change(Player p, StudioReward next) {
            reward = next;
            if (ui.save(p, scopeId, condition, reward)) {
                if (fresh) {
                    say(p, "Saved. Players now earn this reward.", NamedTextColor.GREEN);
                }
                fresh = false;
            }
            refresh();
        }

        @Override
        protected void render() {
            set(4, StudioUi.icon(reward, List.of("", ui.scopeName(scopeId) + " • " + condition.label(),
                    fresh ? (reward.valid() ? "Saved" : "Not saved yet: fix the red lines") : "Saved automatically")), null);
            switch (reward.type()) {
                case ITEM -> {
                    ItemStack shown = ItemCodec.decode(reward.data());
                    set(ITEM_SLOT, shown == null ? StudioUi.button(Material.ITEM_FRAME, "Choose the item", NamedTextColor.YELLOW,
                            "Click any item in YOUR inventory below.", "A copy is saved with its name, enchantments,",
                            "lore and custom model data. Your item stays yours.")
                            : StudioUi.icon(reward, List.of("", "Click an item in your inventory to replace it")), null);
                }
                case PERMISSION, CONSOLE_COMMAND, PLAYER_COMMAND, CUSTOM_ACTION -> set(ITEM_SLOT, StudioUi.button(Material.WRITABLE_BOOK,
                        switch (reward.type()) {
                            case PERMISSION -> "Set the permission node";
                            case CUSTOM_ACTION -> "Set the action id";
                            default -> "Set the command";
                        }, NamedTextColor.YELLOW, reward.data().isEmpty() ? "(not set)" : reward.data(), "",
                        reward.type() == RewardType.PERMISSION ? "e.g. essentials.fly"
                                : reward.type() == RewardType.CUSTOM_ACTION ? "e.g. vip_crate (a-z, 0-9, _ -)"
                                : "Placeholders: " + String.join(" ", Placeholders.ALLOWED.stream().map(a -> "{" + a + "}").toList()),
                        "Click to type it in chat"), c -> askData(c.player()));
                default -> {
                    // XP and money: only the amount
                }
            }
            if (reward.type() == RewardType.ITEM || reward.type() == RewardType.XP || reward.type() == RewardType.MONEY) {
                int big = reward.type() == RewardType.MONEY ? 100 : reward.type() == RewardType.XP ? 50 : 16;
                set(19, StudioUi.button(Material.RED_CONCRETE, "-" + big, NamedTextColor.RED), c -> amount(c.player(), -big));
                set(20, StudioUi.button(Material.RED_TERRACOTTA, "-1", NamedTextColor.RED), c -> amount(c.player(), -1));
                set(21, StudioUi.button(Material.HOPPER, "Amount: " + reward.amount(), NamedTextColor.WHITE, "Click to type an exact amount"),
                        c -> askAmount(c.player()));
                set(22, StudioUi.button(Material.LIME_TERRACOTTA, "+1", NamedTextColor.GREEN), c -> amount(c.player(), 1));
                set(23, StudioUi.button(Material.LIME_CONCRETE, "+" + big, NamedTextColor.GREEN), c -> amount(c.player(), big));
            }
            set(28, StudioUi.button(Material.RED_CONCRETE, "-10%", NamedTextColor.RED), c -> chance(c.player(), -0.10));
            set(29, StudioUi.button(Material.RED_TERRACOTTA, "-1%", NamedTextColor.RED), c -> chance(c.player(), -0.01));
            set(30, StudioUi.button(Material.CLOCK, "Chance: " + StudioUi.percent(reward.chance()), NamedTextColor.WHITE,
                    "100% = always.", "Lower it for a lucky extra."), null);
            set(31, StudioUi.button(Material.LIME_TERRACOTTA, "+1%", NamedTextColor.GREEN), c -> chance(c.player(), 0.01));
            set(32, StudioUi.button(Material.LIME_CONCRETE, "+10%", NamedTextColor.GREEN), c -> chance(c.player(), 0.10));
            set(15, StudioUi.button(Material.NAME_TAG, "Name: " + (reward.label().isEmpty() ? "(none)" : reward.label()),
                    NamedTextColor.WHITE, "Shown to the player when they get it.", "Click to type a name"), c -> askName(c.player()));
            if (reward.type() == RewardType.CUSTOM_ACTION) {
                set(16, StudioUi.button(Material.COMPARATOR, "Parameters: " + (reward.params().isEmpty() ? "none" : reward.params()),
                        NamedTextColor.WHITE, "key=value pairs handed to the script.", "Left click: add one  •  Right click: clear"),
                        c -> {
                            if (!mayEdit(c.player())) {
                                return;
                            }
                            if (c.type().isRightClick()) {
                                change(c.player(), reward.withParams(Map.of()));
                            } else {
                                askParam(c.player());
                            }
                        });
            }
            set(37, StudioUi.button(reward.enabled() ? Material.LIME_DYE : Material.GRAY_DYE, reward.enabled() ? "Enabled" : "Disabled",
                    reward.enabled() ? NamedTextColor.GREEN : NamedTextColor.RED, "Disabled rewards are kept but never paid.",
                    "Click to switch"), c -> {
                if (mayEdit(c.player())) {
                    change(c.player(), reward.withEnabled(!reward.enabled()));
                }
            });
            set(39, StudioUi.button(Material.SPYGLASS, "Preview", NamedTextColor.AQUA, "Shows in chat exactly what", "a player would get."),
                    c -> preview(c.player()));
            set(40, StudioUi.button(Material.TARGET, "Test", NamedTextColor.AQUA, "Items and XP: given to you.",
                    "Money, permissions, commands: checked", "and shown, not run. Actions: sent with", "test=true so the script can tell."),
                    c -> test(c.player()));
            set(41, StudioUi.button(Material.SLIME_BALL, "Copy to another game", NamedTextColor.AQUA, "Same condition, new copy."),
                    c -> {
                        if (mayEdit(c.player()) && reward.valid()) {
                            new CopyTarget(ui, scopeId, condition, reward).open(c.player());
                        }
                    });
            set(43, StudioUi.button(Material.LAVA_BUCKET, "Delete", NamedTextColor.RED, "Asks first."), c -> {
                if (mayEdit(c.player())) {
                    new Confirm(ui, "Delete this reward?", () -> {
                        ui.delete(c.player(), scopeId, condition, reward.id());
                        say(c.player(), "Deleted.", NamedTextColor.YELLOW);
                        new Rewards(ui, scopeId, condition).open(c.player());
                    }, () -> open(c.player())).open(c.player());
                }
            });
            set(45, StudioUi.button(Material.ARROW, "Back", NamedTextColor.WHITE, fresh && !reward.valid() ? "This reward is not saved yet" : ""),
                    c -> new Rewards(ui, scopeId, condition).open(c.player()));
            fill(FILLER);
        }

        /** Item rewards: a click on an item in the staff member's own inventory chooses it. Nothing moves. */
        @Override
        public boolean onOwnInventoryClick(Player p, ItemStack clicked) {
            if (reward.type() != RewardType.ITEM || clicked == null || clicked.getType().isAir() || !mayEdit(p)) {
                return false;
            }
            change(p, reward.withData(ItemCodec.encode(clicked)).withAmount(Math.min(clicked.getAmount(), 64L * 36)));
            say(p, "Item saved: " + StudioUi.pretty(clicked.getType()) + ". Set the amount with the buttons.", NamedTextColor.GREEN);
            return true;
        }

        private void amount(Player p, long delta) {
            if (mayEdit(p)) {
                change(p, reward.withAmount(Math.max(1, reward.amount() + delta)));
            }
        }

        private void chance(Player p, double delta) {
            if (mayEdit(p)) {
                double next = Math.round(Math.max(0.01, Math.min(1.0, reward.chance() + delta)) * 100) / 100.0;
                change(p, reward.withChance(next));
            }
        }

        private void askAmount(Player p) {
            if (!mayEdit(p)) {
                return;
            }
            ui.prompt().ask(p, "Type the amount (a whole number).", text -> {
                try {
                    change(p, reward.withAmount(Long.parseLong(text.replace("_", "").replace(",", ""))));
                } catch (NumberFormatException ex) {
                    say(p, "That is not a whole number.", NamedTextColor.RED);
                }
                reopen(p);
            }, () -> reopen(p));
        }

        private void askName(Player p) {
            if (!mayEdit(p)) {
                return;
            }
            ui.prompt().ask(p, "Type the reward's name (at most 48 characters).", text -> {
                change(p, reward.withLabel(text.length() > 48 ? text.substring(0, 48) : text));
                reopen(p);
            }, () -> reopen(p));
        }

        private void askData(Player p) {
            if (!mayEdit(p)) {
                return;
            }
            String question = switch (reward.type()) {
                case PERMISSION -> "Type the permission node, e.g. essentials.fly";
                case CUSTOM_ACTION -> "Type the action id, e.g. vip_crate";
                default -> "Type the command without the /, e.g. give {player} diamond 1";
            };
            ui.prompt().ask(p, question, text -> {
                StudioReward next = reward.withData(text.startsWith("/") ? text.substring(1) : text);
                List<String> problems = next.problems();
                if (!problems.isEmpty()) {
                    say(p, String.join("; ", problems), NamedTextColor.RED);
                }
                change(p, next);
                reopen(p);
            }, () -> reopen(p));
        }

        private void askParam(Player p) {
            ui.prompt().ask(p, "Type one parameter as key=value, e.g. crate=vip", text -> {
                int eq = text.indexOf('=');
                if (eq <= 0) {
                    say(p, "Use key=value.", NamedTextColor.RED);
                } else {
                    Map<String, String> params = new LinkedHashMap<>(reward.params());
                    params.put(text.substring(0, eq).trim(), text.substring(eq + 1).trim());
                    change(p, reward.withParams(params));
                }
                reopen(p);
            }, () -> reopen(p));
        }

        private void reopen(Player p) {
            open(p);
        }

        private void preview(Player p) {
            say(p, ui.scopeName(scopeId) + " • " + condition.label() + ": " + condition.explanation(), NamedTextColor.WHITE);
            say(p, "Gives " + StudioUi.summary(reward) + ", chance " + StudioUi.percent(reward.chance())
                    + (reward.enabled() ? "" : " (DISABLED)"), NamedTextColor.WHITE);
            if (reward.type() == RewardType.CONSOLE_COMMAND || reward.type() == RewardType.PLAYER_COMMAND) {
                try {
                    String example = Placeholders.expand(reward.data(), new Placeholders.Values("Steve", p.getUniqueId(),
                            StudioConfig.DEFAULTS.equals(scopeId) ? "hot_potato" : scopeId, "ab12cd34", 1, "arena_one"));
                    say(p, "Example: " + example, NamedTextColor.GRAY);
                } catch (IllegalArgumentException ex) {
                    say(p, String.join("; ", Placeholders.problems(reward.data())), NamedTextColor.RED);
                }
            }
            if (reward.type().needsHome()) {
                say(p, "Delivered when the player is back in their own world; kept for them if their inventory is full.", NamedTextColor.GRAY);
            }
            reward.problems().forEach(problem -> say(p, "✘ " + problem, NamedTextColor.RED));
        }

        private void test(Player p) {
            if (!mayEdit(p)) {
                return;
            }
            if (!reward.valid()) {
                say(p, "Fix the red lines first.", NamedTextColor.RED);
                return;
            }
            StudioDelivery.Outcome outcome = ui.test(p, reward, scopeId);
            NamedTextColor color = switch (outcome.result()) {
                case DELIVERED -> NamedTextColor.GREEN;
                case WAITING -> NamedTextColor.YELLOW;
                case FAILED -> NamedTextColor.RED;
            };
            say(p, "Test: " + outcome.result() + " - " + outcome.detail(), color);
        }
    }

    // ------------------------------------------------------------------ copy and confirm

    /** Copies a reward to another game's same condition. */
    public static final class CopyTarget extends Menu {

        private final StudioUi ui;
        private final String from;
        private final RewardCondition condition;
        private final StudioReward reward;

        CopyTarget(StudioUi ui, String from, RewardCondition condition, StudioReward reward) {
            super(6, Component.text("Copy to which game?"));
            this.ui = ui;
            this.from = from;
            this.condition = condition;
            this.reward = reward;
        }

        @Override
        protected void render() {
            List<String> targets = new ArrayList<>();
            targets.add(StudioConfig.DEFAULTS);
            ui.core().games().all().stream().map(GameDefinition::id).sorted().forEach(targets::add);
            int slot = 10;
            for (String target : targets) {
                if (target.equals(from)) {
                    continue;
                }
                Material icon = StudioConfig.DEFAULTS.equals(target) ? Material.NETHER_STAR
                        : ui.core().games().find(target).map(GameDefinition::icon).orElse(Material.PAPER);
                set(slot, StudioUi.button(icon, ui.scopeName(target), NamedTextColor.GOLD, "Click to copy here"), c -> {
                    if (guard(c.player())) {
                        StudioReward copy = reward.withId(ui.studio().newId());
                        if (ui.save(c.player(), target, condition, copy)) {
                            say(c.player(), "Copied to " + ui.scopeName(target) + ".", NamedTextColor.GREEN);
                        }
                        new Rewards(ui, target, condition).open(c.player());
                    }
                });
                slot += slot % 9 == 7 ? 3 : 1;
            }
            set(45, StudioUi.button(Material.ARROW, "Back", NamedTextColor.WHITE),
                    c -> new Editor(ui, from, condition, reward, false).open(c.player()));
            fill(FILLER);
        }
    }

    /** Yes or no. */
    public static final class Confirm extends Menu {

        private final Runnable yes;
        private final Runnable no;
        private final String question;

        Confirm(StudioUi ui, String question, Runnable yes, Runnable no) {
            super(3, StudioUi.title(question));
            this.question = question;
            this.yes = yes;
            this.no = no;
        }

        @Override
        protected void render() {
            set(11, StudioUi.button(Material.LIME_CONCRETE, "Yes", NamedTextColor.GREEN, question), c -> {
                if (guard(c.player())) {
                    yes.run();
                }
            });
            set(15, StudioUi.button(Material.RED_CONCRETE, "No, go back", NamedTextColor.RED), c -> no.run());
            fill(FILLER);
        }
    }
}
