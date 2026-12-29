package io.github.n7onx.asterkoth.manager;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.arena.region.CuboidRegion;
import io.github.n7onx.asterkoth.arena.region.CylinderRegion;
import io.github.n7onx.asterkoth.arena.region.PolygonRegion;
import io.github.n7onx.asterkoth.arena.region.Region;
import io.github.n7onx.asterkoth.reward.RewardCodec;
import io.github.n7onx.asterkoth.reward.RewardEntry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.logging.Level;
import java.util.regex.Pattern;

/**
 * Manages all KoTH arenas: CRUD, persistence in arenas.yml, and lookups.
 */
public final class ArenaManager {

    private static final Pattern VALID_ID = Pattern.compile("[a-z0-9_-]{1,32}");

    private final AsterKothPlugin plugin;
    private final File file;
    private final Map<String, Arena> arenas = new ConcurrentSkipListMap<>();
    /**
     * The file as last read. Arenas are written over it one by one, so entries we could not load
     * (for example because their world is missing) and hand-written keys survive a save.
     */
    private YamlConfiguration yaml = new YamlConfiguration();
    private boolean fileBroken;

    public ArenaManager(AsterKothPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "arenas.yml");
    }

    public static boolean isValidId(String id) {
        return VALID_ID.matcher(id).matches() && !id.equals("random");
    }

    /** @return false if arenas.yml has a syntax error, in which case nothing changes */
    public synchronized boolean loadArenas() {
        YamlConfiguration loaded = new YamlConfiguration();
        loaded.options().width(Integer.MAX_VALUE);
        if (file.exists()) {
            try {
                loaded.load(file);
            } catch (IOException | InvalidConfigurationException e) {
                fileBroken = true;
                plugin.getLogger().log(Level.SEVERE, "Could not read arenas.yml. It will not be changed until this"
                        + " is fixed and /akoth reload is run: " + e.getMessage());
                return false;
            }
        }
        fileBroken = false;
        yaml = loaded;
        arenas.clear();
        ConfigurationSection all = yaml.getConfigurationSection("arenas");
        if (all != null) {
            for (String id : all.getKeys(false)) {
                load(id, all.getConfigurationSection(id));
            }
        }
        plugin.getLogger().info("Loaded " + arenas.size() + " arenas.");
        return true;
    }

    /** Load arenas that were waiting for this world, e.g. one created by a multi-world plugin. */
    public synchronized void onWorldLoad(World world) {
        ConfigurationSection all = yaml.getConfigurationSection("arenas");
        if (all == null) {
            return;
        }
        for (String id : all.getKeys(false)) {
            ConfigurationSection section = all.getConfigurationSection(id);
            if (section != null && !arenas.containsKey(id.toLowerCase(Locale.ROOT))
                    && world.getName().equals(section.getString("world"))) {
                load(id, section);
            }
        }
    }

    private void load(String id, @Nullable ConfigurationSection section) {
        try {
            if (section == null) {
                throw new IllegalArgumentException("not a section");
            }
            String key = id.toLowerCase(Locale.ROOT);
            if (!isValidId(key)) {
                throw new IllegalArgumentException("names may only use a-z, 0-9, _ and -");
            }
            String worldName = section.getString("world", "world");
            World world = Bukkit.getWorld(worldName);
            if (world == null) {
                plugin.getLogger().warning("Arena '" + id + "' is waiting for world '" + worldName + "' to load.");
                return;
            }
            arenas.put(key, read(key, readRegion(world, section), section,
                    plugin.config().getConfigurationSection("capture-defaults")));
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Skipping arena '" + id + "' in arenas.yml: " + e.getMessage());
        }
    }

    private Arena read(String id, Region region, ConfigurationSection s, ConfigurationSection defaults) {
        Arena arena = new Arena(id, s.getString("display-name", id), region,
                Math.max(1, s.getInt("capture-time", defaults.getInt("capture-time"))),
                Arena.CaptureMode.valueOf(s.getString("capture-mode", defaults.getString("mode"))
                        .toUpperCase(Locale.ROOT)),
                Math.max(0, s.getInt("grace-period", defaults.getInt("grace-period"))),
                Math.max(1, s.getInt("max-score", defaults.getInt("max-score"))));
        arena.setMaxDuration(Math.max(0, s.getInt("max-duration", defaults.getInt("max-duration"))));

        List<RewardEntry> rewards = new ArrayList<>();
        for (String raw : s.getStringList("rewards")) {
            RewardEntry reward = RewardCodec.parse(raw);
            if (reward == null) {
                plugin.getLogger().warning("Arena '" + id + "' has an invalid reward: " + raw);
            } else {
                rewards.add(reward);
            }
        }
        arena.setRewards(rewards);

        for (Arena.CommandTrigger trigger : Arena.CommandTrigger.values()) {
            arena.setCommands(trigger, s.getStringList("commands." + trigger.key()));
        }
        List<Double> hologram = s.getDoubleList("hologram-location");
        if (hologram.size() == 3) {
            arena.setHologramLocation(new Location(region.getWorld(), hologram.get(0), hologram.get(1), hologram.get(2)));
        }
        return arena;
    }

    private static Region readRegion(World world, ConfigurationSection s) {
        return switch (s.getString("region-type", "CUBOID").toUpperCase(Locale.ROOT)) {
            case "CUBOID" -> {
                List<Double> a = s.getDoubleList("pos1");
                List<Double> b = s.getDoubleList("pos2");
                if (a.size() != 3 || b.size() != 3) {
                    throw new IllegalArgumentException("pos1 and pos2 must each be [x, y, z]");
                }
                yield new CuboidRegion(world, a.get(0), a.get(1), a.get(2), b.get(0), b.get(1), b.get(2));
            }
            case "CYLINDER" -> new CylinderRegion(world, s.getDouble("center-x"), s.getDouble("center-z"),
                    s.getDouble("radius"), s.getDouble("min-y"), s.getDouble("max-y"));
            case "POLYGON" -> new PolygonRegion(world, s.getStringList("points").stream().map(p -> {
                String[] xz = p.split(",");
                return new PolygonRegion.Point(Integer.parseInt(xz[0].trim()), Integer.parseInt(xz[1].trim()));
            }).toList(), s.getDouble("min-y"), s.getDouble("max-y"));
            default -> throw new IllegalArgumentException("unknown region-type " + s.getString("region-type"));
        };
    }

    /** Write one arena after it was changed. */
    public synchronized void save(Arena arena) {
        ConfigurationSection s = yaml.getConfigurationSection("arenas." + arena.id());
        if (s == null) {
            s = yaml.createSection("arenas." + arena.id());
        }
        s.set("display-name", arena.displayName());
        s.set("world", arena.region().getWorld().getName());
        s.set("region-type", arena.region().getType());
        for (String key : List.of("pos1", "pos2", "center-x", "center-z", "radius", "min-y", "max-y", "points")) {
            s.set(key, null);
        }
        switch (arena.region()) {
            case CuboidRegion r -> {
                s.set("pos1", List.of(r.minX(), r.minY(), r.minZ()));
                s.set("pos2", List.of(r.maxX(), r.maxY(), r.maxZ()));
            }
            case CylinderRegion r -> {
                s.set("center-x", r.centerX());
                s.set("center-z", r.centerZ());
                s.set("radius", r.radius());
            }
            case PolygonRegion r -> s.set("points", r.points().stream().map(p -> p.x() + "," + p.z()).toList());
        }
        if (!(arena.region() instanceof CuboidRegion)) {
            s.set("min-y", arena.region().minY());
            s.set("max-y", arena.region().maxY());
        }
        s.set("capture-mode", arena.captureMode().name());
        s.set("capture-time", arena.captureTime());
        s.set("max-score", arena.maxScore());
        s.set("grace-period", arena.gracePeriod());
        s.set("max-duration", arena.maxDuration());
        Location hologram = arena.hologramLocation();
        s.set("hologram-location", hologram == null ? null
                : List.of(hologram.getX(), hologram.getY(), hologram.getZ()));
        s.set("rewards", arena.rewards().stream().map(RewardCodec::serialize).toList());
        for (Arena.CommandTrigger trigger : Arena.CommandTrigger.values()) {
            s.set("commands." + trigger.key(), arena.commands(trigger));
        }
        write();
    }

    private void write() {
        if (fileBroken) {
            plugin.getLogger().severe("Change not saved: arenas.yml has a syntax error. Fix it, then /akoth reload.");
            return;
        }
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save arenas.yml", e);
        }
    }

    public @Nullable Arena getArena(@NotNull String id) {
        return arenas.get(id.toLowerCase(Locale.ROOT));
    }

    public @NotNull Collection<Arena> getArenas() {
        return Collections.unmodifiableCollection(arenas.values());
    }

    /** Arenas whose count is running, so not paused ones. */
    public @NotNull Collection<Arena> getActiveArenas() {
        return arenas.values().stream().filter(a -> a.state() == Arena.ArenaState.ACTIVE).toList();
    }

    /** Active and paused arenas. */
    public @NotNull Collection<Arena> getLiveArenas() {
        return arenas.values().stream().filter(a -> a.state() != Arena.ArenaState.IDLE).toList();
    }

    /** Whether the name is taken, including by an arena that is waiting for its world. */
    public synchronized boolean arenaExists(String id) {
        return arenas.containsKey(id.toLowerCase(Locale.ROOT)) || yaml.isSet("arenas." + id);
    }

    /** Create an arena with the default capture settings. */
    public Arena create(String id, Region region) {
        ConfigurationSection defaults = plugin.config().getConfigurationSection("capture-defaults");
        // An empty section makes every setting fall back to its default.
        Arena arena = read(id, region, new YamlConfiguration(), defaults);
        addArena(arena);
        return arena;
    }

    public void addArena(Arena arena) {
        arenas.put(arena.id(), arena);
        save(arena);
    }

    public synchronized boolean removeArena(String id) {
        if (arenas.remove(id.toLowerCase(Locale.ROOT)) == null) {
            return false;
        }
        yaml.set("arenas." + id.toLowerCase(Locale.ROOT), null);
        write();
        return true;
    }

    public @NotNull Set<String> getArenaIds() {
        return Collections.unmodifiableSet(arenas.keySet());
    }
}
