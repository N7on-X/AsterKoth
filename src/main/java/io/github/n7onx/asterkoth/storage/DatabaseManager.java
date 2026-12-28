package io.github.n7onx.asterkoth.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

/**
 * Stores wins in SQLite (default) or MySQL. Queries run in order on one background thread.
 */
public final class DatabaseManager {

    private final JavaPlugin plugin;
    private final boolean mysql;
    private final @Nullable HikariDataSource dataSource;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "AsterKoth-Database");
        thread.setDaemon(true);
        return thread;
    });

    public DatabaseManager(JavaPlugin plugin, ConfigurationSection config) {
        this.plugin = plugin;
        this.mysql = "MYSQL".equalsIgnoreCase(config.getString("type"));
        this.dataSource = connect(config);
        if (dataSource != null) {
            createTables();
        }
    }

    private @Nullable HikariDataSource connect(ConfigurationSection config) {
        HikariConfig hikari = new HikariConfig();
        if (mysql) {
            hikari.setJdbcUrl("jdbc:mysql://" + config.getString("host") + ":" + config.getInt("port") + "/"
                    + config.getString("name"));
            hikari.setUsername(config.getString("username"));
            hikari.setPassword(config.getString("password"));
            hikari.setDriverClassName("com.mysql.cj.jdbc.Driver");
            hikari.setMaximumPoolSize(Math.max(1, config.getInt("pool-size")));
        } else {
            hikari.setJdbcUrl("jdbc:sqlite:" + new File(plugin.getDataFolder(), "data.db").getAbsolutePath());
            hikari.setDriverClassName("org.sqlite.JDBC");
            // SQLite allows a single writer, so more connections only cause lock errors.
            hikari.setMaximumPoolSize(1);
        }
        hikari.setMinimumIdle(1);
        hikari.setMaxLifetime(900_000);
        hikari.setConnectionTimeout(10_000);
        hikari.setPoolName("AsterKoth-Pool");
        try {
            return new HikariDataSource(hikari);
        } catch (RuntimeException e) {
            plugin.getLogger().severe("Could not connect to the database. KOTHs will work, but wins will not be"
                    + " saved. Check the database section of config.yml: " + e.getMessage());
            return null;
        }
    }

    private void createTables() {
        String autoId = mysql ? "BIGINT PRIMARY KEY AUTO_INCREMENT" : "INTEGER PRIMARY KEY AUTOINCREMENT";
        try (Connection conn = dataSource.getConnection(); var stmt = conn.createStatement()) {
            stmt.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS koth_stats (
                        uuid VARCHAR(36) PRIMARY KEY,
                        player_name VARCHAR(16) NOT NULL,
                        total_wins INT NOT NULL DEFAULT 0,
                        last_win_timestamp BIGINT NOT NULL DEFAULT 0
                    )""");
            stmt.executeUpdate("CREATE TABLE IF NOT EXISTS koth_win_log (id " + autoId + ", "
                    + "uuid VARCHAR(36) NOT NULL, arena_id VARCHAR(64) NOT NULL, win_timestamp BIGINT NOT NULL"
                    + (mysql ? ", INDEX koth_win_log_time (win_timestamp)" : "") + ")");
            if (!mysql) {
                stmt.executeUpdate("CREATE INDEX IF NOT EXISTS koth_win_log_time ON koth_win_log (win_timestamp)");
            }
        } catch (SQLException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to create database tables", e);
        }
    }

    private interface Query<T> {
        T run(Connection connection) throws SQLException;
    }

    /** Run off the main thread; completes with {@code fallback} if anything goes wrong. */
    private <T> CompletableFuture<T> submit(String what, T fallback, Query<T> query) {
        if (dataSource == null || executor.isShutdown()) {
            return CompletableFuture.completedFuture(fallback);
        }
        return CompletableFuture.supplyAsync(() -> {
            try (Connection conn = dataSource.getConnection()) {
                return query.run(conn);
            } catch (SQLException e) {
                plugin.getLogger().log(Level.WARNING, "Failed to " + what, e);
                return fallback;
            }
        }, executor);
    }

    public CompletableFuture<Void> recordWin(UUID uuid, String playerName, String arenaId) {
        String upsert = "INSERT INTO koth_stats (uuid, player_name, total_wins, last_win_timestamp) VALUES (?, ?, 1, ?) "
                + (mysql
                        ? "ON DUPLICATE KEY UPDATE player_name = VALUES(player_name), total_wins = total_wins + 1, "
                                + "last_win_timestamp = VALUES(last_win_timestamp)"
                        : "ON CONFLICT(uuid) DO UPDATE SET player_name = excluded.player_name, "
                                + "total_wins = total_wins + 1, last_win_timestamp = excluded.last_win_timestamp");
        long now = System.currentTimeMillis();
        return submit("record a win for " + playerName, null, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(upsert)) {
                ps.setString(1, uuid.toString());
                ps.setString(2, playerName);
                ps.setLong(3, now);
                ps.executeUpdate();
            }
            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT INTO koth_win_log (uuid, arena_id, win_timestamp) VALUES (?, ?, ?)")) {
                ps.setString(1, uuid.toString());
                ps.setString(2, arenaId);
                ps.setLong(3, now);
                ps.executeUpdate();
            }
            return null;
        });
    }

    /** All winners by all-time wins, most first. */
    public CompletableFuture<@Nullable List<PlayerStats>> totalWins() {
        return submit("load the leaderboard", null, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT uuid, player_name, total_wins, last_win_timestamp FROM koth_stats"
                            + " ORDER BY total_wins DESC, last_win_timestamp ASC")) {
                return read(ps);
            }
        });
    }

    /** Winners since a moment, most wins first. {@code totalWins} then holds the wins in that window. */
    public CompletableFuture<@Nullable List<PlayerStats>> winsSince(long sinceMillis) {
        return submit("load the leaderboard", null, conn -> {
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT l.uuid AS uuid, s.player_name AS player_name, COUNT(*) AS total_wins,"
                            + " MAX(l.win_timestamp) AS last_win_timestamp"
                            + " FROM koth_win_log l JOIN koth_stats s ON s.uuid = l.uuid WHERE l.win_timestamp >= ?"
                            + " GROUP BY l.uuid, s.player_name ORDER BY total_wins DESC, last_win_timestamp ASC")) {
                ps.setLong(1, sinceMillis);
                return read(ps);
            }
        });
    }

    private static List<PlayerStats> read(PreparedStatement ps) throws SQLException {
        List<PlayerStats> list = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new PlayerStats(UUID.fromString(rs.getString("uuid")), rs.getString("player_name"),
                        rs.getInt("total_wins"), rs.getLong("last_win_timestamp")));
            }
        }
        return list;
    }

    /** Finishes queued writes, then disconnects. */
    public void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                plugin.getLogger().warning("The database was too slow to finish saving.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (dataSource != null) {
            dataSource.close();
        }
    }
}
