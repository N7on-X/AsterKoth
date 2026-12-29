package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.reward.CommandReward;
import io.github.n7onx.asterkoth.reward.EconomyReward;
import io.github.n7onx.asterkoth.reward.ItemReward;
import io.github.n7onx.asterkoth.reward.Reward;
import io.github.n7onx.asterkoth.reward.RewardEntry;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Edits an arena's rewards. Items are copied in, so the admin keeps theirs. */
final class RewardMenu extends AdminMenu {

    private final Arena arena;

    RewardMenu(AsterKothPlugin plugin, Player viewer, Arena arena) {
        super(plugin, viewer, 6);
        this.arena = arena;
    }

    @Override
    protected boolean mayUse() {
        return super.mayUse() && plugin.getArenaManager().getArena(arena.id()) == arena;
    }

    @Override
    protected boolean acceptsItems() {
        return true;
    }

    @Override
    protected void addItem(ItemStack item) {
        add(new ItemReward(item));
        refresh();
    }

    @Override
    protected Component title() {
        return plugin.lang().get("gui.rewards.title", Lang.tag("id", arena.id()));
    }

    @Override
    protected void build() {
        List<Component> help = plugin.lang().itemList("gui.rewards.edit-lore");
        list(arena.rewards(), (slot, entry) -> set(slot,
                RewardIcons.of(plugin.lang(), entry, help, true), e -> edit(e, entry)));

        back(BACK, () -> new ArenaMenu(plugin, viewer, arena).open());
        set(48, icon(Material.COMMAND_BLOCK, "gui.rewards.add-command"), e -> plugin.prompts().ask(viewer,
                "prompt.command", answer -> {
                    String command = answer.startsWith("/") ? answer.substring(1) : answer;
                    if (!command.isBlank()) {
                        add(new CommandReward(command));
                    }
                    open();
                }, this::open));
        set(49, icon(Material.OAK_SIGN, "gui.rewards.help"), null);
        set(50, icon(Material.GOLD_INGOT, "gui.rewards.add-money"), e -> plugin.prompts().ask(viewer,
                "prompt.money", answer -> {
                    if (answer.matches("\\d{1,12}(\\.\\d{1,2})?") && Double.parseDouble(answer) > 0) {
                        add(new EconomyReward(Double.parseDouble(answer)));
                    } else {
                        plugin.lang().send(viewer, "admin.invalid-money");
                    }
                    open();
                }, this::open));
        fill(45, 54);
    }

    private void edit(InventoryClickEvent event, RewardEntry entry) {
        // Dropping an item onto an existing reward adds it instead of changing that reward.
        if (!event.getCursor().isEmpty()) {
            addItem(event.getCursor().clone());
            return;
        }
        int index = arena.rewards().indexOf(entry);
        if (index < 0) {
            refresh();
            return;
        }
        if (event.getClick() == ClickType.DROP || event.getClick() == ClickType.CONTROL_DROP) {
            arena.rewards().remove(index);
        } else {
            double step = event.isShiftClick() ? 1 : 10;
            double chance = entry.chance() + (event.isRightClick() ? -step : step);
            arena.rewards().set(index, new RewardEntry(entry.reward(), Math.clamp(chance, 1, 100)));
        }
        plugin.getArenaManager().save(arena);
        refresh();
    }

    private void add(Reward reward) {
        if (mayUse()) {
            arena.rewards().add(new RewardEntry(reward));
            plugin.getArenaManager().save(arena);
        }
    }
}
