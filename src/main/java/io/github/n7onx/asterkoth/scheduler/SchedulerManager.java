package io.github.n7onx.asterkoth.scheduler;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;

import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Starts KOTHs at their scheduled times and announces upcoming ones. Entries live in schedule.yml.
 */
public final class SchedulerManager {

    /** One entry together with when it fires next. */
    private static final class Slot {
        final ScheduleEntry entry;
        volatile Instant next;
        final Set<Integer> remindersSent = new HashSet<>();

        Slot(ScheduleEntry entry) {
            this.entry = entry;
        }
    }

    public record Upcoming(ScheduleEntry entry, Instant at) {
        public long secondsLeft() {
            return Math.max(0, at.getEpochSecond() - Instant.now().getEpochSecond());
        }
    }

    private final AsterKothPlugin plugin;
    private final File file;
    private final List<Slot> slots = new CopyOnWriteArrayList<>();
    private @Nullable ScheduledTask task;

    public SchedulerManager(AsterKothPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "schedule.yml");
    }

    public void load() {
        if (!file.exists()) {
            plugin.saveResource("schedule.yml", false);
        }
        List<Slot> loaded = new ArrayList<>();
        for (String line : YamlConfiguration.loadConfiguration(file).getStringList("schedule")) {
            try {
                loaded.add(prepare(ScheduleEntry.parse(line)));
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Skipping schedule entry '" + line + "': " + e.getMessage());
            }
        }
        slots.clear();
        slots.addAll(loaded);
        if (task == null) {
            task = plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(plugin, t -> tick(), 20L, 20L);
        }
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private Slot prepare(ScheduleEntry entry) {
        Slot slot = new Slot(entry);
        advance(slot);
        return slot;
    }

    private void advance(Slot slot) {
        ZonedDateTime now = ZonedDateTime.now(plugin.timezone());
        slot.next = slot.entry.next(now).toInstant();
        slot.remindersSent.clear();
        // Reminders whose moment has already gone by would be wrong, so skip them.
        for (int minutes : reminderMinutes()) {
            if (now.toInstant().isAfter(slot.next.minusSeconds(minutes * 60L))) {
                slot.remindersSent.add(minutes);
            }
        }
    }

    private List<Integer> reminderMinutes() {
        return plugin.config().getIntegerList("discord.upcoming-minutes");
    }

    private void tick() {
        Instant now = Instant.now();
        for (Slot slot : slots) {
            for (int minutes : reminderMinutes()) {
                if (!now.isBefore(slot.next.minusSeconds(minutes * 60L)) && slot.remindersSent.add(minutes)) {
                    plugin.discord().upcoming(slot.entry, slot.next, minutes);
                }
            }
            if (!now.isBefore(slot.next)) {
                advance(slot);
                start(slot.entry);
            }
        }
    }

    private void start(ScheduleEntry entry) {
        Arena arena;
        if (entry.isRandom()) {
            List<Arena> idle = plugin.getArenaManager().getArenas().stream()
                    .filter(a -> a.state() == Arena.ArenaState.IDLE).toList();
            arena = idle.isEmpty() ? null : idle.get(ThreadLocalRandom.current().nextInt(idle.size()));
        } else {
            arena = plugin.getArenaManager().getArena(entry.arenaId());
        }
        if (arena == null) {
            plugin.getLogger().warning("Scheduled KOTH '" + entry.serialize() + "' has no arena to start.");
        } else if (!plugin.getCaptureManager().startArena(arena)) {
            plugin.getLogger().info("Scheduled KOTH '" + arena.id() + "' was skipped: it is already running.");
        }
    }

    public void add(ScheduleEntry entry) {
        slots.add(prepare(entry));
        save();
    }

    public boolean remove(int index) {
        if (index < 0 || index >= slots.size()) {
            return false;
        }
        slots.remove(index);
        save();
        return true;
    }

    public boolean remove(ScheduleEntry entry) {
        for (Slot slot : slots) {
            if (slot.entry.equals(entry)) {
                slots.remove(slot);
                save();
                return true;
            }
        }
        return false;
    }

    private void save() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        yaml.set("schedule", getEntries().stream().map(ScheduleEntry::serialize).toList());
        try {
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save schedule.yml", e);
        }
    }

    public List<ScheduleEntry> getEntries() {
        return slots.stream().map(s -> s.entry).toList();
    }

    /** All entries, soonest first. */
    public List<Upcoming> upcoming() {
        return slots.stream().map(s -> new Upcoming(s.entry, s.next))
                .sorted(Comparator.comparing(Upcoming::at)).toList();
    }

    /** The next start of a specific arena, or of any arena when {@code arenaId} is null. */
    public @Nullable Upcoming next(@Nullable String arenaId) {
        return upcoming().stream()
                .filter(u -> arenaId == null || u.entry().arenaId().equalsIgnoreCase(arenaId))
                .findFirst().orElse(null);
    }
}
