package io.github.n7onx.asterkoth.manager;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.storage.DatabaseManager;
import io.github.n7onx.asterkoth.storage.PlayerStats;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.jetbrains.annotations.Nullable;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Keeps daily, weekly and all-time leaderboards in memory so menus, holograms and
 * placeholders never wait for the database.
 */
public final class StatsManager {

    public enum Period {
        DAILY, WEEKLY, TOTAL;

        public String key() {
            return name().toLowerCase();
        }
    }

    private record Board(List<PlayerStats> ranking, Map<UUID, PlayerStats> byPlayer) {
        static final Board EMPTY = new Board(List.of(), Map.of());

        static Board of(List<PlayerStats> ranking) {
            return new Board(List.copyOf(ranking),
                    ranking.stream().collect(Collectors.toMap(PlayerStats::uuid, Function.identity(), (a, b) -> a)));
        }
    }

    private final AsterKothPlugin plugin;
    private final DatabaseManager database;
    private volatile Map<Period, Board> boards = Map.of();
    private @Nullable ScheduledTask task;

    public StatsManager(AsterKothPlugin plugin, DatabaseManager database) {
        this.plugin = plugin;
        this.database = database;
    }

    public void start() {
        stop();
        long seconds = Math.max(5, plugin.config().getInt("leaderboard.refresh-seconds"));
        task = Bukkit.getAsyncScheduler().runAtFixedRate(plugin, t -> refresh(), 0, seconds, TimeUnit.SECONDS);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    /** Record a win; the leaderboards are up to date when the future completes. */
    public CompletableFuture<Void> recordWin(UUID uuid, String playerName, String arenaId) {
        return database.recordWin(uuid, playerName, arenaId).thenCompose(done -> refresh());
    }

    public CompletableFuture<Void> refresh() {
        LocalDate today = LocalDate.now(plugin.timezone());
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        var daily = database.winsSince(startOf(today));
        var weekly = database.winsSince(startOf(monday));
        var total = database.totalWins();
        return CompletableFuture.allOf(daily, weekly, total).thenRun(() -> {
            // A failed query returns null: keep showing the previous board.
            Map<Period, Board> next = new EnumMap<>(Period.class);
            Map<Period, Board> previous = boards;
            next.put(Period.DAILY, boardOr(daily.join(), previous.get(Period.DAILY)));
            next.put(Period.WEEKLY, boardOr(weekly.join(), previous.get(Period.WEEKLY)));
            next.put(Period.TOTAL, boardOr(total.join(), previous.get(Period.TOTAL)));
            boards = next;
            plugin.getLeaderboardHolograms().refresh();
        });
    }

    private static Board boardOr(@Nullable List<PlayerStats> loaded, @Nullable Board previous) {
        return loaded != null ? Board.of(loaded) : previous != null ? previous : Board.EMPTY;
    }

    private long startOf(LocalDate day) {
        return day.atStartOfDay(plugin.timezone()).toInstant().toEpochMilli();
    }

    public List<PlayerStats> top(Period period, int limit) {
        List<PlayerStats> ranking = boards.getOrDefault(period, Board.EMPTY).ranking();
        return ranking.subList(0, Math.min(limit, ranking.size()));
    }

    public int wins(UUID uuid, Period period) {
        PlayerStats stats = boards.getOrDefault(period, Board.EMPTY).byPlayer().get(uuid);
        return stats == null ? 0 : stats.totalWins();
    }

    public PlayerStats total(UUID uuid) {
        return boards.getOrDefault(Period.TOTAL, Board.EMPTY).byPlayer()
                .getOrDefault(uuid, PlayerStats.empty(uuid, "Unknown"));
    }
}
