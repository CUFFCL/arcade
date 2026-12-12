package com.cuffcl.arcade.ui;

import com.cuffcl.arcade.ArcadeCore;
import com.cuffcl.arcade.api.event.ArcadeInviteEvent;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.config.RewardSettings;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.session.GameSession;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Builds and sends event invitations, reminders and queue extension notices. */
public final class InvitationBroadcaster {

    public static final String JOIN_PERMISSION = "arcade.join";

    private final ArcadeCore core;

    public InvitationBroadcaster(ArcadeCore core) {
        this.core = core;
    }

    /** Online players who should receive invitations. */
    public List<Player> audience() {
        List<Player> out = new ArrayList<>();
        var queue = core.settings().queue();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.hasPermission(JOIN_PERMISSION) || core.sessions().sessionOf(p) != null) {
                continue;
            }
            String world = p.getWorld().getName().toLowerCase(Locale.ROOT);
            if (queue.blockedWorlds().contains(world)
                    || !queue.allowedWorlds().isEmpty() && !queue.allowedWorlds().contains(world)) {
                continue;
            }
            if (!core.profiles().get(p).invites) {
                continue;
            }
            out.add(p);
        }
        return out;
    }

    public static String format(long value) {
        return NumberFormat.getIntegerInstance(Locale.US).format(value);
    }

    private TagResolver common(GameSession session) {
        RewardSettings rewards = core.config().current().rewards();
        long topCurrency = rewards.placement(1).currency();
        long xp = rewards.participation().battlePassXp() + rewards.placement(1).battlePassXp()
                + rewards.winnerBonus().battlePassXp();
        boolean tokens = rewards.winnerBonus().tokens() > 0 || rewards.winnerBonus().tokenChance() > 0
                || rewards.placement(1).tokens() > 0 || rewards.placement(1).tokenChance() > 0;
        String id = session.gameId();
        Messages m = core.messages();
        int minutes = Math.max(1, Math.round(session.definition().typicalSeconds() / 60f));
        return TagResolver.resolver(
                Messages.ph("game", session.displayName()),
                Messages.comp("game_title", m.get("games." + id + ".title")),
                Messages.comp("icon", m.get("games." + id + ".icon")),
                Messages.comp("tagline", m.get("games." + id + ".tagline")),
                Messages.ph("currency", format(topCurrency)),
                Messages.ph("currency_name", rewards.currencyName()),
                Messages.ph("bp_xp", format(xp)),
                Messages.comp("token_line", tokens ? m.get("invite.token-line") : Component.empty()),
                Messages.ph("seconds", Math.max(0, session.secondsUntilStart())),
                Messages.ph("joined", session.queued().size()),
                Messages.ph("minutes", minutes));
    }

    private Component joinButton(GameSession session, TagResolver common) {
        Messages m = core.messages();
        Component hover = Component.join(JoinConfiguration.newlines(),
                m.lines("invite.hover", common));
        return m.get("invite.button", common)
                .clickEvent(ClickEvent.runCommand("/join " + session.gameId()))
                .hoverEvent(HoverEvent.showText(hover));
    }

    public void broadcastInvite(GameSession session) {
        ArcadeInviteEvent event = new ArcadeInviteEvent(session);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !core.settings().queue().broadcastInvitation()) {
            return;
        }
        TagResolver common = common(session);
        TagResolver all = TagResolver.resolver(common, Messages.comp("join_button", joinButton(session, common)));
        List<Component> lines = core.messages().lines("invite.box", all);
        List<Player> audience = audience();
        for (Player p : audience) {
            for (Component line : lines) {
                p.sendMessage(line);
            }
        }
        core.sounds().play(audience, SoundIds.INVITE);
        core.logger().info("Invitation sent for " + session.gameId() + " (" + session.shortId() + ") to "
                + audience.size() + " player(s)");
    }

    public void broadcastReminder(GameSession session, int seconds) {
        TagResolver common = TagResolver.resolver(common(session), Messages.ph("seconds", seconds));
        Component line = core.messages().prefixed("invite.reminder",
                TagResolver.resolver(common, Messages.comp("join_button", joinButton(session, common))));
        for (Player p : audience()) {
            p.sendMessage(line);
        }
        for (UUID id : session.queued()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                core.sounds().play(p, SoundIds.LOADING_TICK);
            }
        }
    }

    public void broadcastExtension(GameSession session, int needed, int seconds) {
        TagResolver common = TagResolver.resolver(common(session), Messages.ph("needed", needed),
                Messages.ph("extension", seconds));
        Component line = core.messages().prefixed(needed == 1 ? "invite.extension-one" : "invite.extension",
                TagResolver.resolver(common, Messages.comp("join_button", joinButton(session, common))));
        List<Player> audience = new ArrayList<>(audience());
        for (UUID id : session.queued()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
                audience.add(p);
            }
        }
        for (Player p : audience) {
            p.sendMessage(line);
        }
        core.sounds().play(audience, SoundIds.QUEUE_EXTEND);
    }
}
