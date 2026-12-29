package io.github.n7onx.asterkoth.reward;

/**
 * A reward and how likely the winner is to get it. Every entry is rolled separately.
 *
 * @param chance percent, from just above 0 to 100
 */
public record RewardEntry(Reward reward, double chance) {

    public RewardEntry {
        chance = Math.clamp(chance, 0.01, 100);
    }

    public RewardEntry(Reward reward) {
        this(reward, 100);
    }

    /** @param roll a random number from 0 (inclusive) to 100 (exclusive) */
    public boolean wins(double roll) {
        return roll < chance;
    }

    public String chanceText() {
        return chance == Math.rint(chance) ? String.valueOf((long) chance) : String.valueOf(chance);
    }
}
