package io.github.n7onx.asterkoth.reward;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import org.bukkit.entity.Player;

/**
 * Something a KoTH winner receives.
 */
public sealed interface Reward permits CommandReward, ItemReward, EconomyReward {

    /** Give this reward. Called on the player's own thread. */
    void grant(Player player, Arena arena, AsterKothPlugin plugin);

    /** Get a human-readable description of this reward. */
    String describe();
}
