package io.github.n7onx.asterkoth.reward;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/**
 * Reward that dispatches a console command with %player% and %arena% replaced.
 */
public record CommandReward(String command) implements Reward {

    @Override
    public void grant(Player player, Arena arena, AsterKothPlugin plugin) {
        String parsed = command.replace("%player%", player.getName()).replace("%arena%", arena.id());
        Tasks.global(plugin, () -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), parsed));
    }

    @Override
    public String describe() {
        return "/" + command;
    }
}
