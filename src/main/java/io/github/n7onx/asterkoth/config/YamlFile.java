package io.github.n7onx.asterkoth.config;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.logging.Level;

/**
 * A YAML file with bundled defaults. Options added in an update are written into the
 * user's file (with their comments) without touching anything they changed.
 */
public final class YamlFile {

    private final JavaPlugin plugin;
    private final File file;
    private final String resource;
    private YamlConfiguration yaml = new YamlConfiguration();

    /**
     * @param resource bundled file providing defaults
     */
    public YamlFile(JavaPlugin plugin, String path, String resource) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), path);
        this.resource = resource;
    }

    /**
     * Loads the file. If it has a syntax error the previous values are kept and the file is
     * left alone, so a typo never wipes a configuration.
     *
     * @return false if the file could not be read
     */
    public boolean load() {
        YamlConfiguration defaults = readResource();
        YamlConfiguration loaded = new YamlConfiguration();
        loaded.options().width(200);
        try {
            if (!file.exists()) {
                writeResource();
            }
            loaded.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not read " + file.getName()
                    + ", keeping the previous values. Fix this and run /akoth reload: " + e.getMessage());
            yaml.setDefaults(defaults);
            return false;
        }

        boolean changed = false;
        for (String key : defaults.getKeys(true)) {
            if (!loaded.isSet(key) && !defaults.isConfigurationSection(key)) {
                loaded.set(key, defaults.get(key));
                loaded.setComments(key, defaults.getComments(key));
                changed = true;
            }
        }
        yaml = loaded;
        yaml.setDefaults(defaults);
        if (changed) {
            try {
                yaml.save(file);
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Could not save " + file.getName(), e);
            }
        }
        return true;
    }

    public YamlConfiguration yaml() {
        return yaml;
    }

    private void writeResource() throws IOException {
        Files.createDirectories(file.getParentFile().toPath());
        try (InputStream in = plugin.getResource(resource)) {
            Files.copy(in, file.toPath());
        }
    }

    private YamlConfiguration readResource() {
        YamlConfiguration config = new YamlConfiguration();
        try (InputStream in = plugin.getResource(resource)) {
            if (in != null) {
                config.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalStateException("Bundled " + resource + " is broken", e);
        }
        return config;
    }
}
