package io.github.n7onx.asterkoth.hook;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Optional Vault economy integration. Looked up on use, because economy plugins may register late.
 */
public final class VaultHook {

    private VaultHook() {
    }

    /** @return false if there is no economy or it refused the payment */
    public static boolean deposit(Player player, double amount) {
        if (!Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            return false;
        }
        var registration = Bukkit.getServicesManager().getRegistration(Economy.class);
        return registration != null
                && registration.getProvider().depositPlayer(player, amount).transactionSuccess();
    }
}
