package io.github.n7onx.asterkoth.manager;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.reward.RewardEntry;
import io.github.n7onx.asterkoth.util.Tasks;
import org.bukkit.entity.Player;

import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

/**
 * Handles granting rewards to KoTH winners.
 */
public final class RewardManager {

    private final AsterKothPlugin plugin;

    public RewardManager(AsterKothPlugin plugin) {
        this.plugin = plugin;
    }

    /** Roll each of the arena's rewards for this player. */
    public void grantRewards(Player player, Arena arena) {
        Tasks.entity(plugin, player, () -> {
            for (RewardEntry entry : arena.rewards()) {
                if (!entry.wins(ThreadLocalRandom.current().nextDouble(100))) {
                    continue;
                }
                try {
                    entry.reward().grant(player, arena, plugin);
                } catch (RuntimeException e) {
                    plugin.getLogger().log(Level.WARNING, "Failed to give reward '" + entry.reward().describe()
                            + "' to " + player.getName(), e);
                }
            }
        });
    }
}
