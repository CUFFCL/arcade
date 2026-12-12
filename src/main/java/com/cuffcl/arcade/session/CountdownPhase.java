package com.cuffcl.arcade.session;

import com.cuffcl.arcade.api.event.ArcadeMatchStartEvent;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.fx.SoundIds;
import com.cuffcl.arcade.state.GameState;
import com.cuffcl.arcade.util.Ticks;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** 5, 4, 3, 2, 1, GAME NAME, GO! - then gameplay starts on the very same tick. */
final class CountdownPhase implements SessionPhase {

    /** Ticks the game name card is shown before GO. */
    static final int NAME_CARD_TICKS = 12;

    private final GameSession s;
    private int seconds;

    CountdownPhase(GameSession session) {
        this.s = session;
    }

    @Override
    public void enter() {
        seconds = s.options.qa() != null && !s.options.qa().playsCountdown() ? 1 : s.arcade.session().countdownSeconds();
        for (Player p : s.alivePlayers()) {
            Participant participant = s.participants.get(p.getUniqueId());
            if (participant != null && participant.spawn() != null
                    && p.getLocation().distanceSquared(participant.spawn()) > 1.0) {
                s.core.teleporter().teleportNow(p, participant.spawn());
            }
            s.core.snapshots().freeze(p);
        }
        s.hud.bossBar(bossBarText(), 1f, BossBar.Color.WHITE);
        for (Player p : s.viewers()) {
            // hidden during the intro, back for the countdown
            s.hud.showBossBar(p);
        }
    }

    private Component bossBarText() {
        return s.messages.get("countdown.bossbar", Messages.ph("game", s.displayName()),
                Messages.comp("instruction", instruction()));
    }

    @Override
    public void tick() {
        long t = s.stateTicks - 1;
        long countdownTicks = seconds * (long) Ticks.PER_SECOND;
        if (t < countdownTicks && t % Ticks.PER_SECOND == 0) {
            int left = seconds - (int) (t / Ticks.PER_SECOND);
            // only the number changes; the one instruction line stays put under it the whole time
            SessionHud.title(s.viewers(), s.messages.get("countdown.number", Messages.ph("n", left)), instruction(),
                    left == seconds ? 4 : 0, 22, 2);
            s.sounds.play(s.viewers(), SoundIds.COUNTDOWN_TICK, 0.7f + 0.12f * (seconds - left));
            s.hud.bossBar(bossBarText(), left / (float) seconds, BossBar.Color.WHITE);
            try {
                s.game.onCountdown(left);
            } catch (RuntimeException ex) {
                s.fail("countdown", ex);
            }
            return;
        }
        if (t == countdownTicks) {
            SessionHud.title(s.viewers(), s.gameMessage("title"), instruction(), 0, NAME_CARD_TICKS + 4, 0);
            s.sounds.play(s.viewers(), SoundIds.COUNTDOWN_TITLE);
            return;
        }
        if (t >= countdownTicks + NAME_CARD_TICKS) {
            go();
        }
    }

    /** The game's one-line instruction ({@code games.<id>.instruction} in messages.yml). */
    private Component instruction() {
        return s.gameMessage("instruction");
    }

    private void go() {
        // the instruction stays under GO too: some players only look up when the game starts
        SessionHud.title(s.viewers(), s.messages.get("countdown.go"), instruction(), 0, 24, 8);
        s.sounds.play(s.viewers(), SoundIds.COUNTDOWN_GO);
        for (Player p : s.alivePlayers()) {
            s.core.snapshots().unfreeze(p);
        }
        for (Player p : s.viewers()) {
            s.hud.hideBossBar(p);
            s.hud.hideSkipBar(p);
        }
        s.startedAtMillis = System.currentTimeMillis();
        s.gameTicks = 0;
        s.transition(GameState.RUNNING);
        Bukkit.getPluginManager().callEvent(new ArcadeMatchStartEvent(s));
        s.core.logger().info("Event " + s.shortId() + " started with " + s.alivePlayers().size() + " players");
        try {
            s.game.start();
        } catch (RuntimeException ex) {
            s.fail("game start", ex);
        }
    }
}
