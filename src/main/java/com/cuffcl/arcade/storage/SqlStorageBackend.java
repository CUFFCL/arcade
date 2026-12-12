package com.cuffcl.arcade.storage;

import com.cuffcl.arcade.cinematic.CinematicPreference;
import com.cuffcl.arcade.fx.EffectsProfile;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;
import java.util.function.Function;
import java.util.logging.Logger;

/**
 * JDBC backend for SQLite (default) and MySQL/MariaDB. Uses a single connection that is only
 * touched by the storage thread, with versioned schema migrations.
 */
public final class SqlStorageBackend implements StorageBackend {

    /** One schema migration step. */
    record Migration(int version, Function<SqlStorageBackend, List<String>> statements) { }

    private final SqlDialect dialect;
    private final String url;
    private final Properties properties;
    private final String prefix;
    private final Logger logger;
    private Connection connection;

    private final List<Migration> migrations = List.of(
            new Migration(1, b -> List.of(
                    "CREATE TABLE IF NOT EXISTS " + b.t("players") + " ("
                            + "uuid CHAR(36) NOT NULL PRIMARY KEY, name VARCHAR(16), games INTEGER NOT NULL DEFAULT 0, "
                            + "wins INTEGER NOT NULL DEFAULT 0, top3 INTEGER NOT NULL DEFAULT 0, "
                            + "streak INTEGER NOT NULL DEFAULT 0, last_event BIGINT NOT NULL DEFAULT 0, "
                            + "tokens BIGINT NOT NULL DEFAULT 0, cinematics VARCHAR(8), effects VARCHAR(8), "
                            + "sounds INTEGER NOT NULL DEFAULT 1, invites INTEGER NOT NULL DEFAULT 1, "
                            + "updated BIGINT NOT NULL DEFAULT 0)",
                    "CREATE TABLE IF NOT EXISTS " + b.t("game_stats") + " ("
                            + "uuid CHAR(36) NOT NULL, game VARCHAR(32) NOT NULL, games INTEGER NOT NULL DEFAULT 0, "
                            + "wins INTEGER NOT NULL DEFAULT 0, top3 INTEGER NOT NULL DEFAULT 0, "
                            + "best INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (uuid, game))",
                    "CREATE TABLE IF NOT EXISTS " + b.t("cinematics_seen") + " ("
                            + "uuid CHAR(36) NOT NULL, game VARCHAR(32) NOT NULL, PRIMARY KEY (uuid, game))",
                    "CREATE TABLE IF NOT EXISTS " + b.t("reward_ledger") + " ("
                            + "session_id VARCHAR(40) NOT NULL, uuid CHAR(36) NOT NULL, slot VARCHAR(48) NOT NULL, "
                            + "status VARCHAR(12) NOT NULL, payload " + b.dialect.textType() + ", "
                            + "attempts INTEGER NOT NULL DEFAULT 0, created BIGINT NOT NULL, "
                            + "PRIMARY KEY (session_id, uuid, slot))",
                    "CREATE TABLE IF NOT EXISTS " + b.t("matches") + " ("
                            + "session_id VARCHAR(40) NOT NULL PRIMARY KEY, game VARCHAR(32) NOT NULL, "
                            + "arena VARCHAR(64), started BIGINT NOT NULL, ended BIGINT NOT NULL, "
                            + "players INTEGER NOT NULL, winner CHAR(36), seed BIGINT NOT NULL, outcome VARCHAR(16))")),
            new Migration(2, b -> List.of(
                    "CREATE INDEX " + b.t("ledger_status_idx") + " ON " + b.t("reward_ledger") + " (uuid, status)")),
            // BlastBall was renamed Balley: per-game statistics and seen intros carry over. The match log keeps
            // what was played at the time.
            new Migration(3, b -> List.of(
                    "UPDATE " + b.t("game_stats") + " SET game = 'balley' WHERE game = 'blast_ball'",
                    "UPDATE " + b.t("cinematics_seen") + " SET game = 'balley' WHERE game = 'blast_ball'")));

    public SqlStorageBackend(SqlDialect dialect, String url, Properties properties, String prefix, Logger logger) {
        this.dialect = dialect;
        this.url = url;
        this.properties = properties;
        this.prefix = prefix;
        this.logger = logger;
    }

    String t(String table) {
        return prefix + table;
    }

    public SqlDialect dialect() {
        return dialect;
    }

    private Connection connection() throws SQLException {
        if (connection == null || connection.isClosed() || !connection.isValid(2)) {
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException ignored) {
                    logger.fine("Stale database connection could not be closed cleanly");
                }
            }
            connection = DriverManager.getConnection(url, properties);
            if (dialect == SqlDialect.SQLITE) {
                try (Statement st = connection.createStatement()) {
                    st.execute("PRAGMA journal_mode=WAL");
                    st.execute("PRAGMA synchronous=NORMAL");
                    st.execute("PRAGMA busy_timeout=5000");
                }
            }
        }
        return connection;
    }

    @Override
    public void init() throws StorageException {
        try {
            Connection c = connection();
            try (Statement st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS " + t("schema") + " (version INTEGER NOT NULL)");
            }
            int version = currentVersion(c);
            for (Migration migration : migrations) {
                if (migration.version() <= version) {
                    continue;
                }
                boolean auto = c.getAutoCommit();
                c.setAutoCommit(false);
                try (Statement st = c.createStatement()) {
                    for (String sql : migration.statements().apply(this)) {
                        st.execute(sql);
                    }
                    st.execute("DELETE FROM " + t("schema"));
                    st.execute("INSERT INTO " + t("schema") + " (version) VALUES (" + migration.version() + ")");
                    c.commit();
                    logger.info("Database schema migrated to version " + migration.version());
                } catch (SQLException ex) {
                    c.rollback();
                    throw ex;
                } finally {
                    c.setAutoCommit(auto);
                }
            }
        } catch (SQLException ex) {
            throw new StorageException("Database initialisation failed: " + ex.getMessage(), ex);
        }
    }

    private int currentVersion(Connection c) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("SELECT version FROM " + t("schema"))) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public int schemaVersion() throws StorageException {
        try {
            return currentVersion(connection());
        } catch (SQLException ex) {
            throw new StorageException("Could not read schema version", ex);
        }
    }

    @Override
    public ProfileData loadProfile(UUID id, String name, CinematicPreference defaultCinematics,
                                   EffectsProfile defaultEffects) throws StorageException {
        ProfileData data = new ProfileData(id, name, defaultCinematics, defaultEffects);
        try {
            Connection c = connection();
            try (PreparedStatement ps = c.prepareStatement("SELECT name, games, wins, top3, streak, last_event, tokens, "
                    + "cinematics, effects, sounds, invites FROM " + t("players") + " WHERE uuid = ?")) {
                ps.setString(1, id.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        if (name == null) {
                            data.name = rs.getString(1);
                        }
                        data.gamesPlayed = rs.getInt(2);
                        data.wins = rs.getInt(3);
                        data.top3 = rs.getInt(4);
                        data.streak = rs.getInt(5);
                        data.lastEventMillis = rs.getLong(6);
                        data.tokens = rs.getLong(7);
                        data.cinematics = parseEnum(CinematicPreference.class, rs.getString(8), defaultCinematics);
                        data.effects = parseEnum(EffectsProfile.class, rs.getString(9), defaultEffects);
                        data.sounds = rs.getInt(10) != 0;
                        data.invites = rs.getInt(11) != 0;
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT game, games, wins, top3, best FROM "
                    + t("game_stats") + " WHERE uuid = ?")) {
                ps.setString(1, id.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        ProfileData.GameStat stat = data.game(rs.getString(1));
                        stat.played = rs.getInt(2);
                        stat.wins = rs.getInt(3);
                        stat.top3 = rs.getInt(4);
                        stat.bestPlacement = rs.getInt(5);
                    }
                }
            }
            try (PreparedStatement ps = c.prepareStatement("SELECT game FROM " + t("cinematics_seen") + " WHERE uuid = ?")) {
                ps.setString(1, id.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        data.cinematicsSeen.add(rs.getString(1));
                    }
                }
            }
            return data;
        } catch (SQLException ex) {
            throw new StorageException("Could not load profile " + id, ex);
        }
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String raw, E def) {
        if (raw == null) {
            return def;
        }
        try {
            return Enum.valueOf(type, raw.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return def;
        }
    }

    @Override
    public void saveProfile(ProfileData d) throws StorageException {
        try {
            Connection c = connection();
            boolean auto = c.getAutoCommit();
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO " + t("players")
                        + " (uuid, name, games, wins, top3, streak, last_event, tokens, cinematics, effects, sounds, invites, updated)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
                        + dialect.upsertSuffix("uuid", "name", "games", "wins", "top3", "streak", "last_event", "tokens",
                        "cinematics", "effects", "sounds", "invites", "updated"))) {
                    ps.setString(1, d.id().toString());
                    ps.setString(2, d.name);
                    ps.setInt(3, d.gamesPlayed);
                    ps.setInt(4, d.wins);
                    ps.setInt(5, d.top3);
                    ps.setInt(6, d.streak);
                    ps.setLong(7, d.lastEventMillis);
                    ps.setLong(8, d.tokens);
                    ps.setString(9, d.cinematics.name());
                    ps.setString(10, d.effects.name());
                    ps.setInt(11, d.sounds ? 1 : 0);
                    ps.setInt(12, d.invites ? 1 : 0);
                    ps.setLong(13, System.currentTimeMillis());
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = c.prepareStatement("INSERT INTO " + t("game_stats")
                        + " (uuid, game, games, wins, top3, best) VALUES (?, ?, ?, ?, ?, ?)"
                        + dialect.upsertSuffix("uuid, game", "games", "wins", "top3", "best"))) {
                    for (var e : d.games.entrySet()) {
                        ps.setString(1, d.id().toString());
                        ps.setString(2, e.getKey());
                        ps.setInt(3, e.getValue().played);
                        ps.setInt(4, e.getValue().wins);
                        ps.setInt(5, e.getValue().top3);
                        ps.setInt(6, e.getValue().bestPlacement);
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                try (PreparedStatement ps = c.prepareStatement(dialect.insertIgnore() + " " + t("cinematics_seen")
                        + " (uuid, game) VALUES (?, ?)")) {
                    for (String game : d.cinematicsSeen) {
                        ps.setString(1, d.id().toString());
                        ps.setString(2, game);
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                c.commit();
            } catch (SQLException ex) {
                c.rollback();
                throw ex;
            } finally {
                c.setAutoCommit(auto);
            }
        } catch (SQLException ex) {
            throw new StorageException("Could not save profile " + d.id(), ex);
        }
    }

    @Override
    public boolean claimReward(String sessionId, UUID playerId, String slot, String payload) throws StorageException {
        try (PreparedStatement ps = connection().prepareStatement(dialect.insertIgnore() + " " + t("reward_ledger")
                + " (session_id, uuid, slot, status, payload, attempts, created) VALUES (?, ?, ?, ?, ?, 0, ?)")) {
            ps.setString(1, sessionId);
            ps.setString(2, playerId.toString());
            ps.setString(3, slot);
            ps.setString(4, RewardStatus.CLAIMED.name());
            ps.setString(5, payload);
            ps.setLong(6, System.currentTimeMillis());
            return ps.executeUpdate() == 1;
        } catch (SQLException ex) {
            throw new StorageException("Could not claim reward " + sessionId + "/" + playerId + "/" + slot, ex);
        }
    }

    @Override
    public void updateReward(String sessionId, UUID playerId, String slot, RewardStatus status) throws StorageException {
        try (PreparedStatement ps = connection().prepareStatement("UPDATE " + t("reward_ledger")
                + " SET status = ?, attempts = attempts + ? WHERE session_id = ? AND uuid = ? AND slot = ?")) {
            ps.setString(1, status.name());
            ps.setInt(2, status == RewardStatus.FAILED ? 1 : 0);
            ps.setString(3, sessionId);
            ps.setString(4, playerId.toString());
            ps.setString(5, slot);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new StorageException("Could not update reward " + sessionId + "/" + slot, ex);
        }
    }

    @Override
    public List<PendingReward> pendingRewards(UUID playerId) throws StorageException {
        List<PendingReward> out = new ArrayList<>();
        try (PreparedStatement ps = connection().prepareStatement("SELECT session_id, slot, payload, attempts FROM "
                + t("reward_ledger") + " WHERE uuid = ? AND status IN (?, ?)")) {
            ps.setString(1, playerId.toString());
            ps.setString(2, RewardStatus.FAILED.name());
            ps.setString(3, RewardStatus.WAITING.name());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new PendingReward(rs.getString(1), playerId, rs.getString(2), rs.getString(3), rs.getInt(4)));
                }
            }
            return out;
        } catch (SQLException ex) {
            throw new StorageException("Could not read pending rewards for " + playerId, ex);
        }
    }

    @Override
    public void recordMatch(MatchRecord r) throws StorageException {
        try (PreparedStatement ps = connection().prepareStatement(dialect.insertIgnore() + " " + t("matches")
                + " (session_id, game, arena, started, ended, players, winner, seed, outcome) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            ps.setString(1, r.sessionId());
            ps.setString(2, r.gameId());
            ps.setString(3, r.arenaId());
            ps.setLong(4, r.startedMillis());
            ps.setLong(5, r.endedMillis());
            ps.setInt(6, r.players());
            if (r.winner() == null) {
                ps.setNull(7, Types.CHAR);
            } else {
                ps.setString(7, r.winner().toString());
            }
            ps.setLong(8, r.seed());
            ps.setString(9, r.outcome());
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new StorageException("Could not record match " + r.sessionId(), ex);
        }
    }

    @Override
    public String describe() {
        return dialect.name().toLowerCase(Locale.ROOT);
    }

    @Override
    public void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ex) {
                logger.warning("Error closing database connection: " + ex.getMessage());
            }
            connection = null;
        }
    }
}
