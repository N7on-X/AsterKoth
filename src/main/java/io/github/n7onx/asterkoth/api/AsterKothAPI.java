package io.github.n7onx.asterkoth.api;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.manager.StatsManager;
import io.github.n7onx.asterkoth.storage.PlayerStats;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Public API for external plugins to interact with AsterKoth.
 */
public final class AsterKothAPI {

    private AsterKothAPI() {
    }

    /**
     * Get an arena by its ID.
     */
    public static @Nullable Arena getArena(@NotNull String id) {
        return AsterKothPlugin.getInstance().getArenaManager().getArena(id);
    }

    /**
     * Get all registered arenas.
     */
    public static @NotNull Collection<Arena> getArenas() {
        return AsterKothPlugin.getInstance().getArenaManager().getArenas();
    }

    /**
     * Get all currently active (running) arenas.
     */
    public static @NotNull Collection<Arena> getActiveArenas() {
        return AsterKothPlugin.getInstance().getArenaManager().getActiveArenas();
    }

    /**
     * Check if a player is currently capturing any hill.
     */
    public static boolean isPlayerCapturing(@NotNull Player player) {
        return AsterKothPlugin.getInstance().getCaptureManager().isCapturing(player);
    }

    /**
     * Get the best players of a period, most wins first.
     */
    public static @NotNull List<PlayerStats> getLeaderboard(@NotNull StatsManager.Period period, int limit) {
        return AsterKothPlugin.getInstance().getStatsManager().top(period, limit);
    }

    /**
     * Get how often a player won in a period.
     */
    public static int getWins(@NotNull UUID uuid, @NotNull StatsManager.Period period) {
        return AsterKothPlugin.getInstance().getStatsManager().wins(uuid, period);
    }
}
