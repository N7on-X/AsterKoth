package io.github.n7onx.asterkoth.display;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.util.Tasks;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Floating text by name. The entities are never saved to disk, so a crash cannot leave
 * stray ones behind; instead they are respawned whenever their chunk is loaded.
 */
public final class Holograms {

    private static final class Hologram {
        final Location location;
        volatile Component text;
        volatile boolean removed;
        volatile boolean spawning;
        volatile @Nullable TextDisplay entity;

        Hologram(Location location, Component text) {
            this.location = location;
            this.text = text;
        }
    }

    private final AsterKothPlugin plugin;
    private final Map<String, Hologram> holograms = new ConcurrentHashMap<>();

    public Holograms(AsterKothPlugin plugin) {
        this.plugin = plugin;
    }

    /** Create, move or update a hologram. Call it regularly so it returns after chunk unloads. */
    public void show(String name, Location location, List<Component> lines) {
        Component text = Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), lines);
        Hologram current = holograms.get(name);
        if (current == null || !current.location.equals(location)) {
            remove(name);
            current = new Hologram(location.clone(), text);
            holograms.put(name, current);
        }
        Hologram hologram = current;
        boolean changed = !hologram.text.equals(text);
        hologram.text = text;

        TextDisplay entity = hologram.entity;
        if (entity != null && entity.isValid()) {
            if (changed) {
                Tasks.entity(plugin, entity, () -> entity.text(hologram.text));
            }
        } else if (!hologram.spawning
                && location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) {
            hologram.spawning = true;
            Bukkit.getRegionScheduler().execute(plugin, location, () -> spawn(hologram));
        }
    }

    private void spawn(Hologram hologram) {
        try {
            if (!hologram.removed) {
                hologram.entity = hologram.location.getWorld().spawn(hologram.location, TextDisplay.class, display -> {
                    display.setBillboard(Display.Billboard.CENTER);
                    display.setShadowed(true);
                    display.setDefaultBackground(false);
                    display.setAlignment(TextDisplay.TextAlignment.CENTER);
                    display.setPersistent(false);
                    display.text(hologram.text);
                });
            }
        } finally {
            hologram.spawning = false;
        }
    }

    public void remove(String name) {
        Hologram hologram = holograms.remove(name);
        if (hologram == null) {
            return;
        }
        hologram.removed = true;
        TextDisplay entity = hologram.entity;
        if (entity != null) {
            if (plugin.isEnabled()) {
                Tasks.entity(plugin, entity, entity::remove);
            } else {
                try {
                    entity.remove();
                } catch (RuntimeException ignored) {
                    // Folia forbids this while stopping; the entity is not saved anyway.
                }
            }
        }
    }

    public void removeAll() {
        List.copyOf(holograms.keySet()).forEach(this::remove);
    }
}
