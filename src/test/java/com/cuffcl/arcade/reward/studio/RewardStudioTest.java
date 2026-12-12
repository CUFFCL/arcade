package com.cuffcl.arcade.reward.studio;

import com.cuffcl.arcade.api.event.ArcadeRewardActionEvent;
import com.cuffcl.arcade.api.event.ArcadeRewardEvent;
import com.cuffcl.arcade.reward.EconomyRewardProvider;
import com.cuffcl.arcade.reward.PlannedReward;
import com.cuffcl.arcade.reward.RewardService;
import com.cuffcl.arcade.storage.MemoryStorageBackend;
import com.cuffcl.arcade.storage.StorageBackend;
import com.cuffcl.arcade.storage.StorageService;
import com.cuffcl.arcade.support.ArcadeTestBase;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Reward Studio: configuration, planning and real delivery, exactly once. The legacy integer
 * custom-model-data API is used on purpose: it is still how most servers mark their custom items.
 */
@SuppressWarnings("deprecation")
class RewardStudioTest extends ArcadeTestBase {

    static final class FakeEconomy implements EconomyRewardProvider {
        final Map<UUID, Long> balances = new HashMap<>();
        boolean failing;

        @Override
        public String id() {
            return "fake";
        }

        @Override
        public boolean deposit(OfflinePlayer player, long amount) {
            if (failing) {
                return false;
            }
            balances.merge(player.getUniqueId(), amount, Long::sum);
            return true;
        }
    }

    private Path folder() throws Exception {
        Path dir = Files.createTempDirectory("studio");
        dir.toFile().deleteOnExit();
        return dir;
    }

    private static StudioReward reward(RewardType type, long amount, String data) {
        return new StudioReward("r" + Integer.toString(Math.abs((type.name() + data + amount).hashCode()) % 100000, 36), type, "",
                true, amount, 1.0, data, Map.of());
    }

    private static ItemStack fancySword() {
        ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
        sword.editMeta(meta -> {
            meta.displayName(Component.text("Arcade Champion"));
            meta.lore(List.of(Component.text("Won at Balley")));
            meta.addEnchant(Enchantment.SHARPNESS, 5, true);
            meta.setCustomModelData(4242);
            meta.getPersistentDataContainer().set(new NamespacedKey("arcadetest", "tier"), PersistentDataType.STRING, "gold");
        });
        return sword;
    }

    private record Rig(StorageService storage, RewardService service, FakeEconomy economy, RewardStudio studio) {
        void stop() {
            studio.shutdown();
            storage.shutdown();
        }
    }

    private Rig rig(MemoryStorageBackend backend, Predicate<Player> home) throws Exception {
        StorageService storage = new StorageService(Logger.getLogger("test"), backend);
        RewardService service = new RewardService(storage, core.mainThread(), Logger.getLogger("test"));
        FakeEconomy economy = new FakeEconomy();
        service.registerEconomy(economy);
        RewardStudio studio = new RewardStudio(folder(), Logger.getLogger("test"));
        service.studio(studio, home, (p, k, l) -> p.sendMessage(Component.text(k + ":" + l)));
        return new Rig(storage, service, economy, studio);
    }

    private static PlannedReward slot(UUID player, String session, StudioReward r, int place) {
        return PlannedReward.studio(session, player, "Steve", "balley", "studio:g:win:" + r.id(), place, "arena_one", r.encode());
    }

    private void settle(CompletableFuture<?> f) {
        waitUntil(f::isDone, 400);
    }

    // ------------------------------------------------------------------ configuration

    @Test
    void conditionsParseAndMatchTheRightPlayers() {
        assertTrue(RewardCondition.parse("win").matches(1, -1));
        assertFalse(RewardCondition.parse("win").matches(2, -1));
        assertTrue(RewardCondition.parse("place:2").matches(2, -1));
        assertFalse(RewardCondition.parse("place:2").matches(3, -1));
        assertTrue(RewardCondition.parse("top:3").matches(3, -1));
        assertFalse(RewardCondition.parse("top:3").matches(4, -1));
        assertTrue(RewardCondition.parse("participation").matches(9, -1));
        assertTrue(RewardCondition.parse("wins:3").matches(1, 3), "the third win");
        assertFalse(RewardCondition.parse("wins:3").matches(1, 4), "once only");
        assertFalse(RewardCondition.parse("wins:3").matches(1, -1), "unknown count: not paid");
        assertNull(RewardCondition.parse("place:0"));
        assertNull(RewardCondition.parse("nonsense"));
    }

    @Test
    void addEditDeleteAndDuplicateAreSavedAndSurviveARestart() throws Exception {
        Path dir = folder();
        RewardStudio studio = new RewardStudio(dir, Logger.getLogger("test"));
        RewardCondition win = RewardCondition.parse("win");
        StudioReward money = new StudioReward(studio.newId(), RewardType.MONEY, "Winner's purse", true, 500, 1.0, "", Map.of());
        StudioReward item = new StudioReward(studio.newId(), RewardType.ITEM, "", true, 2, 0.5, ItemCodec.encode(fancySword()), Map.of());
        assertTrue(studio.edit(c -> c.editRewards("balley", win, l -> {
            l.add(money);
            l.add(item);
            return l;
        }), "Admin", "add"));
        studio.edit(c -> c.editRewards("balley", win, l -> {
            l.replaceAll(r -> r.id().equals(money.id()) ? r.withAmount(750).withEnabled(false) : r);
            return l;
        }), "Admin", "edit");
        studio.edit(c -> c.editRewards("hexfall", win, l -> {
            l.add(item.withId(studio.newId()));
            return l;
        }), "Admin", "duplicate");
        studio.edit(c -> c.setUseDefaults("hexfall", false), "Admin", "defaults off");
        studio.flush();
        assertTrue(Files.exists(dir.resolve(RewardStudio.FILE)));

        RewardStudio again = new RewardStudio(dir, Logger.getLogger("test"));
        again.load();
        assertEquals(List.of(), again.issues());
        List<StudioReward> blast = again.config().scope("balley").under(win);
        assertEquals(2, blast.size());
        assertEquals(750, blast.get(0).amount());
        assertFalse(blast.get(0).enabled());
        assertEquals("Winner's purse", blast.get(0).label());
        assertEquals(0.5, blast.get(1).chance());
        assertEquals(1, again.config().scope("hexfall").under(win).size());
        assertFalse(again.config().scope("hexfall").useDefaults());

        again.edit(c -> c.editRewards("balley", win, l -> {
            l.removeIf(r -> r.id().equals(money.id()));
            return l;
        }), "Admin", "delete");
        again.flush();
        RewardStudio third = new RewardStudio(dir, Logger.getLogger("test"));
        third.load();
        assertEquals(1, third.config().scope("balley").under(win).size());
        assertTrue(Files.readString(dir.resolve(RewardStudio.AUDIT)).contains("EDIT by Admin: delete"));
        assertTrue(Files.exists(dir.resolve(RewardStudio.FILE + ".bak")), "the previous version is kept");
        studio.shutdown();
        again.shutdown();
        third.shutdown();
    }

    @Test
    void anItemKeepsItsNameLoreEnchantmentsModelDataAndPluginData() {
        ItemStack back = ItemCodec.decode(ItemCodec.encode(fancySword()));
        assertNotNull(back);
        assertEquals(Material.DIAMOND_SWORD, back.getType());
        assertEquals(Component.text("Arcade Champion"), back.getItemMeta().displayName());
        assertEquals(List.of(Component.text("Won at Balley")), back.getItemMeta().lore());
        assertEquals(5, back.getEnchantmentLevel(Enchantment.SHARPNESS));
        assertEquals(4242, back.getItemMeta().getCustomModelData());
        assertEquals("gold", back.getItemMeta().getPersistentDataContainer().get(new NamespacedKey("arcadetest", "tier"),
                PersistentDataType.STRING));
        assertNull(ItemCodec.decode("b:not base64!"), "garbage is refused, not crashed on");
        assertEquals(Material.DIAMOND, ItemCodec.decode("m:diamond").getType(), "a plain item in a hand-written file");
        assertNull(ItemCodec.decode("m:not_an_item"));
    }

    @Test
    void rewardsThatCouldRunAnythingAreValidated() {
        assertFalse(reward(RewardType.CONSOLE_COMMAND, 1, "give {player} diamond {amount}").valid(), "unknown placeholder");
        assertFalse(reward(RewardType.CONSOLE_COMMAND, 1, "/give {player} diamond").valid(), "leading slash");
        assertFalse(reward(RewardType.CONSOLE_COMMAND, 1, "say hi\nop {player}").valid(), "line break");
        assertTrue(reward(RewardType.CONSOLE_COMMAND, 1, "give {player} diamond 1").valid());
        assertFalse(reward(RewardType.PERMISSION, 1, "bad node with spaces").valid());
        assertFalse(reward(RewardType.CUSTOM_ACTION, 1, "Bad Action").valid());
        assertFalse(new StudioReward("ab12", RewardType.CUSTOM_ACTION, "", true, 1, 1, "crate", Map.of("x", "a b;c")).valid(),
                "parameters cannot smuggle text into a command");
        assertFalse(reward(RewardType.ITEM, 1, "").valid(), "no item chosen");
        assertFalse(reward(RewardType.MONEY, 0, "").valid());
        assertFalse(new StudioReward("ab12", RewardType.MONEY, "", true, 5, 0, "", Map.of()).valid(), "0% chance");
        Placeholders.Values evil = new Placeholders.Values("x; op me", UUID.randomUUID(), "balley", "m1", 1, "");
        assertFalse(Placeholders.safe(evil), "a name that is not a name never reaches a command");
    }

    // ------------------------------------------------------------------ planning

    @Test
    void planningPaysTheRightPlayersOnceAndOnlyForMatchesThatCount() {
        RewardCondition win = RewardCondition.parse("win");
        StudioReward cash = reward(RewardType.MONEY, 500, "");
        StudioReward second = reward(RewardType.MONEY, 250, "");
        StudioReward all = reward(RewardType.MONEY, 50, "");
        StudioReward milestone = reward(RewardType.XP, 100, "");
        StudioConfig config = StudioConfig.empty()
                .editRewards("balley", win, l -> List.of(cash))
                .editRewards("balley", RewardCondition.parse("place:2"), l -> List.of(second))
                .editRewards(StudioConfig.DEFAULTS, RewardCondition.parse("participation"), l -> List.of(all))
                .editRewards(StudioConfig.DEFAULTS, RewardCondition.parse("wins:3"), l -> List.of(milestone));
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        StudioPlanner.Input in = new StudioPlanner.Input("m1", "balley", "arena", List.of(a, b, c), Map.of(), 3, 3,
                Map.of(a, 3), Map.of(a, 3));
        List<PlannedReward> plan = StudioPlanner.plan(in, config, new Random(1));
        assertEquals(6, plan.size(), plan.toString());
        assertEquals(3, plan.stream().filter(p -> p.playerId().equals(a)).count(), "win, participation and the 3rd-win milestone");
        assertEquals(2, plan.stream().filter(p -> p.playerId().equals(b)).count(), "second place and participation");
        assertEquals(1, plan.stream().filter(p -> p.playerId().equals(c)).count(), "participation");
        assertEquals(plan.size(), plan.stream().map(p -> p.playerId() + p.slot()).distinct().count(), "every slot unique");

        StudioPlanner.Input tiny = new StudioPlanner.Input("m2", "balley", "arena", List.of(a, b), Map.of(), 2, 3, Map.of(), Map.of());
        assertEquals(List.of(), StudioPlanner.plan(tiny, config, new Random(1)), "too small to count: nothing");

        StudioConfig noDefaults = config.setUseDefaults("balley", false);
        assertEquals(2, StudioPlanner.plan(in, noDefaults, new Random(1)).size(), "defaults switched off");
        StudioConfig disabled = config.editRewards("balley", win, l -> List.of(cash.withEnabled(false)));
        assertEquals(5, StudioPlanner.plan(in, disabled, new Random(1)).size());

        StudioReward lucky = cash.withChance(0.3);
        StudioConfig chance = StudioConfig.empty().editRewards("balley", RewardCondition.parse("participation"), l -> List.of(lucky));
        List<UUID> many = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            many.add(UUID.randomUUID());
        }
        StudioPlanner.Input big = new StudioPlanner.Input("m3", "balley", "arena", many, Map.of(), 1000, 3, Map.of(), Map.of());
        int hits = StudioPlanner.plan(big, chance, new Random(9)).size();
        assertTrue(hits > 230 && hits < 370, "about 30%: " + hits);
        assertEquals(hits, StudioPlanner.plan(big, chance, new Random(9)).size(), "the same seed rolls the same");
    }

    // ------------------------------------------------------------------ delivery

    @Test
    void anItemIsDeliveredOnceAndOnlyWhenThePlayerIsHome() throws Exception {
        AtomicBoolean home = new AtomicBoolean(false);
        Rig rig = rig(new MemoryStorageBackend(), p -> home.get());
        PlayerMock steve = server.addPlayer("Steve");
        StudioReward sword = reward(RewardType.ITEM, 1, ItemCodec.encode(fancySword()));
        PlannedReward p = slot(steve.getUniqueId(), "m1", sword, 1);
        var first = rig.service().payoutOne(p);
        settle(first);
        assertEquals(RewardService.Outcome.WAITING, first.join(), "still in the match: waits");
        assertFalse(steve.getInventory().contains(Material.DIAMOND_SWORD));
        assertEquals(1, rig.service().waitingCount(steve.getUniqueId()));

        home.set(true);
        rig.service().retryPending(steve);
        assertTrue(steve.getInventory().contains(Material.DIAMOND_SWORD), "delivered when home");
        ItemStack got = steve.getInventory().getItem(steve.getInventory().first(Material.DIAMOND_SWORD));
        assertEquals(4242, got.getItemMeta().getCustomModelData(), "a faithful copy");
        assertEquals(0, rig.service().waitingCount(steve.getUniqueId()));

        rig.service().retryPending(steve);
        server.getScheduler().performTicks(5);
        assertEquals(1, countOf(steve, Material.DIAMOND_SWORD), "never twice");
        var again = rig.service().payoutOne(p);
        settle(again);
        assertEquals(RewardService.Outcome.DUPLICATE, again.join(), "a repeated match end pays nothing");
        rig.stop();
    }

    private static int countOf(PlayerMock p, Material m) {
        int n = 0;
        for (ItemStack s : p.getInventory().getStorageContents()) {
            if (s != null && s.getType() == m) {
                n += s.getAmount();
            }
        }
        return n;
    }

    @Test
    void aFullInventoryKeepsTheItemUntilThereIsRoom() throws Exception {
        Rig rig = rig(new MemoryStorageBackend(), p -> true);
        PlayerMock steve = server.addPlayer("Steve");
        for (int i = 0; i < 36; i++) {
            steve.getInventory().setItem(i, new ItemStack(Material.DIRT, 64));
        }
        StudioReward gold = reward(RewardType.ITEM, 3, ItemCodec.encode(new ItemStack(Material.GOLD_INGOT)));
        var f = rig.service().payoutOne(slot(steve.getUniqueId(), "m4", gold, 1));
        settle(f);
        assertEquals(RewardService.Outcome.WAITING, f.join());
        assertEquals(36 * 64, countOf(steve, Material.DIRT), "nothing was dropped or replaced");
        assertEquals(0, countOf(steve, Material.GOLD_INGOT));
        steve.getInventory().setItem(0, null);
        rig.service().retryPending(steve);
        assertEquals(3, countOf(steve, Material.GOLD_INGOT), "delivered once there was room");
        rig.stop();
    }

    @Test
    void minigameClaimCollectsWhatWaitsOnceThereIsRoom() {
        PlayerMock steve = server.addPlayer("Claimer");
        for (int i = 0; i < 36; i++) {
            steve.getInventory().setItem(i, new ItemStack(Material.DIRT, 64));
        }
        StudioReward gold = reward(RewardType.ITEM, 2, ItemCodec.encode(new ItemStack(Material.GOLD_INGOT)));
        var f = core.rewards().payoutOne(slot(steve.getUniqueId(), "claim1", gold, 1));
        settle(f);
        assertEquals(RewardService.Outcome.WAITING, f.join());
        steve.performCommand("minigame claim");
        assertEquals(0, countOf(steve, Material.GOLD_INGOT), "still no room");
        steve.getInventory().setItem(5, null);
        steve.performCommand("minigame claim");
        assertEquals(2, countOf(steve, Material.GOLD_INGOT));
        steve.performCommand("minigame claim");
        assertEquals(2, countOf(steve, Material.GOLD_INGOT), "claiming again gives nothing more");
    }

    @Test
    void moneyIsPaidOnceAndAFailedPaymentIsRetriedAfterARestart() throws Exception {
        MemoryStorageBackend backend = new MemoryStorageBackend();
        Rig rig = rig(backend, p -> true);
        PlayerMock steve = server.addPlayer("Steve");
        StudioReward cash = reward(RewardType.MONEY, 500, "");
        rig.economy().failing = true;
        var f = rig.service().payoutOne(slot(steve.getUniqueId(), "m5", cash, 1));
        settle(f);
        assertEquals(RewardService.Outcome.FAILED, f.join());
        assertNull(rig.economy().balances.get(steve.getUniqueId()));

        // a restart: new services over the same ledger
        Rig after = rig(backend, p -> true);
        after.economy().failing = false;
        after.service().retryPending(steve);
        waitUntil(() -> after.economy().balances.get(steve.getUniqueId()) != null, 200);
        assertEquals(500L, after.economy().balances.get(steve.getUniqueId()));
        after.service().retryPending(steve);
        server.getScheduler().performTicks(20);
        assertEquals(500L, after.economy().balances.get(steve.getUniqueId()), "paid once");
        rig.stop();
        after.stop();
    }

    @Test
    void manyWinnersAtOnceAreEachPaidOnce() throws Exception {
        Rig rig = rig(new MemoryStorageBackend(), p -> true);
        List<PlayerMock> players = new ArrayList<>();
        List<PlannedReward> plan = new ArrayList<>();
        StudioReward cash = reward(RewardType.MONEY, 100, "");
        for (int i = 0; i < 25; i++) {
            PlayerMock p = server.addPlayer("W" + i);
            players.add(p);
            plan.add(slot(p.getUniqueId(), "m6", cash, 1));
        }
        var all = rig.service().payout(plan);
        var dup = rig.service().payout(plan);
        settle(all);
        settle(dup);
        for (PlayerMock p : players) {
            assertEquals(100L, rig.economy().balances.get(p.getUniqueId()));
        }
        assertTrue(dup.join().stream().allMatch(o -> o == RewardService.Outcome.DUPLICATE));
        rig.stop();
    }

    @Test
    void withoutVaultMoneyAndPermissionsFailCleanly() throws Exception {
        Rig rig = rig(new MemoryStorageBackend(), p -> true);
        rig.service().registerEconomy(null);
        PlayerMock steve = server.addPlayer("Steve");
        Placeholders.Values v = new Placeholders.Values("Steve", steve.getUniqueId(), "balley", "m7", 1, "");
        StudioDelivery.Outcome money = StudioDelivery.deliver(reward(RewardType.MONEY, 5, ""), v, rig.service().studioEnv(), false);
        assertEquals(StudioDelivery.Result.FAILED, money.result());
        assertTrue(money.detail().contains("Vault"));
        StudioDelivery.Outcome perm = StudioDelivery.deliver(reward(RewardType.PERMISSION, 1, "essentials.fly"), v,
                rig.service().studioEnv(), false);
        assertEquals(StudioDelivery.Result.FAILED, perm.result());
        rig.stop();
    }

    @Test
    void anUnknownCustomActionFailsAndAKnownOneReachesItsPluginListenerAndScript() throws Exception {
        Rig rig = rig(new MemoryStorageBackend(), p -> true);
        PlayerMock steve = server.addPlayer("Steve");
        Placeholders.Values v = new Placeholders.Values("Steve", steve.getUniqueId(), "balley", "m8", 1, "arena");
        StudioReward crate = new StudioReward("ab12", RewardType.CUSTOM_ACTION, "", true, 1, 1, "vip_crate", Map.of("tier", "gold"));
        assertEquals(StudioDelivery.Result.FAILED, StudioDelivery.deliver(crate, v, rig.service().studioEnv(), false).result(),
                "nobody handles it: failed, not silently lost");

        List<String> seen = new ArrayList<>();
        rig.studio().registerAction("vip_crate", ctx -> seen.add("plugin " + ctx.params().get("tier") + " " + ctx.playerName()));
        Listener listener = new Listener() {
            @EventHandler
            public void on(ArcadeRewardActionEvent e) {
                seen.add("event " + e.action() + " " + e.placement() + " test=" + e.isTest());
                e.handled();
            }
        };
        server.getPluginManager().registerEvents(listener, plugin);
        Command hook = new Command("arcadehook") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                seen.add("script " + String.join(" ", args));
                return true;
            }
        };
        server.getCommandMap().register("arcadetest", hook);
        StudioDelivery.Outcome ok = StudioDelivery.deliver(crate, v, rig.service().studioEnv(), true);
        assertEquals(StudioDelivery.Result.DELIVERED, ok.result(), ok.detail());
        assertTrue(seen.contains("plugin gold Steve"), seen.toString());
        assertTrue(seen.contains("event vip_crate 1 test=true"), seen.toString());
        assertTrue(seen.stream().anyMatch(s -> s.startsWith("script vip_crate Steve " + steve.getUniqueId() + " balley m8 1 test tier=gold")),
                seen.toString());
        rig.stop();
    }

    @Test
    void consoleCommandsUseOnlySafeValuesAndRunOnce() throws Exception {
        Rig rig = rig(new MemoryStorageBackend(), p -> true);
        PlayerMock steve = server.addPlayer("Steve");
        List<String> ran = new ArrayList<>();
        server.getCommandMap().register("arcadetest", new Command("arcadegive") {
            @Override
            public boolean execute(CommandSender sender, String label, String[] args) {
                ran.add(String.join(" ", args));
                return true;
            }
        });
        StudioReward cmd = reward(RewardType.CONSOLE_COMMAND, 1, "arcadegive {player} {game} {place} {match}");
        var f = rig.service().payoutOne(slot(steve.getUniqueId(), "m9", cmd, 2));
        settle(f);
        assertEquals(RewardService.Outcome.DELIVERED, f.join());
        assertEquals(List.of("Steve balley 2 m9"), ran);
        var again = rig.service().payoutOne(slot(steve.getUniqueId(), "m9", cmd, 2));
        settle(again);
        assertEquals(List.of("Steve balley 2 m9"), ran, "never twice");
        rig.stop();
    }

    @Test
    void anotherPluginCanWithholdARewardAndSeesEveryDelivery() throws Exception {
        Rig rig = rig(new MemoryStorageBackend(), p -> true);
        PlayerMock steve = server.addPlayer("Steve");
        List<String> results = new ArrayList<>();
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void earned(ArcadeRewardEvent.Earned e) {
                if (e.matchId().equals("blocked")) {
                    e.setCancelled(true);
                }
            }

            @EventHandler
            public void delivered(ArcadeRewardEvent.Delivered e) {
                results.add(e.matchId() + ":" + e.result());
            }
        }, plugin);
        StudioReward cash = reward(RewardType.MONEY, 10, "");
        var withheld = rig.service().payoutOne(slot(steve.getUniqueId(), "blocked", cash, 1));
        var paid = rig.service().payoutOne(slot(steve.getUniqueId(), "open", cash, 1));
        settle(withheld);
        settle(paid);
        assertEquals(RewardService.Outcome.WITHHELD, withheld.join());
        assertEquals(10L, rig.economy().balances.get(steve.getUniqueId()));
        assertEquals(List.of("open:DELIVERED"), results);
        rig.stop();
    }

    @Test
    void theLedgerKeepsWaitingRewardsAcrossARestart() throws Exception {
        MemoryStorageBackend backend = new MemoryStorageBackend();
        Rig rig = rig(backend, p -> false);
        PlayerMock steve = server.addPlayer("Steve");
        StudioReward xp = reward(RewardType.XP, 30, "");
        settle(rig.service().payoutOne(slot(steve.getUniqueId(), "m10", xp, 1)));
        waitUntil(() -> {
            try {
                return backend.pendingRewards(steve.getUniqueId()).stream().anyMatch(p -> p.slot().contains(xp.id()));
            } catch (Exception e) {
                return false;
            }
        }, 100);
        Rig after = rig(backend, p -> true);
        int before = steve.getTotalExperience();
        after.service().retryPending(steve);
        waitUntil(() -> steve.getTotalExperience() > before, 200);
        assertEquals(before + 30, steve.getTotalExperience());
        server.getScheduler().performTicks(10);
        assertTrue(backend.pendingRewards(steve.getUniqueId()).isEmpty(), "delivered and recorded");
        assertEquals(StorageBackend.RewardStatus.class, StorageBackend.RewardStatus.WAITING.getClass());
        rig.stop();
        after.stop();
    }
}
