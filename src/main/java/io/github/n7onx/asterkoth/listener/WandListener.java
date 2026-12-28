package io.github.n7onx.asterkoth.listener;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.manager.WandManager;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

/**
 * Listens for wand interactions to set KoTH region positions.
 */
public final class WandListener implements Listener {

    private final AsterKothPlugin plugin;
    private final NamespacedKey wandKey;

    public WandListener(AsterKothPlugin plugin) {
        this.plugin = plugin;
        this.wandKey = new NamespacedKey(plugin, WandManager.WAND_TAG);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item == null || item.getType() != Material.BLAZE_ROD)
            return;

        // Check if this is a KoTH wand
        if (!item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE))
            return;
        if (!player.hasPermission("asterkoth.admin"))
            return;

        event.setCancelled(true);

        if (event.getClickedBlock() == null)
            return;
        Location loc = event.getClickedBlock().getLocation();
        var wand = plugin.getWandManager();

        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            wand.setPos1(player, loc);
            sendPositionMessage(player, 1, loc);
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK && event.getHand() == EquipmentSlot.HAND) {
            wand.setPos2(player, loc);
            sendPositionMessage(player, 2, loc);
        }
    }

    private void sendPositionMessage(Player player, int pos, Location at) {
        plugin.lang().send(player, "admin.position-set", Lang.tag("pos", pos),
                Lang.tag("x", at.getBlockX()), Lang.tag("y", at.getBlockY()), Lang.tag("z", at.getBlockZ()));
    }
}
