package com.cuffcl.arcade.reward.studio;

import com.cuffcl.arcade.api.RewardActionHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Holds the Reward Studio configuration, saves every change to {@code reward-studio.yml} off the main
 * thread (atomically, keeping the previous version as a backup), keeps the reward audit log and the
 * custom actions other plugins registered.
 */
public final class RewardStudio {

    public static final String FILE = "reward-studio.yml";
    public static final String AUDIT = "reward-audit.log";
    public static final String DEFAULT_BRIDGE = "arcadehook";
    private static final String ALPHABET = "abcdefghijkmnpqrstuvwxyz23456789";

    private final Path folder;
    private final Logger logger;
    private final ExecutorService io;
    private final Map<String, RewardActionHandler> actions = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private volatile StudioConfig config = StudioConfig.empty();
    private volatile String bridgeCommand = DEFAULT_BRIDGE;
    private final List<String> issues = new ArrayList<>();
    private int saves;

    public RewardStudio(Path folder, Logger logger) {
        this.folder = folder;
        this.logger = logger;
        this.io = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Arcade-RewardStudio");
            t.setDaemon(true);
            return t;
        });
    }

    /** Reads the file; a missing file is an empty studio. */
    public synchronized void load() {
        issues.clear();
        Path file = folder.resolve(FILE);
        if (!Files.exists(file)) {
            config = StudioConfig.empty();
            return;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException ex) {
            logger.log(Level.SEVERE, FILE + " could not be read; the Reward Studio starts empty and will not overwrite it", ex);
            issues.add("The file could not be read: " + ex.getMessage());
            config = StudioConfig.empty();
            readOnly = true;
            return;
        }
        readOnly = false;
        bridgeCommand = yaml.getString("skript-bridge-command", DEFAULT_BRIDGE);
        config = StudioConfig.load(yaml, issues);
        for (String issue : issues) {
            logger.warning("Reward Studio: " + issue);
        }
    }

    private volatile boolean readOnly;

    public StudioConfig config() {
        return config;
    }

    public List<String> issues() {
        return List.copyOf(issues);
    }

    public String bridgeCommand() {
        return bridgeCommand;
    }

    public Map<String, RewardActionHandler> actions() {
        return actions;
    }

    public void registerAction(String id, RewardActionHandler handler) {
        if (id == null || !id.matches("[a-z0-9_\\-]{1,48}")) {
            throw new IllegalArgumentException("Action ids use a-z, 0-9, _ and - only");
        }
        if (handler == null) {
            actions.remove(id);
        } else {
            actions.put(id, handler);
        }
    }

    /** A new reward id not used anywhere in the studio. */
    public String newId() {
        while (true) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 6; i++) {
                sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
            String id = sb.toString();
            boolean used = config.scopes().values().stream().flatMap(s -> s.rewards().values().stream())
                    .flatMap(List::stream).anyMatch(r -> r.id().equals(id));
            if (!used) {
                return id;
            }
        }
    }

    /** Applies an edit, records it in the audit log and saves the file in the background. */
    public synchronized boolean edit(UnaryOperator<StudioConfig> change, String who, String what) {
        if (readOnly) {
            return false;
        }
        config = change.apply(config);
        audit("EDIT by " + who + ": " + what);
        String text = config.toYaml().saveToString().replace("version: 1",
                "version: 1\nskript-bridge-command: " + bridgeCommand);
        int n = ++saves;
        io.execute(() -> write(text, n));
        return true;
    }

    private void write(String text, int n) {
        try {
            Files.createDirectories(folder);
            Path file = folder.resolve(FILE);
            Path tmp = folder.resolve(FILE + ".tmp");
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            if (Files.exists(file)) {
                Files.copy(file, folder.resolve(FILE + ".bak"), StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            logger.log(Level.SEVERE, "Reward Studio save " + n + " failed; the change is live but not on disk", ex);
        }
    }

    /** Appends a line to {@code reward-audit.log} in the background. */
    public void audit(String line) {
        String stamped = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) + " " + line.replace('\n', ' ')
                + System.lineSeparator();
        io.execute(() -> {
            try {
                Files.createDirectories(folder);
                Files.writeString(folder.resolve(AUDIT), stamped, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
            } catch (IOException ex) {
                logger.log(Level.WARNING, "Could not write the reward audit log", ex);
            }
        });
    }

    /** The last {@code n} audit lines (read off the main thread by the caller's choice). */
    public List<String> tail(int n) {
        Path file = folder.resolve(AUDIT);
        try {
            if (!Files.exists(file)) {
                return List.of();
            }
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            return lines.subList(Math.max(0, lines.size() - n), lines.size());
        } catch (IOException ex) {
            return List.of("(audit log unreadable: " + ex.getMessage() + ")");
        }
    }

    /** Waits for pending saves and audit lines (shutdown and tests). */
    public void flush() {
        try {
            io.submit(() -> { }).get(10, TimeUnit.SECONDS);
        } catch (Exception ex) {
            logger.log(Level.WARNING, "Reward Studio did not finish writing in time", ex);
        }
    }

    public void shutdown() {
        flush();
        io.shutdown();
    }
}
