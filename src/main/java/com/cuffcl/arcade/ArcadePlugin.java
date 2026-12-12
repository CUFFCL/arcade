package com.cuffcl.arcade;

import com.cuffcl.arcade.api.ArcadeApi;
import com.cuffcl.arcade.api.ArcadeApiImpl;
import com.cuffcl.arcade.arena.ArenaManager;
import com.cuffcl.arcade.arena.ArenaRecovery;
import com.cuffcl.arcade.arena.ArenaRestoreJournal;
import com.cuffcl.arcade.arena.setup.SetupListener;
import com.cuffcl.arcade.arena.setup.SetupService;
import com.cuffcl.arcade.command.AliasRegistrar;
import com.cuffcl.arcade.command.JoinCommand;
import com.cuffcl.arcade.command.MinigameCommand;
import com.cuffcl.arcade.command.Permissions;
import com.cuffcl.arcade.config.ConfigManager;
import com.cuffcl.arcade.config.GameSettings;
import com.cuffcl.arcade.config.Messages;
import com.cuffcl.arcade.debug.DebugService;
import com.cuffcl.arcade.fx.EffectsProfile;
import com.cuffcl.arcade.fx.PerformanceGovernor;
import com.cuffcl.arcade.fx.SoundService;
import com.cuffcl.arcade.game.GameRegistry;
import com.cuffcl.arcade.game.games.BuiltinGames;
import com.cuffcl.arcade.integration.ArcadePlaceholders;
import com.cuffcl.arcade.integration.IntegrationRegistry;
import com.cuffcl.arcade.listener.ConnectionListener;
import com.cuffcl.arcade.listener.EntityGuardListener;
import com.cuffcl.arcade.listener.PackStatusListener;
import com.cuffcl.arcade.listener.ProtectionListener;
import com.cuffcl.arcade.listener.SessionEventRouter;
import com.cuffcl.arcade.qa.QaService;
import com.cuffcl.arcade.queue.JoinValidator;
import com.cuffcl.arcade.queue.QueueService;
import com.cuffcl.arcade.reward.RewardService;
import com.cuffcl.arcade.reward.studio.RewardStudio;
import com.cuffcl.arcade.scheduler.EventScheduler;
import com.cuffcl.arcade.session.ArcadeTeleporter;
import com.cuffcl.arcade.session.SessionManager;
import com.cuffcl.arcade.snapshot.RecoveryJournal;
import com.cuffcl.arcade.snapshot.RecoveryService;
import com.cuffcl.arcade.snapshot.SnapshotService;
import com.cuffcl.arcade.spectator.SpectatorService;
import com.cuffcl.arcade.stats.ProfileService;
import com.cuffcl.arcade.storage.StorageService;
import com.cuffcl.arcade.ui.InvitationBroadcaster;
import com.cuffcl.arcade.ui.menu.MenuListener;
import com.cuffcl.arcade.ui.studio.ChatPrompt;
import com.cuffcl.arcade.ui.studio.StudioUi;
import com.cuffcl.arcade.util.BuildInfo;
import com.cuffcl.arcade.util.Executors2;
import com.cuffcl.arcade.util.MainThread;
import com.cuffcl.arcade.util.ServerCompat;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Arcade plugin entry point. Wires services, listeners and commands, and tears
 * everything down safely (restoring every participant) when disabled.
 */
public class ArcadePlugin extends JavaPlugin {

    private ExecutorService io;
    private ArcadeCore core;
    private StorageService storage;
    private EventScheduler scheduler;
    private SetupService setup;
    private QaService qa;
    private StudioUi studioUi;
    private BukkitTask autosave;
    private boolean enabledCleanly;
    private final BuildInfo build =
            BuildInfo.load(ArcadePlugin.class.getClassLoader());

    @Override
    public void onEnable() {
        if (!Bukkit.getOnlinePlayers().isEmpty()) {
            getLogger().warning("Arcade was enabled while players are online. Reloading plugins at runtime is "
                    + "not supported; restart the server instead. Pending player recoveries will be applied now.");
        }
        io = Executors2.singleThread("Arcade-IO", getLogger());
        MainThread main = new MainThread(this);

        GameRegistry games = new GameRegistry();
        BuiltinGames.registerAll(games);

        ConfigManager config = new ConfigManager(this, games);
        config.saveDefaults();
        ConfigManager.Snapshot snapshot = config.loadNow();
        DebugService debug = new DebugService(getLogger(), () -> config.current().settings().debug());

        storage = new StorageService(getLogger());
        storage.start(StorageService.create(snapshot.settings().storage(), getDataFolder(), getLogger()));

        IntegrationRegistry integrations = new IntegrationRegistry(getLogger());
        SnapshotService snapshots = new SnapshotService(this, integrations);
        File recoveryDir = new File(getDataFolder(), "recovery");
        RecoveryJournal journal = new RecoveryJournal(new File(recoveryDir, "players").toPath(), io, getLogger());
        ArenaRestoreJournal arenaJournal = new ArenaRestoreJournal(new File(recoveryDir, "arenas").toPath(), io, getLogger());
        ArenaManager arenas = new ArenaManager(new File(getDataFolder(), "arenas.yml"), io, getLogger(), games);
        arenas.bindConfig(game -> {
            ConfigManager.Snapshot current = config.current();
            GameSettings settings = current.game(game);
            return current.settings().arenaSelection().withOverride(settings == null ? null : settings.arenaSelection());
        }, game -> config.current().game(game));
        arenas.loadNow();

        ProfileService profiles = new ProfileService(storage, main, getLogger(),
                () -> config.current().settings().cinematics().defaultMode(),
                () -> config.current().settings().effects().defaultProfile());
        RewardService rewards = new RewardService(storage, main, getLogger());
        rewards.configure(snapshot.rewards(), profiles);

        core = new ArcadeCore(this, config, games, arenas, snapshots, journal, arenaJournal, profiles, rewards, storage,
                integrations, new ArcadeTeleporter(), main, io, debug);
        RewardStudio studio = new RewardStudio(
                getDataFolder().toPath(), getLogger());
        studio.load();
        core.studio(studio);
        rewards.studio(studio, p -> core.sessions() == null || core.sessions().sessionOf(p) == null,
                (p, key, label) -> p.sendMessage(core.messages().get("rewards." + key,
                        Messages.ph("reward", label))));
        PerformanceGovernor governor = new PerformanceGovernor(
                snapshot.settings().performance(), () -> getServer().getAverageTickTime());
        PerformanceGovernor.install(governor);
        getServer().getScheduler().runTaskTimer(this, () -> {
            PerformanceGovernor.Level before = governor.level();
            PerformanceGovernor.Level after = governor.sample();
            if (after != before) {
                getLogger().info("Visual quality " + before + " -> " + after + " (average tick "
                        + String.format(Locale.ROOT, "%.1f", getServer().getAverageTickTime()) + " ms)");
            }
        }, 20L, 20L);
        // optional integrations: report what is there once every plugin and script has loaded
        getServer().getScheduler().runTaskLater(this, () -> {
            Plugin skript = getServer().getPluginManager().getPlugin("Skript");
            if (skript != null) {
                boolean bridge = getServer().getCommandMap().getCommand(studio.bridgeCommand()) != null;
                getLogger().info("Skript " + skript.getPluginMeta().getVersion() + " found. Reward Studio custom actions "
                        + (bridge ? "reach /" + studio.bridgeCommand() + "." : "need a script that defines /" + studio.bridgeCommand()
                        + " (see skript/arcade-rewards.sk)."));
            }
            if (getServer().getPluginManager().getPlugin("skript-reflect") != null) {
                getLogger().info("skript-reflect found: scripts can listen to the arcade's events.");
            }
        }, 100L);
        SessionManager sessions = new SessionManager(core);
        core.attach(sessions, new SpectatorService(core), new InvitationBroadcaster(core));
        configureSounds(snapshot.sounds(), profiles);

        RecoveryService recovery = new RecoveryService(core);
        journal.loadIndex().whenCompleteAsync((ids, ex) -> {
            if (ex != null) {
                getLogger().log(Level.SEVERE, "Could not read the recovery journal directory", ex);
                return;
            }
            if (!ids.isEmpty()) {
                getLogger().info(ids.size() + " player recovery snapshot(s) pending; they are applied when those players join");
            }
            recovery.checkOnline();
        }, main);
        ArenaRecovery arenaRecovery = new ArenaRecovery(this, arenas, arenaJournal);
        getServer().getPluginManager().registerEvents(arenaRecovery, this);
        arenaRecovery.start();
        core.committer().start(this);
        arenaRecovery.recoverPending();

        scheduler = new EventScheduler(core);
        setup = new SetupService(core);
        QueueService queue = new QueueService(core, new JoinValidator(core), scheduler);

        register(new PackStatusListener());
        ChatPrompt prompt = new ChatPrompt(this);
        register(prompt);
        studioUi = new StudioUi(core, studio, prompt);
        register(new SessionEventRouter(core), new ProtectionListener(core), new ConnectionListener(core, recovery, setup),
                new EntityGuardListener(core), new MenuListener(getLogger()), new SetupListener(setup));

        qa = new QaService(core, scheduler);
        MinigameCommand minigame = new MinigameCommand(core, queue, scheduler, setup, qa, this::reloadConfiguration);
        minigame.addRewardCommands(studioUi);
        minigame.addVersionCommand(this::versionLines);
        bind("minigame", minigame);
        JoinCommand join = new JoinCommand(core, queue);
        bind("join", join);
        TabExecutor menu = new TabExecutor() {
            @Override
            public boolean onCommand(CommandSender sender, Command command,
                                     String label, String[] args) {
                if (sender instanceof Player player) {
                    minigame.openMenu(player);
                } else {
                    sender.sendMessage(core.messages().prefixed("command.player-only"));
                }
                return true;
            }

            @Override
            public List<String> onTabComplete(CommandSender sender, Command command,
                                              String alias, String[] args) {
                return List.of();
            }
        };
        bind("minigames", menu);
        AliasRegistrar aliases = new AliasRegistrar(getName().toLowerCase(Locale.ROOT), getLogger());
        aliases.register(snapshot.settings().commands().joinAliases(), join, Permissions.JOIN, "Join the current event");
        aliases.register(snapshot.settings().commands().menuAliases(), menu, null, "Open the arcade menu");

        Bukkit.getServicesManager().register(ArcadeApi.class, new ArcadeApiImpl(core, scheduler), this, ServicePriority.Normal);
        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new ArcadePlaceholders(core, scheduler).register();
            getLogger().info("PlaceholderAPI placeholders registered (%arcade_...%)");
        }

        long autosaveTicks = snapshot.settings().storage().autosaveSeconds() * 20L;
        autosave = Bukkit.getScheduler().runTaskTimer(this, profiles::saveDirty, autosaveTicks, autosaveTicks);
        for (Player online : Bukkit.getOnlinePlayers()) {
            profiles.load(online);
        }
        sessions.start();
        scheduler.start();
        setup.start();
        qa.start();
        enabledCleanly = true;
        // which build is running: logged once the jar is hashed, and shown by /minigame version
        Path jar = getFile().toPath();
        io.execute(() -> {
            build.hashJar(jar);
            for (String line : versionLines()) {
                getLogger().info(line);
            }
        });
        getLogger().info("Arcade enabled: " + games.size() + " games, " + arenas.all().size() + " arenas, storage "
                + storage.describe());
    }

    /** Build, jar hash, resource pack and server version, one line each. */
    public List<String> versionLines() {
        String url;
        String sha1;
        try {
            url = getServer().getResourcePack();
            sha1 = getServer().getResourcePackHash();
        } catch (RuntimeException unsupported) {
            url = null;
            sha1 = null;
        }
        String paper;
        try {
            paper = getServer().getVersion() + " (Minecraft " + getServer().getMinecraftVersion() + ")";
        } catch (RuntimeException unsupported) {
            paper = getServer().getBukkitVersion();
        }
        return build.lines(paper, url, sha1);
    }

    public BuildInfo build() {
        return build;
    }

    /** Per-player sound rules (sound toggle, LOW effects) and the scheduler for delayed cues. */
    private void configureSounds(SoundService sounds, ProfileService profiles) {
        sounds.cosmeticFilter(profiles::soundsEnabled);
        sounds.lowEffectsFilter(p -> profiles.effects(p) == EffectsProfile.LOW);
        sounds.scheduler((delay, task) -> getServer().getScheduler().runTaskLater(this, task, delay));
        String pack;
        try {
            pack = getServer().getResourcePack();
        } catch (RuntimeException unsupported) {
            pack = null;
        }
        if (sounds.detectsPack() && pack != null && pack.isBlank()) {
            // without a pack nobody hears Simon's voice or the custom sounds; say how to fix it
            getLogger().warning("No resource pack is set in server.properties (resource-pack): players hear vanilla"
                    + " sounds and Simon has no voice. Upload build/resourcepack/Arcade-ResourcePack.zip and set"
                    + " resource-pack and resource-pack-sha1, or, if a proxy or another plugin sends the pack, set"
                    + " custom-sounds.detection: ALWAYS in sounds.yml.");
        }
    }

    private void register(Listener... listeners) {
        for (Listener listener : listeners) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
    }

    private void bind(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().severe("Command '" + name + "' is missing from plugin.yml");
            return;
        }
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    /** Reloads safe configuration only; running sessions keep the settings they started with. */
    private void reloadConfiguration() {
        core.config().reload(io, core.mainThread()).whenComplete((snapshot, ex) -> {
            if (ex != null) {
                getLogger().log(Level.SEVERE, "Configuration reload failed; previous configuration kept", ex);
                return;
            }
            configureSounds(snapshot.sounds(), core.profiles());
            core.rewards().configure(snapshot.rewards(), core.profiles());
            core.studio().load();
            PerformanceGovernor.current().configure(snapshot.settings().performance());
            if (core.sessions().all().isEmpty()) {
                core.arenas().loadNow();
            } else {
                getLogger().info("Arenas were not reloaded because events are running");
            }
            getLogger().info("Configuration reloaded with " + snapshot.issues().all().size() + " issue(s)");
        });
    }

    @Override
    public void onDisable() {
        if (!ServerCompat.isStopping()) {
            getLogger().warning("Arcade is being disabled while the server keeps running (plugin reload). "
                    + "All events are ended and players are sent back. Use a full restart for updates.");
        }
        if (scheduler != null) {
            scheduler.stop();
        }
        if (setup != null) {
            setup.stop();
        }
        if (qa != null) {
            qa.stop();
        }
        if (autosave != null) {
            autosave.cancel();
        }
        if (core != null) {
            try {
                core.sessions().shutdown();
            } catch (RuntimeException ex) {
                getLogger().log(Level.SEVERE, "Error while ending sessions on disable", ex);
            }
            core.committer().stop();
            if (core.studio() != null) {
                core.studio().shutdown();
            }
            core.profiles().saveAllNow();
        }
        if (storage != null) {
            storage.shutdown();
        }
        if (io != null) {
            Executors2.shutdownGracefully(io, 10, getLogger(), "IO executor");
        }
        Bukkit.getServicesManager().unregisterAll(this);
        if (enabledCleanly) {
            getLogger().info("Arcade disabled cleanly");
        }
    }

    /** Exposed for tests and integrations living in the same classloader. */
    public ArcadeCore core() {
        return core;
    }

    public QaService qa() {
        return qa;
    }

    public EventScheduler scheduler() {
        return scheduler;
    }

    public SetupService setup() {
        return setup;
    }
}
