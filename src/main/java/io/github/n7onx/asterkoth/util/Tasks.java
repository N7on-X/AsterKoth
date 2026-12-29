package io.github.n7onx.asterkoth.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

/** Folia-safe scheduling shortcuts. */
public final class Tasks {

    private Tasks() {
    }

    /** Run on the global region: KOTH state changes and console commands belong here. */
    public static void global(Plugin plugin, Runnable task) {
        if (plugin.isEnabled()) {
            Bukkit.getGlobalRegionScheduler().execute(plugin, task);
        }
    }

    /** Run on the thread that owns this entity. Does nothing if the entity is gone. */
    public static void entity(Plugin plugin, Entity entity, Runnable task) {
        if (plugin.isEnabled()) {
            entity.getScheduler().run(plugin, t -> task.run(), null);
        }
    }
}
