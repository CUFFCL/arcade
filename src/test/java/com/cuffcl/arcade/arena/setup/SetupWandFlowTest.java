package com.cuffcl.arcade.arena.setup;

import com.cuffcl.arcade.arena.Arena;
import com.cuffcl.arcade.arena.ArenaManager;
import com.cuffcl.arcade.support.ArcadePlayerMock;
import com.cuffcl.arcade.support.ArcadeTestBase;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The arena setup wizard end to end through the real commands and wand events: the wand is
 * always handed out (or the admin is told exactly why not), corners are confirmed, and a region
 * is only reported as saved once it was actually recorded.
 */
class SetupWandFlowTest extends ArcadeTestBase {

    /** MockBukkit has no ray tracing; this player aims at {@link #target} (null: the sky). */
    static final class AimingPlayer extends ArcadePlayerMock {
        Block target;

        AimingPlayer(ServerMock server, String name) {
            super(server, name);
        }

        @Override
        public Block getTargetBlockExact(int maxDistance) {
            return target;
        }
    }

    private AimingPlayer admin;
    private SetupService setup;

    @BeforeEach
    void admin() {
        setup = plugin.setup();
        admin = new AimingPlayer(server, "Admin");
        server.addPlayer(admin);
        admin.setOp(true);
        admin.setGameMode(GameMode.CREATIVE);
        floor(arenaWorld, 0, 63, 0, 14);
        admin.teleport(new Location(arenaWorld, 0.5, 64, 0.5, 0, -90));
    }

    private List<String> drain(PlayerMock player) {
        List<String> lines = new ArrayList<>();
        Component c;
        while ((c = player.nextComponentMessage()) != null) {
            lines.add(PlainTextComponentSerializer.plainText().serialize(c));
        }
        return lines;
    }

    private static boolean has(List<String> lines, String text) {
        return lines.stream().anyMatch(l -> l.contains(text));
    }

    private SetupSession session() {
        return setup.session(admin).orElseThrow();
    }

    private int wandSlot(PlayerMock player) {
        for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
            if (setup.wand().isWand(player.getInventory().getItem(slot))) {
                return slot;
            }
        }
        return -1;
    }

    private int wandCount(PlayerMock player) {
        int count = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (setup.wand().isWand(item)) {
                count++;
            }
        }
        return count;
    }

    private PlayerInteractEvent click(PlayerMock player, Action action, World world, int x, int y, int z) {
        PlayerInteractEvent event = new PlayerInteractEvent(player, action, player.getInventory().getItemInMainHand(),
                world.getBlockAt(x, y, z), BlockFace.UP, EquipmentSlot.HAND);
        server.getPluginManager().callEvent(event);
        return event;
    }

    private static boolean denied(PlayerInteractEvent event) {
        return event.useInteractedBlock() == Event.Result.DENY && event.useItemInHand() == Event.Result.DENY;
    }

    /** Creates the Hot Potato arena and records the centre, leaving the wizard on the region step. */
    private void toRegionStep() {
        admin.performCommand("minigame setup create hot_potato test_hotpotato");
        admin.performCommand("minigame setup set");
        assertEquals("bounds", session().current().key());
        drain(admin);
    }

    // ------------------------------------------------------------------ the reported bug

    @Test
    void regionStepRefusesAnEmptySaveThenSavesTheWandSelection() {
        admin.performCommand("minigame setup create hot_potato test_hotpotato");
        int slot = wandSlot(admin);
        assertTrue(slot >= 0 && slot < 9, "wand in the hotbar, was slot " + slot);
        assertEquals(slot, admin.getInventory().getHeldItemSlot(), "wand selected");
        ItemStack wand = admin.getInventory().getItem(slot);
        assertEquals("Arena Selection Wand", PlainTextComponentSerializer.plainText().serialize(wand.getItemMeta().displayName()));
        List<String> lore = wand.getItemMeta().lore().stream().map(PlainTextComponentSerializer.plainText()::serialize).toList();
        assertTrue(lore.contains("Left-click: Corner 1"), lore.toString());
        assertTrue(lore.contains("Right-click: Corner 2"), lore.toString());
        assertTrue(has(drain(admin), "Selection wand given: hotbar slot " + (slot + 1)));

        admin.performCommand("minigame setup set");
        List<String> center = drain(admin);
        assertTrue(has(center, "Arena center saved"), center.toString());
        assertTrue(has(center, "Step 2/3 Playable region"), center.toString());
        assertTrue(has(center, "Recorded 0 (required 1"), center.toString());

        // SAVE SELECTION before choosing corners.
        admin.performCommand("minigame setup region");
        List<String> refused = drain(admin);
        assertTrue(has(refused, "No region selected yet."), refused.toString());
        assertTrue(has(refused, "Left-click Corner 1 and right-click Corner 2 with the setup wand first."), refused.toString());
        assertFalse(refused.stream().anyMatch(l -> l.contains("✔") || l.contains("Saved.") || l.contains("region saved")),
                refused.toString());
        assertNull(session().draft().bounds());
        assertEquals("bounds", session().current().key(), "wizard stays on the region step");
        assertTrue(has(refused, "Recorded 0 (required 1"), refused.toString());

        PlayerInteractEvent left = click(admin, Action.LEFT_CLICK_BLOCK, arenaWorld, -10, 63, -10);
        assertTrue(denied(left), "wand clicks never reach normal gameplay");
        List<String> corner1 = drain(admin);
        assertTrue(has(corner1, "Corner 1 set: -10 63 -10"), corner1.toString());
        assertTrue(has(corner1, "Current: (-10,63,-10) -> (not set)"), corner1.toString());

        click(admin, Action.RIGHT_CLICK_BLOCK, arenaWorld, 10, 72, 10);
        List<String> corner2 = drain(admin);
        assertTrue(has(corner2, "Corner 2 set: 10 72 10"), corner2.toString());
        assertTrue(has(corner2, "Current: (-10,63,-10) -> (10,72,10) • 21x10x21"), corner2.toString());

        admin.performCommand("minigame setup selection");
        assertTrue(has(drain(admin), "Current: (-10,63,-10) -> (10,72,10)"));

        admin.performCommand("minigame setup region");
        List<String> saved = drain(admin);
        assertTrue(has(saved, "✔ Playable region saved. 21x10x21 blocks"), saved.toString());
        assertNotNull(session().draft().bounds());
        assertEquals(1, session().count(session().steps().get(1)), "Recorded becomes 1");
        assertEquals("spectator", session().current().key(), "the wizard proceeds");
        assertTrue(has(saved, "Step 3/3 Spectator spawn"), saved.toString());
    }

    @Test
    void fullFlowIsSavedValidAndSurvivesARestart() {
        toRegionStep();
        admin.performCommand("minigame setup pos1");
        admin.teleport(new Location(arenaWorld, 12.5, 64, 12.5, 0, -90));
        admin.performCommand("minigame setup pos2");
        List<String> corners = drain(admin);
        assertTrue(has(corners, "Corner 1 set: 0 63 0"), corners.toString());
        assertTrue(has(corners, "Corner 2 set: 12 63 12"), corners.toString());
        // A flat selection is refused; raise corner 2 by flying up.
        admin.performCommand("minigame setup region");
        assertTrue(has(drain(admin), "is too small"));
        admin.teleport(new Location(arenaWorld, 12.5, 70, 12.5, 0, -90));
        admin.performCommand("minigame setup pos2");
        assertTrue(has(drain(admin), "Corner 2 set: 12 70 12"));
        admin.performCommand("minigame setup region");
        assertTrue(has(drain(admin), "Playable region saved."));

        admin.teleport(new Location(arenaWorld, 6.5, 66, 6.5));
        admin.performCommand("minigame setup set");
        assertTrue(has(drain(admin), "Spectator spawn saved"));
        admin.performCommand("minigame setup next");
        List<String> checklist = drain(admin);
        assertTrue(has(checklist, "Arena is valid."), checklist.toString());

        admin.performCommand("minigame setup save");
        List<String> after = new ArrayList<>();
        waitUntil(() -> {
            after.addAll(drain(admin));
            return has(after, "saved and enabled");
        }, 200);
        assertTrue(setup.session(admin).isEmpty());
        assertEquals(0, wandCount(admin), "wand taken back when the setup is saved");
        Arena arena = core.arenas().get("test_hotpotato").orElseThrow();
        assertTrue(arena.enabled());
        assertTrue(core.arenas().validate(arena).isValid());

        ArenaManager restarted = new ArenaManager(new File(plugin.getDataFolder(), "arenas.yml"), Runnable::run,
                Logger.getLogger("restart"), core.games());
        restarted.loadNow();
        Arena reloaded = restarted.get("test_hotpotato").orElseThrow();
        assertTrue(reloaded.enabled());
        assertEquals(arena.bounds(), reloaded.bounds());
        assertTrue(restarted.validate(reloaded).isValid(), restarted.validate(reloaded).checks().toString());
    }

    @Test
    void posCommandUsesTheBlockTheAdminLooksAt() {
        toRegionStep();
        admin.target = arenaWorld.getBlockAt(5, 63, -4);
        admin.performCommand("minigame setup pos1");
        assertTrue(has(drain(admin), "Corner 1 set: 5 63 -4"));
        admin.target = null;
        admin.performCommand("minigame setup pos2");
        assertTrue(has(drain(admin), "Corner 2 set: 0 63 0"), "no block in reach: the block under the feet");
    }

    // ------------------------------------------------------------------ incomplete selections

    @Test
    void onlyCornerOneIsRefused() {
        toRegionStep();
        click(admin, Action.LEFT_CLICK_BLOCK, arenaWorld, -10, 63, -10);
        drain(admin);
        admin.performCommand("minigame setup region");
        List<String> lines = drain(admin);
        assertTrue(has(lines, "Corner 2 is missing."), lines.toString());
        assertFalse(lines.stream().anyMatch(l -> l.contains("✔")), lines.toString());
        assertNull(session().draft().bounds());
    }

    @Test
    void onlyCornerTwoIsRefused() {
        toRegionStep();
        click(admin, Action.RIGHT_CLICK_BLOCK, arenaWorld, 10, 70, 10);
        drain(admin);
        admin.performCommand("minigame setup region");
        List<String> lines = drain(admin);
        assertTrue(has(lines, "Corner 1 is missing."), lines.toString());
        assertNull(session().draft().bounds());
    }

    @Test
    void cornersInDifferentWorldsAreRefused() {
        toRegionStep();
        click(admin, Action.LEFT_CLICK_BLOCK, arenaWorld, -10, 63, -10);
        click(admin, Action.RIGHT_CLICK_BLOCK, home, 10, 70, 10);
        assertTrue(has(drain(admin), "different worlds (arcade, world)"));
        admin.performCommand("minigame setup region");
        List<String> lines = drain(admin);
        assertTrue(has(lines, "The two corners are in different worlds. Nothing was saved"), lines.toString());
        assertNull(session().draft().bounds());
    }

    @Test
    void zeroSizeRegionIsRefused() {
        toRegionStep();
        click(admin, Action.LEFT_CLICK_BLOCK, arenaWorld, 3, 63, 3);
        click(admin, Action.RIGHT_CLICK_BLOCK, arenaWorld, 3, 63, 3);
        drain(admin);
        admin.performCommand("minigame setup region");
        List<String> lines = drain(admin);
        assertTrue(has(lines, "Selection 1x1x1 is too small"), lines.toString());
        assertNull(session().draft().bounds());
        assertEquals("bounds", session().current().key());
    }

    @Test
    void sneakRightClickWithoutCornersIsRefusedToo() {
        toRegionStep();
        admin.setSneaking(true);
        click(admin, Action.RIGHT_CLICK_BLOCK, arenaWorld, 0, 63, 0);
        List<String> lines = drain(admin);
        assertTrue(has(lines, "No region selected yet."), lines.toString());
        assertNull(session().draft().bounds());
        assertNull(session().pos2(), "the sneak click performs the step instead of setting a corner");
    }

    // ------------------------------------------------------------------ wand delivery

    @Test
    void fullHotbarPutsTheWandInTheInventoryAndSaysWhere() {
        for (int slot = 0; slot < 9; slot++) {
            admin.getInventory().setItem(slot, new ItemStack(Material.STONE, slot + 1));
        }
        admin.performCommand("minigame setup create hot_potato test_hotpotato");
        assertEquals(9, wandSlot(admin));
        assertTrue(has(drain(admin), "Your hotbar is full, so the selection wand is in your inventory: row 1, column 1."));
        for (int slot = 0; slot < 9; slot++) {
            assertEquals(Material.STONE, admin.getInventory().getItem(slot).getType());
            assertEquals(slot + 1, admin.getInventory().getItem(slot).getAmount(), "hotbar items untouched");
        }
        // Once a hotbar slot frees up, the next region step moves the wand there.
        admin.getInventory().setItem(4, null);
        admin.performCommand("minigame setup set");
        assertEquals(4, wandSlot(admin));
        assertTrue(has(drain(admin), "Selection wand moved to hotbar slot 5"));
    }

    @Test
    void fullInventoryNeverOverwritesItemsAndExplainsTheFallback() {
        for (int slot = 0; slot < 36; slot++) {
            admin.getInventory().setItem(slot, new ItemStack(Material.DIRT, 7));
        }
        admin.performCommand("minigame setup create hot_potato test_hotpotato");
        List<String> lines = drain(admin);
        assertEquals(-1, wandSlot(admin));
        assertTrue(has(lines, "No selection wand: your inventory is full. Nothing was removed."), lines.toString());
        assertTrue(has(lines, "/minigame setup pos1"), lines.toString());
        for (int slot = 0; slot < 36; slot++) {
            assertEquals(Material.DIRT, admin.getInventory().getItem(slot).getType());
            assertEquals(7, admin.getInventory().getItem(slot).getAmount());
        }
        admin.performCommand("minigame setup set");
        assertTrue(has(drain(admin), "No selection wand"), "the region step repeats why there is no wand");

        // The fallback commands complete the step without a wand.
        admin.performCommand("minigame setup pos1");
        admin.teleport(new Location(arenaWorld, 10.5, 70, 10.5, 0, -90));
        admin.performCommand("minigame setup pos2");
        admin.performCommand("minigame setup region");
        assertTrue(has(drain(admin), "Playable region saved."));
        assertNotNull(session().draft().bounds());
    }

    @Test
    void wandCommandRequiresASetupAndNeverDuplicates() {
        admin.performCommand("minigame setup wand");
        assertTrue(has(drain(admin), "You are not setting up an arena"));
        assertEquals(0, wandCount(admin));
        toRegionStep();
        admin.performCommand("minigame setup wand");
        admin.performCommand("minigame setup wand");
        assertEquals(1, wandCount(admin));
    }

    @Test
    void everyActionWithoutASetupSaysSo() {
        // Old chat buttons clicked after a cancel, save or rejoin used to do nothing at all.
        for (String action : List.of("set", "add", "region", "value 3", "undo", "clear", "next", "back", "show", "save",
                "cancel", "wand", "pos1", "pos2", "selection")) {
            admin.performCommand("minigame setup " + action);
            List<String> lines = drain(admin);
            assertTrue(has(lines, "You are not setting up an arena"), action + ": " + lines);
            assertFalse(has(lines, "cancelled"), action + ": " + lines);
        }
    }

    // ------------------------------------------------------------------ lifecycle

    @Test
    void cancelDuringTheRegionStepRemovesOnlyTheWand() {
        admin.getInventory().setItem(3, new ItemStack(Material.DIAMOND_SWORD));
        admin.getInventory().setItem(20, new ItemStack(Material.GOLDEN_APPLE, 5));
        toRegionStep();
        assertEquals(1, wandCount(admin));
        admin.performCommand("minigame setup cancel");
        assertTrue(setup.session(admin).isEmpty());
        assertEquals(0, wandCount(admin));
        assertEquals(Material.DIAMOND_SWORD, admin.getInventory().getItem(3).getType());
        assertEquals(5, admin.getInventory().getItem(20).getAmount());
        assertTrue(core.arenas().get("test_hotpotato").isEmpty(), "nothing saved on cancel");
    }

    @Test
    void disconnectDuringTheRegionStepEndsTheSetupAndRemovesTheWand() {
        admin.getInventory().setItem(8, new ItemStack(Material.BREAD, 3));
        toRegionStep();
        admin.disconnect();
        assertEquals(0, wandCount(admin), "wand removed before the inventory is saved");
        assertEquals(3, admin.getInventory().getItem(8).getAmount());
        assertTrue(setup.session(admin).isEmpty());
        admin.reconnect();
        assertEquals(0, wandCount(admin));
    }

    @Test
    void leftoverWandIsRemovedOnJoin() {
        toRegionStep();
        ItemStack wand = setup.wand().create(core.messages());
        PlayerMock other = server.addPlayer("Other");
        other.getInventory().setItem(0, wand);
        other.disconnect();
        other.reconnect();
        assertEquals(0, wandCount(other));
    }

    @Test
    void wandCannotBeDroppedOrUsedByPlayersWithoutSetup() {
        toRegionStep();
        ItemStack wand = admin.getInventory().getItemInMainHand();
        assertTrue(setup.wand().isWand(wand));
        PlayerDropItemEvent drop = new PlayerDropItemEvent(admin, arenaWorld.dropItem(admin.getLocation(), wand.clone()));
        server.getPluginManager().callEvent(drop);
        assertTrue(drop.isCancelled(), "the wand cannot be dropped");
        assertEquals(1, wandCount(admin));

        PlayerMock player = server.addPlayer("Player");
        player.getInventory().setItem(0, setup.wand().create(core.messages()));
        player.getInventory().setHeldItemSlot(0);
        player.teleport(new Location(arenaWorld, 0.5, 64, 0.5));
        PlayerInteractEvent event = click(player, Action.LEFT_CLICK_BLOCK, arenaWorld, 1, 63, 1);
        assertTrue(denied(event));
        assertEquals(0, wandCount(player), "taken away from a player without setup permission");
        assertNull(session().pos1(), "another player's click never changes the admin's selection");

        PlayerMock staff = server.addPlayer("Staff");
        staff.setOp(true);
        staff.getInventory().setItem(0, setup.wand().create(core.messages()));
        staff.getInventory().setHeldItemSlot(0);
        assertTrue(denied(click(staff, Action.LEFT_CLICK_BLOCK, arenaWorld, 1, 63, 1)));
        assertTrue(has(drain(staff), "You are not setting up an arena"));
        assertEquals(0, wandCount(staff), "a wand without a setup is taken away when used");
    }
}
