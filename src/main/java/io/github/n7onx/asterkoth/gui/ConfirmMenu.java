package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Asks before doing something that cannot be undone. */
final class ConfirmMenu extends AdminMenu {

    private final Component title;
    private final Runnable onConfirm;
    private final Runnable onCancel;

    ConfirmMenu(AsterKothPlugin plugin, Player viewer, Component title, Runnable onConfirm, Runnable onCancel) {
        super(plugin, viewer, 3);
        this.title = title;
        this.onConfirm = onConfirm;
        this.onCancel = onCancel;
    }

    @Override
    protected Component title() {
        return title;
    }

    @Override
    protected void build() {
        set(11, icon(Material.RED_CONCRETE, "gui.confirm.yes"), e -> onConfirm.run());
        set(15, icon(Material.LIME_CONCRETE, "gui.confirm.no"), e -> onCancel.run());
        fill(0, 27);
    }
}
