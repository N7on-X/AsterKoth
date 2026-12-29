package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.reward.CommandReward;
import io.github.n7onx.asterkoth.reward.EconomyReward;
import io.github.n7onx.asterkoth.reward.ItemReward;
import io.github.n7onx.asterkoth.reward.RewardEntry;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Draws rewards as items. */
final class RewardIcons {

    private RewardIcons() {
    }

    /** @param showCommands whether to show the command itself, for admins only */
    static ItemStack of(Lang lang, RewardEntry entry, List<Component> extraLore, boolean showCommands) {
        List<Component> lore = new ArrayList<>();
        ItemStack item = switch (entry.reward()) {
            case ItemReward r -> {
                ItemStack copy = r.item().clone();
                if (copy.lore() != null) {
                    lore.addAll(copy.lore());
                }
                yield copy;
            }
            case EconomyReward r -> named(Material.GOLD_INGOT,
                    lang.item("gui.rewards.money", Lang.tag("amount", r.describe())));
            case CommandReward r -> named(Material.COMMAND_BLOCK, showCommands
                    ? lang.item("gui.rewards.command", Lang.tag("command", r.describe()))
                    : lang.item("gui.rewards.command-hidden"));
        };
        lore.add(lang.item("gui.rewards.chance", Lang.tag("chance", entry.chanceText())));
        lore.addAll(extraLore);
        item.editMeta(meta -> meta.lore(lore));
        return item;
    }

    private static ItemStack named(Material material, Component name) {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> meta.displayName(name));
        return item;
    }
}
