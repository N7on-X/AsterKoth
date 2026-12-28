package io.github.n7onx.asterkoth.reward;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Reward that gives an ItemStack to the player.
 */
public record ItemReward(ItemStack item) implements Reward {

    @Override
    public void grant(Player player, Arena arena, AsterKothPlugin plugin) {
        var leftover = player.getInventory().addItem(item.clone());
        // Drop any items that didn't fit
        leftover.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
    }

    @Override
    public String describe() {
        return item.getAmount() + "x " + item.getType().getKey().getKey();
    }
}
