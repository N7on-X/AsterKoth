package io.github.n7onx.asterkoth.leaderboard;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.manager.StatsManager.Period;
import io.github.n7onx.asterkoth.storage.PlayerStats;
import io.github.n7onx.asterkoth.util.Tasks;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;

/**
 * Permanent leaderboard holograms, one per period. Locations live in leaderboards.yml.
 */
public final class LeaderboardHolograms {

    private final AsterKothPlugin plugin;
    private final File file;
    private volatile YamlConfiguration yaml = new YamlConfiguration();
    private @Nullable ScheduledTask task;

    public LeaderboardHolograms(AsterKothPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "leaderboards.yml");
    }

    public void load() {
        yaml = YamlConfiguration.loadConfiguration(file);
        for (Period period : Period.values()) {
            plugin.getHolograms().remove(name(period));
        }
        if (task == null) {
            // Brings holograms back after their chunk was unloaded.
            task = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, t -> draw(), 40L, 40L);
        }
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    public void refresh() {
        Tasks.global(plugin, this::draw);
    }

    private void draw() {
        for (Period period : Period.values()) {
            ConfigurationSection s = yaml.getConfigurationSection(period.key());
            World world = s == null ? null : Bukkit.getWorld(s.getString("world", ""));
            if (world != null) {
                Location location = new Location(world, s.getDouble("x"), s.getDouble("y"), s.getDouble("z"));
                plugin.getHolograms().show(name(period), location, lines(period));
            }
        }
    }

    private List<Component> lines(Period period) {
        Lang lang = plugin.lang();
        int size = Math.max(1, plugin.config().getInt("leaderboard.size"));
        List<PlayerStats> top = plugin.getStatsManager().top(period, size);
        List<Component> lines = new ArrayList<>();
        lines.add(lang.get("leaderboard.title", Lang.tag("period", lang.get("leaderboard." + period.key()))));
        for (int i = 0; i < top.size(); i++) {
            lines.add(lang.get("leaderboard.line", Lang.tag("rank", i + 1),
                    Lang.tag("player", top.get(i).playerName()), Lang.tag("wins", top.get(i).totalWins())));
        }
        if (top.isEmpty()) {
            lines.add(lang.get("leaderboard.empty"));
        }
        return lines;
    }

    public void place(Period period, Location location) {
        ConfigurationSection s = yaml.createSection(period.key());
        s.set("world", location.getWorld().getName());
        s.set("x", location.getX());
        s.set("y", location.getY());
        s.set("z", location.getZ());
        save();
        refresh();
    }

    /** @return false if there was none */
    public boolean remove(Period period) {
        if (!yaml.isSet(period.key())) {
            return false;
        }
        yaml.set(period.key(), null);
        save();
        plugin.getHolograms().remove(name(period));
        return true;
    }

    private void save() {
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save leaderboards.yml", e);
        }
    }

    private static String name(Period period) {
        return "leaderboard:" + period.key();
    }
}
