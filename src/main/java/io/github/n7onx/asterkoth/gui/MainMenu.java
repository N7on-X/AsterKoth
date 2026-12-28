package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.arena.Arena.ArenaState;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.manager.StatsManager.Period;
import io.github.n7onx.asterkoth.scheduler.SchedulerManager;
import io.github.n7onx.asterkoth.util.TimeText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** What players see: live and upcoming KoTHs, their stats and the leaderboard. */
public final class MainMenu extends Menu {

    public MainMenu(AsterKothPlugin plugin, Player viewer) {
        super(plugin, viewer, 6);
    }

    @Override
    protected Component title() {
        return plugin.lang().get("gui.main.title");
    }

    @Override
    protected boolean live() {
        return true;
    }

    @Override
    protected void build() {
        SchedulerManager scheduler = plugin.getSchedulerManager();
        List<Arena> arenas = new ArrayList<>(plugin.getArenaManager().getArenas());
        arenas.sort(Comparator.comparingLong(this::sortKey));

        // null stands for a scheduled random KoTH, shown after the live ones.
        SchedulerManager.Upcoming random = scheduler.next("random");
        if (random != null) {
            int live = (int) arenas.stream().filter(a -> a.state() != ArenaState.IDLE).count();
            arenas.add(live, null);
        }
        list(arenas, (slot, arena) -> {
            if (arena == null) {
                set(slot, icon(Material.ENDER_EYE, "gui.main.random",
                        Lang.tag("time", TimeText.countdown(random.secondsLeft()))), null);
            } else {
                set(slot, arenaIcon(arena), e -> new RewardPreviewMenu(plugin, viewer, arena).open());
            }
        });
        if (arenas.isEmpty()) {
            set(22, icon(Material.BARRIER, "gui.main.empty"), null);
        }

        set(48, icon(Material.GOLDEN_HELMET, "gui.main.leaderboard"),
                e -> new LeaderboardMenu(plugin, viewer, Period.WEEKLY).open());
        set(49, statsIcon(), null);
        if (viewer.hasPermission(AdminMenu.PERMISSION)) {
            set(50, icon(Material.COMPARATOR, "gui.main.admin"), e -> {
                if (viewer.hasPermission(AdminMenu.PERMISSION)) {
                    new ArenaListMenu(plugin, viewer).open();
                }
            });
        }
        fill(45, 54);
    }

    /** Live first, then by start time, then unscheduled ones. */
    private long sortKey(Arena arena) {
        if (arena.state() != ArenaState.IDLE) {
            return -1;
        }
        SchedulerManager.Upcoming next = plugin.getSchedulerManager().next(arena.id());
        return next == null ? Long.MAX_VALUE : next.at().getEpochSecond();
    }

    private ItemStack arenaIcon(Arena arena) {
        Location center = arena.region().getCenter();
        SchedulerManager.Upcoming next = plugin.getSchedulerManager().next(arena.id());
        TagResolver tags = TagResolver.resolver(
                plugin.getDisplayManager().tags(arena, null),
                Lang.tag("world", center.getWorld().getName()), Lang.tag("x", center.getBlockX()),
                Lang.tag("y", center.getBlockY()), Lang.tag("z", center.getBlockZ()),
                Lang.tag("rewards", arena.rewards().size()),
                Lang.tag("next", next == null ? "" : TimeText.countdown(next.secondsLeft())));
        return switch (arena.state()) {
            case ACTIVE -> icon(Material.LIME_BANNER, "gui.main.live", tags);
            case PAUSED -> icon(Material.YELLOW_BANNER, "gui.main.paused", tags);
            case IDLE -> next == null ? icon(Material.WHITE_BANNER, "gui.main.unscheduled", tags)
                    : icon(Material.CLOCK, "gui.main.upcoming", tags);
        };
    }

    private ItemStack statsIcon() {
        var stats = plugin.getStatsManager();
        ItemStack head = icon(Material.PLAYER_HEAD, "gui.main.stats",
                Lang.tag("daily", stats.wins(viewer.getUniqueId(), Period.DAILY)),
                Lang.tag("weekly", stats.wins(viewer.getUniqueId(), Period.WEEKLY)),
                Lang.tag("total", stats.wins(viewer.getUniqueId(), Period.TOTAL)));
        head.editMeta(SkullMeta.class, meta -> meta.setPlayerProfile(viewer.getPlayerProfile()));
        return head;
    }
}
