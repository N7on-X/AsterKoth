package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import org.bukkit.entity.Player;

/** A menu that stops working the moment its viewer loses admin rights. */
abstract class AdminMenu extends Menu {

    static final String PERMISSION = "asterkoth.admin";

    AdminMenu(AsterKothPlugin plugin, Player viewer, int rows) {
        super(plugin, viewer, rows);
    }

    @Override
    protected boolean mayUse() {
        return viewer.hasPermission(PERMISSION);
    }
}
