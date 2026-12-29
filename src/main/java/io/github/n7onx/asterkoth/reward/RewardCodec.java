package io.github.n7onx.asterkoth.reward;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts rewards to and from their one-line form:
 * {@code [chance%|]COMMAND:cmd}, {@code ECONOMY:amount}, {@code ITEM:material[:amount]}
 * or {@code ITEM_DATA:base64} for items with names, enchantments and so on.
 */
public final class RewardCodec {

    private static final Pattern CHANCE = Pattern.compile("^(\\d+(?:\\.\\d+)?)%\\|(.*)$", Pattern.DOTALL);

    private RewardCodec() {
    }

    /** @return the reward, or null if the text is not a valid reward */
    public static @Nullable RewardEntry parse(String raw) {
        double chance = 100;
        String body = raw.trim();
        Matcher matcher = CHANCE.matcher(body);
        if (matcher.matches()) {
            chance = Double.parseDouble(matcher.group(1));
            body = matcher.group(2).trim();
            if (chance <= 0 || chance > 100) {
                return null;
            }
        }
        Reward reward;
        try {
            reward = parseBody(body);
        } catch (RuntimeException e) {
            return null;
        }
        return reward == null ? null : new RewardEntry(reward, chance);
    }

    private static @Nullable Reward parseBody(String body) {
        if (body.startsWith("ECONOMY:")) {
            double amount = Double.parseDouble(body.substring(8));
            return amount > 0 && Double.isFinite(amount) ? new EconomyReward(amount) : null;
        }
        if (body.startsWith("ITEM_DATA:")) {
            return new ItemReward(ItemStack.deserializeBytes(Base64.getDecoder().decode(body.substring(10))));
        }
        if (body.startsWith("ITEM:")) {
            String[] parts = body.split(":");
            Material material = Material.matchMaterial(parts[1]);
            int amount = parts.length > 2 ? Integer.parseInt(parts[2]) : 1;
            return material == null || !material.isItem() || material.isAir() || amount < 1 ? null
                    : new ItemReward(new ItemStack(material, amount));
        }
        String command = body.startsWith("COMMAND:") ? body.substring(8).trim() : body;
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        return command.isBlank() ? null : new CommandReward(command);
    }

    public static String serialize(RewardEntry entry) {
        String body = switch (entry.reward()) {
            case CommandReward r -> "COMMAND:" + r.command();
            case EconomyReward r -> "ECONOMY:" + r.amount();
            case ItemReward r -> r.item().hasItemMeta()
                    ? "ITEM_DATA:" + Base64.getEncoder().encodeToString(r.item().serializeAsBytes())
                    : "ITEM:" + r.item().getType().name() + ":" + r.item().getAmount();
        };
        return entry.chance() >= 100 ? body : entry.chanceText() + "%|" + body;
    }
}
