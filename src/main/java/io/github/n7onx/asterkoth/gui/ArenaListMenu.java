package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.arena.region.CuboidRegion;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.manager.ArenaManager;
import io.github.n7onx.asterkoth.manager.WandManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** The admin start page: every arena, plus creating, scheduling and testing. */
public final class ArenaListMenu extends AdminMenu {

    public ArenaListMenu(AsterKothPlugin plugin, Player viewer) {
        super(plugin, viewer, 6);
    }

    @Override
    protected Component title() {
        return plugin.lang().get("gui.admin.title");
    }

    @Override
    protected void build() {
        list(List.copyOf(plugin.getArenaManager().getArenas()), (slot, arena) -> {
            Material material = switch (arena.state()) {
                case ACTIVE -> Material.LIME_CONCRETE;
                case PAUSED -> Material.YELLOW_CONCRETE;
                case IDLE -> Material.LIGHT_GRAY_CONCRETE;
            };
            set(slot, icon(material, "gui.admin.arena", ArenaMenu.tags(plugin, arena)),
                    e -> new ArenaMenu(plugin, viewer, arena).open());
        });

        back(BACK, () -> new MainMenu(plugin, viewer).open());
        set(47, icon(Material.BLAZE_ROD, "gui.admin.wand"), e -> {
            viewer.closeInventory();
            viewer.getInventory().addItem(WandManager.createWand(plugin));
            plugin.lang().send(viewer, "admin.wand-given");
        });
        set(48, icon(Material.NETHER_STAR, "gui.admin.create"), e -> create());
        set(49, icon(Material.CLOCK, "gui.admin.schedule"), e -> new ScheduleMenu(plugin, viewer).open());
        set(50, icon(Material.PAPER, "gui.admin.webhook"), e -> testWebhook(plugin, viewer));
        set(51, icon(Material.REPEATER, "gui.admin.reload"), e -> viewer.performCommand("koth reload"));
        fill(45, 54);
    }

    private void create() {
        CuboidRegion region = plugin.getWandManager().getRegion(viewer);
        if (region == null) {
            viewer.closeInventory();
            plugin.lang().send(viewer, "admin.selection-incomplete");
            return;
        }
        plugin.prompts().ask(viewer, "prompt.arena-id", answer -> {
            String id = answer.toLowerCase(Locale.ROOT).replace(' ', '_');
            if (!ArenaManager.isValidId(id)) {
                plugin.lang().send(viewer, "admin.invalid-name");
            } else if (plugin.getArenaManager().arenaExists(id)) {
                plugin.lang().send(viewer, "admin.arena-exists", Lang.tag("arena", id));
            } else {
                Arena arena = plugin.getArenaManager().create(id, region);
                plugin.getWandManager().clearSelection(viewer);
                plugin.lang().send(viewer, "admin.arena-created", Lang.tag("arena", id));
                new ArenaMenu(plugin, viewer, arena).open();
            }
        }, this::open);
    }

    public static void testWebhook(AsterKothPlugin plugin, net.kyori.adventure.audience.Audience target) {
        plugin.lang().send(target, "admin.webhook-sending");
        plugin.discord().test().thenAccept(error -> {
            if (error == null) {
                plugin.lang().send(target, "admin.webhook-ok");
            } else {
                plugin.lang().send(target, "admin.webhook-failed", Lang.tag("error", error));
            }
        });
    }
}
