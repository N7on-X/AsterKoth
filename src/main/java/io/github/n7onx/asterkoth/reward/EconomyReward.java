package io.github.n7onx.asterkoth.reward;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.hook.VaultHook;
import org.bukkit.entity.Player;

/**
 * Reward that deposits money via Vault economy.
 */
public record EconomyReward(double amount) implements Reward {

    @Override
    public void grant(Player player, Arena arena, AsterKothPlugin plugin) {
        if (!VaultHook.deposit(player, amount)) {
            plugin.getLogger().warning("Could not pay " + player.getName() + " $" + amount
                    + ": Vault and an economy plugin are required for money rewards.");
        }
    }

    @Override
    public String describe() {
        return "$" + String.format("%.2f", amount);
    }
}
