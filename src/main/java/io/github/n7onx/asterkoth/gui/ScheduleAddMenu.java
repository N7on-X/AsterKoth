package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.scheduler.ScheduleEntry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** Picks a day, time and arena for a new automatic start. */
final class ScheduleAddMenu extends AdminMenu {

    /** 0 is daily, 1 to 7 are Monday to Sunday. */
    private int day;
    private int hour = 18;
    private int minute;
    private int arena;

    ScheduleAddMenu(AsterKothPlugin plugin, Player viewer) {
        super(plugin, viewer, 3);
    }

    @Override
    protected Component title() {
        return plugin.lang().get("gui.schedule-add.title");
    }

    private List<String> arenas() {
        List<String> ids = new ArrayList<>(plugin.getArenaManager().getArenaIds());
        ids.add(ScheduleEntry.RANDOM);
        return ids;
    }

    private ScheduleEntry entry() {
        List<String> arenas = arenas();
        arena = Math.min(arena, arenas.size() - 1);
        return new ScheduleEntry(day == 0 ? null : DayOfWeek.of(day), LocalTime.of(hour, minute), arenas.get(arena));
    }

    @Override
    protected void build() {
        ScheduleEntry entry = entry();
        TagResolver tags = TagResolver.resolver(
                Lang.tag("day", plugin.lang().get("day." + entry.dayName().toLowerCase())),
                Lang.tag("clock", entry.timeText()),
                Lang.tag("arena", entry.arenaId()),
                Lang.tag("timezone", plugin.timezone().getId()));

        set(10, icon(Material.PAPER, "gui.schedule-add.day", tags), e -> {
            day = step(e, day, 1, 8);
            refresh();
        });
        set(12, icon(Material.CLOCK, "gui.schedule-add.hour", tags), e -> {
            hour = step(e, hour, 1, 24);
            refresh();
        });
        set(13, icon(Material.REPEATER, "gui.schedule-add.minute", tags), e -> {
            minute = step(e, minute, e.isShiftClick() ? 1 : 5, 60);
            refresh();
        });
        set(15, icon(Material.WHITE_BANNER, "gui.schedule-add.arena", tags), e -> {
            arena = step(e, arena, 1, arenas().size());
            refresh();
        });
        back(18, () -> new ScheduleMenu(plugin, viewer).open());
        set(22, icon(Material.LIME_CONCRETE, "gui.schedule-add.save", tags), e -> {
            plugin.getSchedulerManager().add(entry());
            new ScheduleMenu(plugin, viewer).open();
        });
        fill(0, 27);
    }

    /** Left click forward, right click back, wrapping around. */
    private static int step(InventoryClickEvent event, int value, int amount, int count) {
        return Math.floorMod(value + (event.isRightClick() ? -amount : amount), count);
    }
}
