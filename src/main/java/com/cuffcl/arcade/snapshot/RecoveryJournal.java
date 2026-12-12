package com.cuffcl.arcade.snapshot;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Durable, crash-safe store of player snapshots. A journal entry is written (and fsynced)
 * before a player's own state is touched, and removed only after the state was restored.
 * All file access happens on the supplied IO executor.
 */
public final class RecoveryJournal {

    private static final String SUFFIX = ".snapshot.yml";

    private final Path directory;
    private final Executor io;
    private final Logger logger;
    /** player id -> session id of the journal entry on disk. */
    private final Map<UUID, String> index = new ConcurrentHashMap<>();

    public RecoveryJournal(Path directory, Executor io, Logger logger) {
        this.directory = directory;
        this.io = io;
        this.logger = logger;
    }

    /** Scans the journal directory. Called once during startup. */
    public CompletableFuture<Set<UUID>> loadIndex() {
        return CompletableFuture.supplyAsync(() -> {
            try {
                Files.createDirectories(directory);
                try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "*" + SUFFIX)) {
                    for (Path file : stream) {
                        String name = file.getFileName().toString();
                        try {
                            UUID id = UUID.fromString(name.substring(0, name.length() - SUFFIX.length()));
                            PlayerSnapshot snapshot = SnapshotCodec.decode(Files.readString(file, StandardCharsets.UTF_8));
                            index.put(id, snapshot.sessionId());
                        } catch (RuntimeException ex) {
                            logger.log(Level.SEVERE, "Unreadable recovery snapshot " + file
                                    + " - kept on disk for manual inspection", ex);
                        }
                    }
                }
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            return Set.copyOf(index.keySet());
        }, io);
    }

    public boolean has(UUID playerId) {
        return index.containsKey(playerId);
    }

    public Optional<String> sessionOf(UUID playerId) {
        return Optional.ofNullable(index.get(playerId));
    }

    public int size() {
        return index.size();
    }

    private Path fileFor(UUID playerId) {
        return directory.resolve(playerId + SUFFIX);
    }

    /**
     * Encodes on the calling (main) thread so the captured item state is consistent, then writes
     * atomically on the IO thread.
     */
    public CompletableFuture<Void> write(PlayerSnapshot snapshot) {
        String document = SnapshotCodec.encode(snapshot);
        index.put(snapshot.playerId(), snapshot.sessionId());
        return CompletableFuture.runAsync(() -> writeDurably(fileFor(snapshot.playerId()), document), io)
                .whenComplete((ok, ex) -> {
                    if (ex != null) {
                        index.remove(snapshot.playerId(), snapshot.sessionId());
                    }
                });
    }

    private void writeDurably(Path target, String document) {
        try {
            Files.createDirectories(directory);
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                    StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(document.getBytes(StandardCharsets.UTF_8));
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to write recovery snapshot " + target, ex);
        }
    }

    public CompletableFuture<Optional<PlayerSnapshot>> read(UUID playerId) {
        return CompletableFuture.supplyAsync(() -> readNow(playerId), io);
    }

    /** Synchronous read; only for startup/shutdown paths. */
    public Optional<PlayerSnapshot> readNow(UUID playerId) {
        Path file = fileFor(playerId);
        if (!Files.exists(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(SnapshotCodec.decode(Files.readString(file, StandardCharsets.UTF_8)));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** Deletes the journal entry, but only when it still belongs to the given session. */
    public CompletableFuture<Void> delete(UUID playerId, String sessionId) {
        if (!index.remove(playerId, sessionId)) {
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.runAsync(() -> deleteFile(playerId), io);
    }

    /** Synchronous delete for shutdown. */
    public void deleteNow(UUID playerId, String sessionId) {
        if (index.remove(playerId, sessionId)) {
            deleteFile(playerId);
        }
    }

    private void deleteFile(UUID playerId) {
        try {
            Files.deleteIfExists(fileFor(playerId));
        } catch (IOException ex) {
            logger.log(Level.WARNING, "Could not delete recovery snapshot for " + playerId, ex);
        }
    }

    public Path directory() {
        return directory;
    }
}
