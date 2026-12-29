package io.github.n7onx.asterkoth.display;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.config.Lang;
import fr.mrmicky.fastboard.adventure.FastBoard;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import org.bukkit.scoreboard.Scoreboard;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages per-player FastBoard scoreboards using an event-driven approach.
 */
public class ScoreboardManager {

    private final AsterKothPlugin plugin;
    private final Map<UUID, FastBoard> boards = new ConcurrentHashMap<>();

    private final Map<UUID, Scoreboard> previousScoreboards = new ConcurrentHashMap<>();
    private Scoreboard emptyScoreboard;
    private final boolean isFolia;
    private volatile boolean broken;
    private boolean hasTab = false;
    private Method tabGetInstance;
    private Method tabGetScoreboardManager;
    private Method tabGetPlayer;
    private Method tabSetScoreboardVisible;

    public ScoreboardManager(AsterKothPlugin plugin) {
        this.plugin = plugin;
        this.isFolia = checkFolia();
        initHooks();
    }

    private boolean checkFolia() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private void initHooks() {
        if (Bukkit.getPluginManager().isPluginEnabled("TAB")) {
            try {
                Class<?> tabAPIClass = Class.forName("me.neznamy.tab.api.TabAPI");
                tabGetInstance = tabAPIClass.getMethod("getInstance");
                tabGetScoreboardManager = tabAPIClass.getMethod("getScoreboardManager");
                tabGetPlayer = tabAPIClass.getMethod("getPlayer", UUID.class);

                Object api = tabGetInstance.invoke(null);
                Object sm = tabGetScoreboardManager.invoke(api);
                if (sm != null) {
                    tabSetScoreboardVisible = sm.getClass().getMethod("setScoreboardVisible",
                            Class.forName("me.neznamy.tab.api.TabPlayer"), boolean.class, boolean.class);
                    hasTab = true;
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Found TAB plugin but failed to hook into its Scoreboard API.");
            }
        }
    }

    /** Create, refresh or remove a player's scoreboard, depending on what is running. */
    public void update(Player player) {
        var live = plugin.getArenaManager().getLiveArenas();
        if (broken) {
            return;
        }
        if (!option("scoreboard") || (live.isEmpty() && !option("idle-scoreboard"))) {
            hide(player);
            return;
        }

        FastBoard board = boards.get(player.getUniqueId());
        if (board == null || board.isDeleted()) {
            try {
                board = new FastBoard(player);
            } catch (LinkageError | RuntimeException e) {
                // It relies on server internals, so a brand new Minecraft version can break it.
                broken = true;
                plugin.getLogger().warning("The scoreboard does not support this server version yet and was turned"
                        + " off. Everything else keeps working. (" + e + ")");
                return;
            }
            boards.put(player.getUniqueId(), board);
            pauseOtherScoreboards(player);
        }
        Lang lang = plugin.lang();
        board.updateTitle(lang.get("scoreboard.title"));
        if (live.isEmpty()) {
            board.updateLines(lang.list("scoreboard.idle"));
        } else {
            // There is room for one KOTH; show the one this player is in, or else the first.
            Arena arena = live.stream().filter(a -> a.region().contains(player.getLocation())).findFirst()
                    .orElseGet(() -> live.iterator().next());
            board.updateLines(lang.list("scoreboard.active", plugin.getDisplayManager().tags(arena, null)));
        }
    }

    public void updateAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            update(player);
        }
    }

    private void hide(Player player) {
        FastBoard board = boards.remove(player.getUniqueId());
        if (board != null) {
            board.delete();
            resumeOtherScoreboards(player);
        }
    }

    /** Remove every scoreboard, when the plugin is disabled. */
    public void removeAll() {
        Bukkit.getOnlinePlayers().forEach(this::hide);
    }

    /** Forget a player who disconnected. */
    public void onQuit(Player player) {
        boards.remove(player.getUniqueId());
        previousScoreboards.remove(player.getUniqueId());
    }

    private boolean option(String name) {
        return plugin.config().getBoolean("display." + name);
    }

    private void pauseOtherScoreboards(Player player) {
        if (isFolia || !option("override-other-scoreboards"))
            return;

        // Bukkit Dummy Scoreboard Overriding (Handles SimpleScore and most plugins)
        if (emptyScoreboard == null) {
            emptyScoreboard = Bukkit.getScoreboardManager().getNewScoreboard();
        }
        Scoreboard current = player.getScoreboard();
        if (current != Bukkit.getScoreboardManager().getMainScoreboard() && current != emptyScoreboard) {
            previousScoreboards.put(player.getUniqueId(), current);
        }
        player.setScoreboard(emptyScoreboard);

        // TAB API Overriding (FastBoards might flicker with TAB if it ignores the dummy
        // board)
        if (hasTab) {
            try {
                Object api = tabGetInstance.invoke(null);
                Object tabPlayer = tabGetPlayer.invoke(api, player.getUniqueId());
                if (tabPlayer != null) {
                    Object sm = tabGetScoreboardManager.invoke(api);
                    tabSetScoreboardVisible.invoke(sm, tabPlayer, false, false);
                }
            } catch (Exception e) {
                // Ignore silent reflection errors
            }
        }
    }

    private void resumeOtherScoreboards(Player player) {
        if (isFolia || !option("override-other-scoreboards"))
            return;

        // Restore Bukkit Scoreboard
        Scoreboard previous = previousScoreboards.remove(player.getUniqueId());
        if (previous != null) {
            player.setScoreboard(previous);
        } else {
            player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
        }

        // Restore TAB API
        if (hasTab) {
            try {
                Object api = tabGetInstance.invoke(null);
                Object tabPlayer = tabGetPlayer.invoke(api, player.getUniqueId());
                if (tabPlayer != null) {
                    Object sm = tabGetScoreboardManager.invoke(api);
                    tabSetScoreboardVisible.invoke(sm, tabPlayer, true, false);
                }
            } catch (Exception e) {
                // Ignore silent reflection errors
            }
        }
    }
}
