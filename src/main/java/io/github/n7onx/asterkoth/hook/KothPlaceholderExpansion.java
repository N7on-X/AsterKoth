package io.github.n7onx.asterkoth.hook;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.manager.StatsManager.Period;
import io.github.n7onx.asterkoth.scheduler.SchedulerManager;
import io.github.n7onx.asterkoth.storage.PlayerStats;
import io.github.n7onx.asterkoth.util.TimeText;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * PlaceholderAPI expansion. The README lists every placeholder.
 */
public final class KothPlaceholderExpansion extends PlaceholderExpansion {

    private static final String NONE = "-";

    /** Longest first, so "time_formatted" is not read as "time" for an arena called "formatted". */
    private static final List<String> ARENA_KEYS = List.of(
            "next_time_formatted", "next_arena", "next_time", "time_formatted",
            "status", "arena", "time", "owner", "team", "players");

    private final AsterKothPlugin plugin;

    public KothPlaceholderExpansion(AsterKothPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "asterkoth";
    }

    @Override
    public @NotNull String getAuthor() {
        return "N7on-X";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onRequest(@Nullable OfflinePlayer player, @NotNull String params) {
        String key = params.toLowerCase(Locale.ROOT);
        if (key.startsWith("wins_")) {
            Period period = period(key.substring(5));
            return period == null ? null
                    : player == null ? "0"
                            : String.valueOf(plugin.getStatsManager().wins(player.getUniqueId(), period));
        }
        if (key.startsWith("top_")) {
            return top(key.split("_"));
        }
        for (String name : ARENA_KEYS) {
            if (key.equals(name)) {
                return arenaValue(name, null);
            }
            if (key.startsWith(name + "_")) {
                return arenaValue(name, key.substring(name.length() + 1));
            }
        }
        return null;
    }

    /** top_[daily|weekly|total]_[rank]_[name|wins] */
    private @Nullable String top(String[] parts) {
        Period period = parts.length == 4 ? period(parts[1]) : null;
        if (period == null || !parts[2].matches("[1-9]\\d{0,3}")) {
            return null;
        }
        int rank = Integer.parseInt(parts[2]);
        List<PlayerStats> ranking = plugin.getStatsManager().top(period, rank);
        PlayerStats stats = ranking.size() < rank ? null : ranking.get(rank - 1);
        return switch (parts[3]) {
            case "name" -> stats == null ? NONE : stats.playerName();
            case "wins" -> stats == null ? "0" : String.valueOf(stats.totalWins());
            default -> null;
        };
    }

    private static @Nullable Period period(String name) {
        for (Period period : Period.values()) {
            if (period.key().equals(name)) {
                return period;
            }
        }
        return null;
    }

    private @Nullable String arenaValue(String key, @Nullable String arenaId) {
        if (key.startsWith("next_")) {
            SchedulerManager.Upcoming next = plugin.getSchedulerManager().next(arenaId);
            if (next == null) {
                return NONE;
            }
            Arena arena = plugin.getArenaManager().getArena(next.entry().arenaId());
            return switch (key) {
                case "next_arena" -> arena == null ? next.entry().arenaId() : Lang.strip(arena.displayName());
                case "next_time" -> String.valueOf(next.secondsLeft());
                default -> TimeText.countdown(next.secondsLeft());
            };
        }

        Arena arena = arenaId != null ? plugin.getArenaManager().getArena(arenaId)
                : plugin.getArenaManager().getLiveArenas().stream().findFirst().orElse(null);
        if (key.equals("status")) {
            return arena == null ? "idle" : arena.state().name().toLowerCase(Locale.ROOT);
        }
        if (arena == null || arena.state() == Arena.ArenaState.IDLE) {
            return NONE;
        }
        Player capturer = plugin.getCaptureManager().capturer(arena);
        return switch (key) {
            case "arena" -> Lang.strip(arena.displayName());
            case "time" -> String.valueOf(plugin.getCaptureManager().remaining(arena));
            case "time_formatted" -> plugin.getCaptureManager().progressText(arena);
            case "owner" -> capturer == null ? NONE : capturer.getName();
            case "team" -> {
                String team = capturer == null ? null : plugin.getTeamManager().getTeamName(capturer);
                yield team == null ? NONE : team;
            }
            default -> String.valueOf(plugin.getCaptureManager().getPlayersOnHill(arena).size());
        };
    }
}
