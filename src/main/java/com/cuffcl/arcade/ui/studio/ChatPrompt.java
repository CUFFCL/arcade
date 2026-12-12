package com.cuffcl.arcade.ui.studio;

import io.papermc.paper.event.player.AsyncChatEvent;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

/**
 * Asks a staff member to type one line in chat (a command, a permission node, a name). The line is
 * taken out of public chat, never broadcast, and handed to the editor on the main thread. Typing
 * {@code cancel} or waiting two minutes cancels.
 */
public final class ChatPrompt implements Listener {

    private record Pending(Consumer<String> answer, Runnable cancelled, long expires) { }

    private final Plugin plugin;
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();

    public ChatPrompt(Plugin plugin) {
        this.plugin = plugin;
    }

    public void ask(Player player, String question, Consumer<String> answer, Runnable cancelled) {
        player.closeInventory();
        pending.put(player.getUniqueId(), new Pending(answer, cancelled, System.currentTimeMillis() + 120_000));
        player.sendMessage(Component.text("» ", NamedTextColor.GOLD).append(Component.text(question, NamedTextColor.YELLOW)));
        player.sendMessage(Component.text("  Type it in chat (only you see it), or type ", NamedTextColor.GRAY)
                .append(Component.text("cancel", NamedTextColor.WHITE)).append(Component.text(".", NamedTextColor.GRAY)));
    }

    public boolean waiting(Player player) {
        return pending.containsKey(player.getUniqueId());
    }

    /** Hands a typed line to the waiting prompt (also used by tests). Returns false if nothing was waiting. */
    public boolean answer(Player player, String text) {
        Pending p = pending.remove(player.getUniqueId());
        if (p == null) {
            return false;
        }
        if (System.currentTimeMillis() > p.expires() || text.trim().equalsIgnoreCase("cancel")) {
            player.sendMessage(Component.text("Cancelled.", NamedTextColor.GRAY));
            p.cancelled().run();
            return true;
        }
        p.answer().accept(text.trim());
        return true;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (!pending.containsKey(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        Bukkit.getScheduler().runTask(plugin, () -> answer(player, text));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        pending.remove(event.getPlayer().getUniqueId());
    }
}
