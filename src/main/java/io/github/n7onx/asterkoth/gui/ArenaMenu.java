package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.arena.Arena.ArenaState;
import io.github.n7onx.asterkoth.arena.region.CuboidRegion;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.util.TimeText;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.function.IntConsumer;

/** Everything about one arena. */
final class ArenaMenu extends AdminMenu {

    private static final int MAX_SECONDS = 86_400;

    private final Arena arena;

    ArenaMenu(AsterKothPlugin plugin, Player viewer, Arena arena) {
        super(plugin, viewer, 5);
        this.arena = arena;
    }

    /** Also false once the arena was deleted, so an old menu cannot bring it back. */
    @Override
    protected boolean mayUse() {
        return super.mayUse() && plugin.getArenaManager().getArena(arena.id()) == arena;
    }

    @Override
    protected boolean live() {
        return true;
    }

    @Override
    protected Component title() {
        return plugin.lang().get("gui.arena.title", Lang.tag("id", arena.id()));
    }

    static TagResolver tags(AsterKothPlugin plugin, Arena arena) {
        Lang lang = plugin.lang();
        Location center = arena.region().getCenter();
        String off = lang.raw("gui.off");
        return TagResolver.resolver(
                plugin.getDisplayManager().tags(arena, null),
                Lang.tag("id", arena.id()),
                Lang.tag("state", lang.get("gui.state." + arena.state().name().toLowerCase())),
                Lang.tag("mode", lang.get("gui.mode." + arena.captureMode().name().toLowerCase())),
                Lang.tag("capture-time", TimeText.clock(arena.captureTime())),
                Lang.tag("max-score", arena.maxScore()),
                Lang.tag("grace", arena.gracePeriod() == 0 ? off : arena.gracePeriod() + "s"),
                Lang.tag("duration", arena.maxDuration() == 0 ? off : TimeText.clock(arena.maxDuration())),
                Lang.tag("rewards", arena.rewards().size()),
                Lang.tag("world", center.getWorld().getName()), Lang.tag("x", center.getBlockX()),
                Lang.tag("y", center.getBlockY()), Lang.tag("z", center.getBlockZ()));
    }

    @Override
    protected void build() {
        TagResolver tags = tags(plugin, arena);
        set(4, icon(Material.WHITE_BANNER, "gui.arena.info", tags), null);

        if (arena.state() == ArenaState.IDLE) {
            set(10, icon(Material.LIME_WOOL, "gui.arena.start"),
                    e -> runGlobal(() -> plugin.getCaptureManager().startArena(arena)));
        } else {
            set(10, icon(Material.RED_WOOL, "gui.arena.stop"),
                    e -> runGlobal(() -> plugin.getCaptureManager().stopArena(arena)));
        }
        if (arena.state() == ArenaState.PAUSED) {
            set(11, icon(Material.LIME_DYE, "gui.arena.resume"),
                    e -> runGlobal(() -> plugin.getCaptureManager().resumeArena(arena)));
        } else {
            set(11, icon(Material.YELLOW_DYE, "gui.arena.pause"),
                    e -> runGlobal(() -> plugin.getCaptureManager().pauseArena(arena)));
        }
        set(12, icon(Material.CHEST, "gui.arena.rewards", tags), e -> new RewardMenu(plugin, viewer, arena).open());
        set(14, icon(Material.NAME_TAG, "gui.arena.rename", tags), e -> plugin.prompts().ask(viewer,
                "prompt.display-name", name -> {
                    if (mayUse()) {
                        arena.setDisplayName(name);
                        plugin.getArenaManager().save(arena);
                    }
                    open();
                }, this::open));
        set(15, icon(Material.ENDER_PEARL, "gui.arena.teleport", tags), e -> {
            Location to = arena.region().getCenter();
            to.setY(arena.region().minY() + 1);
            viewer.closeInventory();
            viewer.teleportAsync(to);
        });
        set(16, icon(Material.TNT, "gui.arena.delete"), e -> new ConfirmMenu(plugin, viewer,
                plugin.lang().get("gui.arena.delete-title", Lang.tag("id", arena.id())), this::delete, this::open)
                .open());

        set(28, icon(Material.CLOCK, "gui.arena.capture-time", tags),
                e -> number(e, arena.captureTime(), 10, 60, 1, MAX_SECONDS, arena::setCaptureTime));
        set(29, icon(Material.LEVER, "gui.arena.mode", tags), e -> {
            arena.setCaptureMode(arena.captureMode() == Arena.CaptureMode.CAPTURE
                    ? Arena.CaptureMode.SCORE : Arena.CaptureMode.CAPTURE);
            changed();
        });
        set(30, icon(Material.EXPERIENCE_BOTTLE, "gui.arena.max-score", tags),
                e -> number(e, arena.maxScore(), 10, 100, 1, 1_000_000, arena::setMaxScore));
        set(31, icon(Material.FEATHER, "gui.arena.grace", tags),
                e -> number(e, arena.gracePeriod(), 1, 5, 0, MAX_SECONDS, arena::setGracePeriod));
        set(32, icon(Material.BELL, "gui.arena.duration", tags),
                e -> number(e, arena.maxDuration(), 60, 600, 0, MAX_SECONDS, arena::setMaxDuration));
        set(33, icon(Material.ARMOR_STAND, "gui.arena.hologram", tags), e -> {
            arena.setHologramLocation(e.isRightClick() ? null : viewer.getLocation().add(0, 1.5, 0));
            changed();
            Location at = arena.hologramLocation();
            plugin.lang().send(viewer, at == null ? "admin.hologram-reset" : "admin.hologram-moved");
        });
        set(34, icon(Material.BLAZE_ROD, "gui.arena.region", tags), e -> {
            CuboidRegion region = plugin.getWandManager().getRegion(viewer);
            if (region == null) {
                plugin.lang().send(viewer, "admin.selection-incomplete");
                return;
            }
            arena.setRegion(region);
            plugin.getWandManager().clearSelection(viewer);
            changed();
            plugin.lang().send(viewer, "admin.region-updated", Lang.tag("arena", arena.id()));
        });

        back(40, () -> new ArenaListMenu(plugin, viewer).open());
        fill(0, 45);
    }

    /** Left/right click to add/subtract, shift for bigger steps, drop key to type a value. */
    private void number(InventoryClickEvent event, int value, int step, int bigStep, int min, int max,
            IntConsumer setter) {
        if (event.getClick() == ClickType.DROP || event.getClick() == ClickType.CONTROL_DROP) {
            plugin.prompts().ask(viewer, "prompt.number", answer -> {
                if (!answer.matches("\\d{1,7}") || Integer.parseInt(answer) < min || Integer.parseInt(answer) > max) {
                    plugin.lang().send(viewer, "admin.invalid-number", Lang.tag("min", min), Lang.tag("max", max));
                } else if (mayUse()) {
                    setter.accept(Integer.parseInt(answer));
                    plugin.getArenaManager().save(arena);
                }
                open();
            }, this::open);
            return;
        }
        int delta = (event.isShiftClick() ? bigStep : step) * (event.isRightClick() ? -1 : 1);
        setter.accept(Math.clamp((long) value + delta, min, max));
        changed();
    }

    private void changed() {
        plugin.getArenaManager().save(arena);
        refresh();
    }

    private void delete() {
        if (!mayUse()) {
            return;
        }
        runGlobal(() -> {
            plugin.getCaptureManager().stopArena(arena);
            plugin.getArenaManager().removeArena(arena.id());
        });
        plugin.lang().send(viewer, "admin.arena-deleted", Lang.tag("arena", arena.id()));
        viewer.closeInventory();
    }
}
