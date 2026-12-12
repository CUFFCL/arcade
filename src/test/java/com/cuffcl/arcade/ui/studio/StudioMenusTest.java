package com.cuffcl.arcade.ui.studio;

import com.cuffcl.arcade.command.Permissions;
import com.cuffcl.arcade.reward.studio.ItemCodec;
import com.cuffcl.arcade.reward.studio.RewardCondition;
import com.cuffcl.arcade.reward.studio.RewardType;
import com.cuffcl.arcade.reward.studio.StudioReward;
import com.cuffcl.arcade.support.ArcadeTestBase;
import com.cuffcl.arcade.ui.menu.Menu;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.permissions.PermissionAttachment;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.entity.PlayerMock;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Reward Studio GUI: who may use it, and that choosing an item never moves or copies one into play. */
class StudioMenusTest extends ArcadeTestBase {

    private PlayerMock staff(boolean commands) {
        PlayerMock p = server.addPlayer("Staff" + server.getOnlinePlayers().size());
        PermissionAttachment a = p.addAttachment(plugin);
        a.setPermission(Permissions.REWARDS, true);
        a.setPermission(Permissions.REWARDS_COMMANDS, commands);
        return p;
    }

    private Menu openMenu(PlayerMock p) {
        var top = p.getOpenInventory() == null ? null : p.getOpenInventory().getTopInventory();
        return top != null && top.getHolder() instanceof Menu m ? m : null;
    }

    private int slotNamed(PlayerMock p, String name) {
        var top = p.getOpenInventory().getTopInventory();
        for (int i = 0; i < top.getSize(); i++) {
            ItemStack it = top.getItem(i);
            if (it != null && it.hasItemMeta() && it.getItemMeta().hasDisplayName()
                    && PlainTextComponentSerializer.plainText().serialize(it.getItemMeta().displayName()).startsWith(name)) {
                return i;
            }
        }
        throw new AssertionError("No '" + name + "' in " + PlainTextComponentSerializer.plainText().serialize(p.getOpenInventory().title()));
    }

    private InventoryClickEvent click(PlayerMock p, int rawSlot) {
        InventoryView view = p.getOpenInventory();
        InventoryClickEvent e = new InventoryClickEvent(view, view.getSlotType(rawSlot), rawSlot, ClickType.LEFT,
                InventoryAction.PICKUP_ALL);
        server.getPluginManager().callEvent(e);
        return e;
    }

    private StudioUi ui() {
        return new StudioUi(core, core.studio(), new ChatPrompt(plugin));
    }

    @Test
    void playersWithoutThePermissionCannotOpenOrSeeIt() {
        PlayerMock player = server.addPlayer("Player");
        player.performCommand("minigame rewards");
        assertFalse(openMenu(player) instanceof StudioMenus.Home);
        var command = plugin.getCommand("minigame");
        assertFalse(command.getTabCompleter().onTabComplete(player, command, "minigame", new String[] {""}).contains("rewards"));
        PlayerMock admin = staff(false);
        admin.performCommand("minigame rewards");
        assertInstanceOf(StudioMenus.Home.class, openMenu(admin));
    }

    @Test
    void walkingFromGameToEditorAndBackWorksAndEveryClickIsCancelled() {
        PlayerMock admin = staff(false);
        ui().open(admin);
        InventoryClickEvent e = click(admin, slotNamed(admin, "Balley"));
        assertTrue(e.isCancelled());
        assertInstanceOf(StudioMenus.Scope.class, openMenu(admin));
        click(admin, slotNamed(admin, "Winning"));
        assertInstanceOf(StudioMenus.Rewards.class, openMenu(admin));
        click(admin, slotNamed(admin, "Add reward"));
        assertInstanceOf(StudioMenus.Types.class, openMenu(admin));
        click(admin, slotNamed(admin, "Item"));
        assertInstanceOf(StudioMenus.Editor.class, openMenu(admin));
        click(admin, slotNamed(admin, "Back"));
        assertInstanceOf(StudioMenus.Rewards.class, openMenu(admin));
    }

    @Test
    void choosingAnItemCopiesItAndTheStaffMemberKeepsTheirs() {
        PlayerMock admin = staff(false);
        ItemStack sword = new ItemStack(Material.NETHERITE_SWORD);
        sword.editMeta(m -> m.displayName(Component.text("Prize")));
        admin.getInventory().setItem(0, sword);
        RewardCondition win = RewardCondition.parse("win");
        StudioReward draft = new StudioReward(core.studio().newId(), RewardType.ITEM, "", true, 1, 1.0, "", Map.of());
        new StudioMenus.Editor(ui(), "balley", win, draft, true).open(admin);
        int bottomFirst = admin.getOpenInventory().getTopInventory().getSize() + 27; // hotbar slot 0 in the raw view
        InventoryClickEvent e = click(admin, bottomFirst);
        assertTrue(e.isCancelled(), "nothing moves");
        assertEquals(Material.NETHERITE_SWORD, admin.getInventory().getItem(0).getType(), "the staff member keeps their item");
        List<StudioReward> saved = core.studio().config().scope("balley").under(win);
        assertEquals(1, saved.size(), "saved as soon as it is valid");
        assertEquals(Component.text("Prize"), ItemCodec.decode(saved.get(0).data()).getItemMeta().displayName());
        // the icon in the editor cannot be taken out
        int itemSlot = 13;
        InventoryClickEvent take = click(admin, itemSlot);
        assertTrue(take.isCancelled());
        assertEquals(1, Arrays.stream(admin.getInventory().getStorageContents())
                .filter(i -> i != null && i.getType() == Material.NETHERITE_SWORD).count(), "no copy appeared");
    }

    @Test
    void commandRewardsNeedTheirOwnPermission() {
        PlayerMock admin = staff(false);
        RewardCondition win = RewardCondition.parse("win");
        new StudioMenus.Types(ui(), "balley", win).open(admin);
        click(admin, slotNamed(admin, RewardType.CONSOLE_COMMAND.label()));
        assertInstanceOf(StudioMenus.Types.class, openMenu(admin), "refused: still choosing");
        PlayerMock trusted = staff(true);
        new StudioMenus.Types(ui(), "balley", win).open(trusted);
        click(trusted, slotNamed(trusted, RewardType.CONSOLE_COMMAND.label()));
        assertInstanceOf(StudioMenus.Editor.class, openMenu(trusted));
    }

    @Test
    void typedTextFillsInTheCommandAndInvalidTextIsRefused() {
        PlayerMock trusted = staff(true);
        RewardCondition win = RewardCondition.parse("win");
        ChatPrompt prompt = new ChatPrompt(plugin);
        StudioUi ui = new StudioUi(core, core.studio(), prompt);
        StudioReward draft = new StudioReward(core.studio().newId(), RewardType.CONSOLE_COMMAND, "", true, 1, 1.0, "", Map.of());
        new StudioMenus.Editor(ui, "hexfall", win, draft, true).open(trusted);
        click(trusted, slotNamed(trusted, "Set the command"));
        assertTrue(prompt.waiting(trusted));
        prompt.answer(trusted, "give {player} diamond {nope}");
        assertTrue(core.studio().config().scope("hexfall").under(win).isEmpty(), "an unknown placeholder is not saved");
        click(trusted, slotNamed(trusted, "Set the command"));
        prompt.answer(trusted, "/give {player} diamond 1");
        List<StudioReward> saved = core.studio().config().scope("hexfall").under(win);
        assertEquals(1, saved.size());
        assertEquals("give {player} diamond 1", saved.get(0).data(), "the leading slash is taken off");
        assertNotNull(openMenu(trusted));
    }

    @Test
    void deletingAsksFirst() {
        PlayerMock admin = staff(false);
        RewardCondition win = RewardCondition.parse("win");
        StudioReward xp = new StudioReward(core.studio().newId(), RewardType.XP, "", true, 10, 1.0, "", Map.of());
        ui().save(admin, "time_bomb", win, xp);
        new StudioMenus.Editor(ui(), "time_bomb", win, xp, false).open(admin);
        click(admin, slotNamed(admin, "Delete"));
        assertInstanceOf(StudioMenus.Confirm.class, openMenu(admin));
        assertEquals(1, core.studio().config().scope("time_bomb").under(win).size(), "nothing deleted yet");
        click(admin, slotNamed(admin, "Yes"));
        assertTrue(core.studio().config().scope("time_bomb").under(win).isEmpty());
        assertEquals(InventoryType.CHEST, admin.getOpenInventory().getTopInventory().getType());
    }
}
