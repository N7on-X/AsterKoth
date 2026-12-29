package io.github.n7onx.asterkoth.listener;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.world.WorldLoadEvent;

/**
 * Notices players leaving a hill, and shows running KoTHs to players who join.
 */
public final class PlayerListener implements Listener {

    private final AsterKothPlugin plugin;

    public PlayerListener(AsterKothPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.hasChangedPosition()) {
            plugin.getCaptureManager().onMove(event.getPlayer(), event.getTo());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        plugin.getCaptureManager().onMove(event.getPlayer(), event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        plugin.getCaptureManager().onGone(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.getCaptureManager().onGone(event.getPlayer());
        plugin.getWandManager().clearSelection(event.getPlayer());
        plugin.getDisplayManager().getScoreboardManager().onQuit(event.getPlayer());
        plugin.prompts().forget(event.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.getDisplayManager().onJoin(event.getPlayer());
        plugin.updater().remind(event.getPlayer());
    }

    @EventHandler
    public void onWorldLoad(WorldLoadEvent event) {
        plugin.getArenaManager().onWorldLoad(event.getWorld());
    }
}
