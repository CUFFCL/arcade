package com.cuffcl.arcade;

import com.cuffcl.arcade.arena.ArenaManager;
import com.cuffcl.arcade.arena.ArenaRestoreJournal;
import com.cuffcl.arcade.config.ArcadeSettings;
import com.cuffcl.arcade.config.ConfigManager;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.debug.DebugService;
import com.cuffcl.arcade.fx.SoundService;
import com.cuffcl.arcade.game.GameRegistry;
import com.cuffcl.arcade.integration.IntegrationRegistry;
import com.cuffcl.arcade.reward.RewardService;
import com.cuffcl.arcade.reward.studio.RewardStudio;
import com.cuffcl.arcade.session.ArcadeTeleporter;
import com.cuffcl.arcade.session.SessionManager;
import com.cuffcl.arcade.snapshot.JournalCommitter;
import com.cuffcl.arcade.snapshot.RecoveryJournal;
import com.cuffcl.arcade.snapshot.SnapshotService;
import com.cuffcl.arcade.spectator.SpectatorService;
import com.cuffcl.arcade.stats.ProfileService;
import com.cuffcl.arcade.storage.StorageService;
import com.cuffcl.arcade.ui.InvitationBroadcaster;
import java.util.concurrent.Executor;
import java.util.logging.Logger;
import org.bukkit.NamespacedKey;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Service container wired once during enable. Passing this object around keeps the code free of
 * static singletons and makes ownership of every service explicit.
 */
public final class ArcadeCore {

    private final JavaPlugin plugin;
    private final ConfigManager config;
    private final GameRegistry games;
    private final ArenaManager arenas;
    private final SnapshotService snapshots;
    private final RecoveryJournal journal;
    private final JournalCommitter committer;
    private final ArenaRestoreJournal arenaJournal;
    private final ProfileService profiles;
    private final RewardService rewards;
    private final StorageService storage;
    private final IntegrationRegistry integrations;
    private final ArcadeTeleporter teleporter;
    private final Executor mainThread;
    private final Executor io;
    private final NamespacedKey entityTag;
    private final DebugService debug;
    private SessionManager sessions;
    private RewardStudio studio;
    private SpectatorService spectators;
    private InvitationBroadcaster invitations;

    public ArcadeCore(JavaPlugin plugin, ConfigManager config, GameRegistry games, ArenaManager arenas,
                      SnapshotService snapshots, RecoveryJournal journal, ArenaRestoreJournal arenaJournal,
                      ProfileService profiles, RewardService rewards, StorageService storage,
                      IntegrationRegistry integrations, ArcadeTeleporter teleporter, Executor mainThread, Executor io,
                      DebugService debug) {
        this.plugin = plugin;
        this.config = config;
        this.games = games;
        this.arenas = arenas;
        this.snapshots = snapshots;
        this.journal = journal;
        this.committer = new JournalCommitter(journal);
        this.arenaJournal = arenaJournal;
        this.profiles = profiles;
        this.rewards = rewards;
        this.storage = storage;
        this.integrations = integrations;
        this.teleporter = teleporter;
        this.mainThread = mainThread;
        this.io = io;
        this.debug = debug;
        this.entityTag = new NamespacedKey(plugin, "session_entity");
    }

    void attach(SessionManager sessions, SpectatorService spectators, InvitationBroadcaster invitations) {
        this.sessions = sessions;
        this.spectators = spectators;
        this.invitations = invitations;
    }

    public JavaPlugin plugin() {
        return plugin;
    }

    public Logger logger() {
        return plugin.getLogger();
    }

    public ConfigManager config() {
        return config;
    }

    public ArcadeSettings settings() {
        return config.current().settings();
    }

    public Messages messages() {
        return config.current().messages();
    }

    public SoundService sounds() {
        return config.current().sounds();
    }

    public GameRegistry games() {
        return games;
    }

    public ArenaManager arenas() {
        return arenas;
    }

    public SnapshotService snapshots() {
        return snapshots;
    }

    /** Deletes player journals once the restored state is saved; see {@link com.cuffcl.arcade.snapshot.JournalCommitter}. */
    public JournalCommitter committer() {
        return committer;
    }

    public RecoveryJournal journal() {
        return journal;
    }

    public ArenaRestoreJournal arenaJournal() {
        return arenaJournal;
    }

    public ProfileService profiles() {
        return profiles;
    }

    public RewardStudio studio() {
        return studio;
    }

    public void studio(RewardStudio studio) {
        this.studio = studio;
    }

    public RewardService rewards() {
        return rewards;
    }

    public StorageService storage() {
        return storage;
    }

    public IntegrationRegistry integrations() {
        return integrations;
    }

    public ArcadeTeleporter teleporter() {
        return teleporter;
    }

    public Executor mainThread() {
        return mainThread;
    }

    public Executor io() {
        return io;
    }

    public NamespacedKey entityTag() {
        return entityTag;
    }

    public DebugService debug() {
        return debug;
    }

    public SessionManager sessions() {
        return sessions;
    }

    public SpectatorService spectators() {
        return spectators;
    }

    public InvitationBroadcaster invitations() {
        return invitations;
    }
}
