package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.config.Lang;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;

/** Lets players see what an arena's winner can get. */
final class RewardPreviewMenu extends Menu {

    private final Arena arena;

    RewardPreviewMenu(AsterKothPlugin plugin, Player viewer, Arena arena) {
        super(plugin, viewer, 6);
        this.arena = arena;
    }

    @Override
    protected Component title() {
        return plugin.lang().get("gui.preview.title", Lang.styled("arena", arena.displayName()));
    }

    @Override
    protected void build() {
        list(arena.rewards(), (slot, entry) -> set(slot, RewardIcons.of(plugin.lang(), entry, List.of(), false), null));
        if (arena.rewards().isEmpty()) {
            set(22, icon(Material.BARRIER, "gui.preview.empty"), null);
        }
        back(BACK, () -> new MainMenu(plugin, viewer).open());
        fill(45, 54);
    }
}
