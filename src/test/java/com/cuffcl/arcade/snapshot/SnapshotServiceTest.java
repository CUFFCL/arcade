package com.cuffcl.arcade.snapshot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.cuffcl.arcade.support.ArcadeTestBase;
import java.nio.file.Files;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

class SnapshotServiceTest extends ArcadeTestBase {

    private PlayerMock richPlayer() {
        PlayerMock p = server.addPlayer("Rich");
        p.teleport(new Location(home, 123.25, 71, -456.75, 33f, -12f));
        p.getInventory().setItem(0, new ItemStack(Material.NETHERITE_SWORD));
        p.getInventory().setItem(8, new ItemStack(Material.GOLDEN_APPLE, 5));
        p.getInventory().setItem(30, new ItemStack(Material.OAK_LOG, 64));
        p.getInventory().setChestplate(new ItemStack(Material.DIAMOND_CHESTPLATE));
        p.getInventory().setItemInOffHand(new ItemStack(Material.SHIELD));
        p.getInventory().setHeldItemSlot(8);
        p.setLevel(30);
        p.setExp(0.25f);
        p.setHealth(13);
        p.setFoodLevel(9);
        p.setGameMode(GameMode.SURVIVAL);
        p.setAllowFlight(true);
        p.setFireTicks(40);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 6000, 2));
        return p;
    }

    @Test
    void captureApplyRestoreIsExact() {
        PlayerMock p = richPlayer();
        SnapshotService service = core.snapshots();
        PlayerSnapshot snap = service.capture(p, "session-a");
        service.applyArenaState(p, "session-a");
        assertTrue(p.getInventory().isEmpty());
        assertEquals(GameMode.ADVENTURE, p.getGameMode());
        assertEquals(0, p.getLevel());
        assertTrue(p.getActivePotionEffects().isEmpty());
        assertEquals("session-a", service.activeSessionMarker(p).orElseThrow());
        service.freeze(p);
        assertTrue(service.isFrozen(p));

        p.getInventory().addItem(new ItemStack(Material.BAKED_POTATO));
        assertTrue(service.restoreState(p, snap));
        assertFalse(service.isFrozen(p));
        assertEquals(Material.NETHERITE_SWORD, p.getInventory().getItem(0).getType());
        assertEquals(5, p.getInventory().getItem(8).getAmount());
        assertEquals(64, p.getInventory().getItem(30).getAmount());
        assertEquals(Material.DIAMOND_CHESTPLATE, p.getInventory().getChestplate().getType());
        assertEquals(Material.SHIELD, p.getInventory().getItemInOffHand().getType());
        assertFalse(p.getInventory().contains(Material.BAKED_POTATO), "minigame items never leak out of the match");
        assertEquals(8, p.getInventory().getHeldItemSlot());
        assertEquals(30, p.getLevel());
        assertEquals(0.25f, p.getExp(), 1.0E-4);
        assertEquals(13, p.getHealth(), 1.0E-6);
        assertEquals(9, p.getFoodLevel());
        assertEquals(GameMode.SURVIVAL, p.getGameMode());
        assertTrue(p.getAllowFlight());
        assertNotNull(p.getPotionEffect(PotionEffectType.SPEED));
        assertEquals(2, p.getPotionEffect(PotionEffectType.SPEED).getAmplifier());
        assertTrue(service.activeSessionMarker(p).isEmpty());
        assertEquals("session-a", service.restoredMarker(p).orElseThrow());
        Location back = service.returnLocation(snap);
        assertEquals(123.25, back.getX(), 1.0E-6);
        assertEquals(-456.75, back.getZ(), 1.0E-6);
        assertEquals(33f, back.getYaw(), 1.0E-4);
    }

    @Test
    void codecRoundTripPreservesEverything() {
        PlayerMock p = richPlayer();
        PlayerSnapshot snap = core.snapshots().capture(p, "session-b");
        PlayerSnapshot back = SnapshotCodec.decode(SnapshotCodec.encode(snap));
        assertEquals(snap.playerId(), back.playerId());
        assertEquals(snap.sessionId(), back.sessionId());
        assertEquals(snap.x(), back.x(), 1.0E-9);
        assertEquals(snap.yaw(), back.yaw(), 1.0E-4);
        assertEquals(snap.level(), back.level());
        assertEquals(snap.health(), back.health(), 1.0E-9);
        assertEquals(snap.gameMode(), back.gameMode());
        assertEquals(snap.itemStackCount(), back.itemStackCount());
        assertEquals(Material.OAK_LOG, back.storage()[30].getType());
        assertEquals(64, back.storage()[30].getAmount());
        assertNull(back.storage()[1]);
        assertEquals(1, back.effects().size());
        assertEquals(snap.heldSlot(), back.heldSlot());
    }

    @Test
    void journalWritesReadsAndOnlyDeletesMatchingSession() throws Exception {
        PlayerMock p = richPlayer();
        RecoveryJournal journal = core.journal();
        PlayerSnapshot snap = core.snapshots().capture(p, "session-c");
        journal.write(snap).join();
        assertTrue(journal.has(p.getUniqueId()));
        assertTrue(Files.exists(journal.directory().resolve(p.getUniqueId() + ".snapshot.yml")));
        assertEquals("session-c", journal.read(p.getUniqueId()).join().orElseThrow().sessionId());
        journal.delete(p.getUniqueId(), "other-session").join();
        assertTrue(journal.has(p.getUniqueId()), "a different session must not delete the journal");
        journal.delete(p.getUniqueId(), "session-c").join();
        assertFalse(journal.has(p.getUniqueId()));
        assertTrue(journal.read(p.getUniqueId()).join().isEmpty());
        assertTrue(journal.read(UUID.randomUUID()).join().isEmpty());
    }

    @Test
    void crashRecoveryRestoresOnJoin() {
        PlayerMock p = richPlayer();
        PlayerSnapshot snap = core.snapshots().capture(p, "crashed-session");
        core.journal().write(snap).join();
        core.snapshots().applyArenaState(p, "crashed-session");
        p.teleport(new Location(arenaWorld, 5, 80, 5));
        p.disconnect();
        p.reconnect();
        waitUntil(() -> "world".equals(p.getWorld().getName()) && !core.journal().has(p.getUniqueId()), 300);
        assertEquals(Material.NETHERITE_SWORD, p.getInventory().getItem(0).getType());
        assertEquals(123.25, p.getLocation().getX(), 1.0E-6);
        assertEquals(GameMode.SURVIVAL, p.getGameMode());
    }

    @Test
    void recoveryAfterAlreadyRestoredStateOnlyReturnsHome() {
        PlayerMock p = richPlayer();
        PlayerSnapshot snap = core.snapshots().capture(p, "half-done");
        core.journal().write(snap).join();
        core.snapshots().applyArenaState(p, "half-done");
        core.snapshots().restoreState(p, snap);
        p.getInventory().setItem(1, new ItemStack(Material.EMERALD, 3));
        p.teleport(new Location(arenaWorld, 100, 66, 100));
        createArena("recovery", "hot_potato", arenaWorld, 100, 65, 100, 8);
        p.disconnect();
        p.reconnect();
        waitUntil(() -> "world".equals(p.getWorld().getName()) && !core.journal().has(p.getUniqueId()), 300);
        assertEquals(3, p.getInventory().getItem(1).getAmount(), "items gained after the restore are kept (no rollback)");
        assertEquals(Material.NETHERITE_SWORD, p.getInventory().getItem(0).getType());
    }
}
