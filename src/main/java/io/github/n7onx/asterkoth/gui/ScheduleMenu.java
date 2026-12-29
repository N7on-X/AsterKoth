package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.util.TimeText;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Automatic starts, soonest first. */
final class ScheduleMenu extends AdminMenu {

    ScheduleMenu(AsterKothPlugin plugin, Player viewer) {
        super(plugin, viewer, 6);
    }

    @Override
    protected Component title() {
        return plugin.lang().get("gui.schedule.title");
    }

    @Override
    protected void build() {
        list(plugin.getSchedulerManager().upcoming(), (slot, upcoming) -> {
            var entry = upcoming.entry();
            boolean known = entry.isRandom() || plugin.getArenaManager().getArena(entry.arenaId()) != null;
            set(slot, icon(known ? Material.CLOCK : Material.BARRIER, "gui.schedule.entry",
                    Lang.tag("arena", entry.arenaId()),
                    Lang.tag("day", plugin.lang().get("day." + entry.dayName().toLowerCase())),
                    Lang.tag("clock", entry.timeText()),
                    Lang.tag("time", TimeText.countdown(upcoming.secondsLeft()))), e -> {
                        if (e.isShiftClick() && e.isRightClick()) {
                            plugin.getSchedulerManager().remove(entry);
                            refresh();
                        }
                    });
        });
        back(BACK, () -> new ArenaListMenu(plugin, viewer).open());
        set(49, icon(Material.NETHER_STAR, "gui.schedule.add"), e -> new ScheduleAddMenu(plugin, viewer).open());
        fill(45, 54);
    }
}
