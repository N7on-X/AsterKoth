package io.github.n7onx.asterkoth;

import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.capture.CaptureManager;
import io.github.n7onx.asterkoth.command.KothCommand;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.config.YamlFile;
import io.github.n7onx.asterkoth.discord.DiscordWebhook;
import io.github.n7onx.asterkoth.display.DisplayManager;
import io.github.n7onx.asterkoth.display.Holograms;
import io.github.n7onx.asterkoth.display.ZoneEffects;
import io.github.n7onx.asterkoth.gui.ChatPrompts;
import io.github.n7onx.asterkoth.gui.MenuListener;
import io.github.n7onx.asterkoth.hook.KothPlaceholderExpansion;
import io.github.n7onx.asterkoth.leaderboard.LeaderboardHolograms;
import io.github.n7onx.asterkoth.listener.PlayerListener;
import io.github.n7onx.asterkoth.listener.WandListener;
import io.github.n7onx.asterkoth.manager.ArenaManager;
import io.github.n7onx.asterkoth.manager.RewardManager;
import io.github.n7onx.asterkoth.manager.StatsManager;
import io.github.n7onx.asterkoth.manager.WandManager;
import io.github.n7onx.asterkoth.scheduler.SchedulerManager;
import io.github.n7onx.asterkoth.storage.DatabaseManager;
import io.github.n7onx.asterkoth.team.TeamManager;
import io.github.n7onx.asterkoth.update.Updater;
import io.github.n7onx.asterkoth.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.Nullable;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/**
 * AsterKoth, a King of the Hill plugin based on VelKoth by VelMax Studios.
 */
public final class AsterKothPlugin extends JavaPlugin {

    private static AsterKothPlugin instance;

    private YamlFile settings;
    private Lang lang;
    private volatile ZoneId timezone = ZoneId.of("UTC");

    private DatabaseManager databaseManager;
    private ArenaManager arenaManager;
    private CaptureManager captureManager;
    private DisplayManager displayManager;
    private Holograms holograms;
    private ZoneEffects zoneEffects;
    private LeaderboardHolograms leaderboardHolograms;
    private RewardManager rewardManager;
    private StatsManager statsManager;
    private WandManager wandManager;
    private SchedulerManager schedulerManager;
    private TeamManager teamManager;
    private DiscordWebhook discord;
    private ChatPrompts prompts;
    private Updater updater;

    @Override
    public void onEnable() {
        instance = this;

        settings = new YamlFile(this, "config.yml", "config.yml");
        lang = new Lang(this);
        loadSettings();

        databaseManager = new DatabaseManager(this, config().getConfigurationSection("database"));
        arenaManager = new ArenaManager(this);
        captureManager = new CaptureManager(this);
        displayManager = new DisplayManager(this);
        holograms = new Holograms(this);
        zoneEffects = new ZoneEffects(this);
        leaderboardHolograms = new LeaderboardHolograms(this);
        rewardManager = new RewardManager(this);
        statsManager = new StatsManager(this, databaseManager);
        wandManager = new WandManager();
        schedulerManager = new SchedulerManager(this);
        discord = new DiscordWebhook(this);
        prompts = new ChatPrompts(this);
        updater = new Updater(this, getFile());
        teamManager = new TeamManager(this);
        teamManager.loadHook();

        loadData();

        new KothCommand(this);
        var plugins = Bukkit.getPluginManager();
        plugins.registerEvents(new WandListener(this), this);
        plugins.registerEvents(new PlayerListener(this), this);
        plugins.registerEvents(new MenuListener(this), this);
        plugins.registerEvents(prompts, this);
        if (plugins.isPluginEnabled("PlaceholderAPI")) {
            new KothPlaceholderExpansion(this).register();
        }
    }

    @Override
    public void onDisable() {
        if (prompts == null) {
            return; // Enabling failed part-way; there is nothing running to stop.
        }
        MenuListener.closeAll(this);
        captureManager.shutdown();
        schedulerManager.shutdown();
        leaderboardHolograms.shutdown();
        holograms.removeAll();
        displayManager.getScoreboardManager().removeAll();
        statsManager.stop();
        updater.stop();
        discord.shutdown();
        databaseManager.shutdown();
        instance = null;
    }

    /**
     * Reload every file. Running KoTHs are ended without a winner.
     *
     * @return false if a file has a syntax error and its old values were kept
     */
    public boolean reload() {
        MenuListener.closeAll(this);
        captureManager.shutdown();
        return loadSettings() & loadData();
    }

    private boolean loadSettings() {
        boolean ok = settings.load();
        lang.load();
        String zone = config().getString("timezone", "UTC");
        try {
            timezone = ZoneId.of(zone, ZoneId.SHORT_IDS);
        } catch (DateTimeException e) {
            getLogger().warning("Unknown timezone '" + zone + "' in config.yml, using UTC.");
            timezone = ZoneId.of("UTC");
        }
        return ok;
    }

    private boolean loadData() {
        zoneEffects.load();
        boolean ok = arenaManager.loadArenas();
        schedulerManager.load();
        leaderboardHolograms.load();
        statsManager.start();
        updater.start();
        return ok;
    }

    /** Run the global and per-arena console commands for a moment in a KoTH. */
    public void runCommands(Arena arena, Arena.CommandTrigger trigger, @Nullable Player player) {
        List<String> commands = new ArrayList<>(config().getStringList("commands." + trigger.key()));
        commands.addAll(arena.commands(trigger));
        if (commands.isEmpty()) {
            return;
        }
        String team = player == null ? null : teamManager.getTeamName(player);
        for (String command : commands) {
            String line = command.replace("%arena_id%", arena.id())
                    .replace("%arena%", Lang.strip(arena.displayName()))
                    .replace("%player%", player == null ? "" : player.getName())
                    .replace("%team%", team == null ? "" : team);
            String withoutSlash = line.startsWith("/") ? line.substring(1) : line;
            Tasks.global(this, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), withoutSlash));
        }
    }

    public static AsterKothPlugin getInstance() {
        return instance;
    }

    /** config.yml, named like this because {@code getConfig()} belongs to Bukkit. */
    public YamlConfiguration config() {
        return settings.yaml();
    }

    public YamlFile settings() {
        return settings;
    }

    public Lang lang() {
        return lang;
    }

    public ZoneId timezone() {
        return timezone;
    }

    public Updater updater() {
        return updater;
    }

    public DiscordWebhook discord() {
        return discord;
    }

    public ChatPrompts prompts() {
        return prompts;
    }

    public ArenaManager getArenaManager() {
        return arenaManager;
    }

    public CaptureManager getCaptureManager() {
        return captureManager;
    }

    public DisplayManager getDisplayManager() {
        return displayManager;
    }

    public Holograms getHolograms() {
        return holograms;
    }

    public ZoneEffects getZoneEffects() {
        return zoneEffects;
    }

    public LeaderboardHolograms getLeaderboardHolograms() {
        return leaderboardHolograms;
    }

    public RewardManager getRewardManager() {
        return rewardManager;
    }

    public StatsManager getStatsManager() {
        return statsManager;
    }

    public WandManager getWandManager() {
        return wandManager;
    }

    public SchedulerManager getSchedulerManager() {
        return schedulerManager;
    }

    public TeamManager getTeamManager() {
        return teamManager;
    }
}
