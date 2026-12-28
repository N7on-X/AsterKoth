package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;

/**
 * Routes clicks to menus and makes sure nothing can be taken out of or put into them.
 */
public final class MenuListener implements Listener {

    private final AsterKothPlugin plugin;

    public MenuListener(AsterKothPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) {
            return;
        }
        boolean inMenu = event.getClickedInventory() == event.getView().getTopInventory();
        if (!inMenu && menu.acceptsItems() && isHarmless(event)) {
            return; // Let admins pick up their own items to drop them in.
        }
        event.setCancelled(true);
        if (event.getClickedInventory() == null || !menu.mayUse()) {
            return;
        }
        if (inMenu) {
            menu.click(event);
        } else if (event.isShiftClick() && menu.acceptsItems()) {
            addItem(menu, event.getCurrentItem());
        }
    }

    /** Plain clicks that only move items within the player's own inventory. */
    private static boolean isHarmless(InventoryClickEvent event) {
        return switch (event.getAction()) {
            case PICKUP_ALL, PICKUP_HALF, PICKUP_ONE, PICKUP_SOME,
                    PLACE_ALL, PLACE_ONE, PLACE_SOME, SWAP_WITH_CURSOR -> true;
            default -> false;
        };
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof Menu menu)) {
            return;
        }
        int menuSize = event.getView().getTopInventory().getSize();
        boolean touchesMenu = event.getRawSlots().stream().anyMatch(slot -> slot < menuSize);
        if (touchesMenu || !menu.acceptsItems()) {
            event.setCancelled(true);
        }
        // A click with a slight mouse movement arrives as a drag.
        if (touchesMenu && menu.acceptsItems() && menu.mayUse()) {
            addItem(menu, event.getOldCursor());
        }
    }

    private void addItem(Menu menu, ItemStack item) {
        if (item != null && !item.isEmpty()) {
            ItemStack copy = item.clone();
            Tasks.entity(plugin, menu.viewer(), () -> menu.addItem(copy));
        }
    }

    /** Menus must not stay open without this listener, or their items could be taken. */
    public static void closeAll(AsterKothPlugin plugin) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (plugin.isEnabled()) {
                Tasks.entity(plugin, player, () -> close(player));
                continue;
            }
            try {
                close(player);
            } catch (RuntimeException ignored) {
                // Folia only allows this from the player's own thread; it is stopping anyway.
            }
        }
    }

    private static void close(Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) {
            player.closeInventory();
        }
    }
}
