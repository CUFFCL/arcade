package com.cuffcl.arcade.storage;

import com.cuffcl.arcade.config.ArcadeSettings;
import com.cuffcl.arcade.util.Executors2;
import java.io.File;
import java.util.Properties;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runs every persistence operation on one dedicated thread. If the configured database cannot be
 * initialised the service falls back to an in-memory backend so the server keeps running, and
 * logs loudly that data will not persist.
 */
public final class StorageService {

    /** A blocking operation against the backend. */
    @FunctionalInterface
    public interface Operation<T> {
        T run(StorageBackend backend) throws StorageException;
    }

    private final ExecutorService executor;
    private final Logger logger;
    private volatile StorageBackend backend;
    private volatile boolean degraded;

    public StorageService(Logger logger) {
        this.logger = logger;
        this.executor = Executors2.singleThread("Arcade-Storage", logger);
    }

    /** Test/advanced constructor with a ready backend. */
    public StorageService(Logger logger, StorageBackend backend) {
        this(logger);
        this.backend = backend;
    }

    public static StorageBackend create(ArcadeSettings.Storage cfg, File dataFolder, Logger logger) {
        return switch (cfg.type()) {
            case MEMORY -> new MemoryStorageBackend();
            case SQLITE -> {
                File db = new File(dataFolder, cfg.sqliteFile());
                yield new SqlStorageBackend(SqlDialect.SQLITE, "jdbc:sqlite:" + db.getAbsolutePath(), new Properties(),
                        cfg.tablePrefix(), logger);
            }
            case MYSQL -> {
                Properties props = new Properties();
                props.setProperty("user", cfg.mysqlUsername());
                props.setProperty("password", cfg.mysqlPassword());
                props.setProperty("useSSL", Boolean.toString(cfg.mysqlUseSsl()));
                props.setProperty("characterEncoding", "utf8");
                props.setProperty("connectTimeout", "5000");
                props.setProperty("socketTimeout", "15000");
                String url = "jdbc:mysql://" + cfg.mysqlHost() + ":" + cfg.mysqlPort() + "/" + cfg.mysqlDatabase();
                yield new SqlStorageBackend(SqlDialect.MYSQL, url, props, cfg.tablePrefix(), logger);
            }
        };
    }

    /** Initialises the backend off-thread, falling back to memory storage on failure. */
    public CompletableFuture<Void> start(StorageBackend configured) {
        return CompletableFuture.runAsync(() -> {
            try {
                configured.init();
                backend = configured;
                logger.info("Storage ready (" + configured.describe() + ")");
            } catch (StorageException | RuntimeException ex) {
                configured.close();
                logger.log(Level.SEVERE, "Database unavailable (" + configured.describe() + "): " + ex.getMessage()
                        + " - falling back to in-memory storage; stats and settings will NOT persist until fixed", ex);
                MemoryStorageBackend memory = new MemoryStorageBackend();
                memory.init();
                backend = memory;
                degraded = true;
            }
        }, executor);
    }

    public <T> CompletableFuture<T> submit(String description, Operation<T> operation) {
        return CompletableFuture.supplyAsync(() -> {
            StorageBackend current = backend;
            if (current == null) {
                throw new CompletionException(new StorageException("Storage not initialised"));
            }
            try {
                return operation.run(current);
            } catch (StorageException ex) {
                logger.log(Level.WARNING, "Storage operation failed: " + description + " - " + ex.getMessage());
                throw new CompletionException(ex);
            }
        }, executor);
    }

    public String describe() {
        StorageBackend current = backend;
        return current == null ? "starting" : current.describe() + (degraded ? " (DEGRADED)" : "");
    }

    /** Finishes queued writes and closes the backend. */
    public void shutdown() {
        Executors2.shutdownGracefully(executor, 10, logger, "Storage executor");
        StorageBackend current = backend;
        if (current != null) {
            current.close();
        }
    }
}
