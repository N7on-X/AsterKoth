package io.github.n7onx.asterkoth.manager;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.region.CuboidRegion;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages wand selections for KoTH region creation.
 */
public final class WandManager {

    private static final int AIR_ABOVE_FLOOR = 4;

    private final Map<UUID, Selection> selections = new ConcurrentHashMap<>();

    public void setPos1(Player player, Location location) {
        selections.computeIfAbsent(player.getUniqueId(), k -> new Selection())
                .setPos1(location);
    }

    public void setPos2(Player player, Location location) {
        selections.computeIfAbsent(player.getUniqueId(), k -> new Selection())
                .setPos2(location);
    }

    public @Nullable Selection getSelection(Player player) {
        return selections.get(player.getUniqueId());
    }

    public void clearSelection(Player player) {
        selections.remove(player.getUniqueId());
    }

    /** The selected box, or null if the selection is not complete. */
    public @Nullable CuboidRegion getRegion(Player player) {
        Selection selection = getSelection(player);
        if (selection == null || !selection.isComplete()) {
            return null;
        }
        Location a = selection.getPos1();
        Location b = selection.getPos2();
        double minY = Math.min(a.getY(), b.getY());
        double maxY = Math.max(a.getY(), b.getY());
        // Admins naturally click the floor, but players stand above it.
        if (maxY - minY < AIR_ABOVE_FLOOR) {
            maxY = minY + AIR_ABOVE_FLOOR;
        }
        return new CuboidRegion(a.getWorld(), a.getX(), minY, a.getZ(), b.getX(), maxY, b.getZ());
    }

    public static ItemStack createWand(AsterKothPlugin plugin) {
        ItemStack wand = new ItemStack(Material.BLAZE_ROD);
        wand.editMeta(meta -> {
            meta.displayName(plugin.lang().item("wand.name"));
            meta.lore(plugin.lang().itemList("wand.lore"));
            meta.setEnchantmentGlintOverride(true);
            meta.getPersistentDataContainer().set(new NamespacedKey(plugin, WAND_TAG), PersistentDataType.BYTE, (byte) 1);
        });
        return wand;
    }

    /**
     * Represents a player's two-point selection.
     */
    public static final class Selection {
        private @Nullable Location pos1;
        private @Nullable Location pos2;

        public @Nullable Location getPos1() {
            return pos1;
        }

        public void setPos1(@Nullable Location pos1) {
            this.pos1 = pos1;
        }

        public @Nullable Location getPos2() {
            return pos2;
        }

        public void setPos2(@Nullable Location pos2) {
            this.pos2 = pos2;
        }

        /** Both corners are set, in the same world. */
        public boolean isComplete() {
            return pos1 != null && pos2 != null && pos1.getWorld().equals(pos2.getWorld());
        }
    }

    /**
     * Marks the wand item.
     */
    public static final String WAND_TAG = "asterkoth_wand";
}
