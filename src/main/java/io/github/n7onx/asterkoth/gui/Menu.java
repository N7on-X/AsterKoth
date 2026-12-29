package io.github.n7onx.asterkoth.gui;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.util.Tasks;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * A chest menu for one player. Subclasses fill it in {@link #build()}, which runs again on every
 * {@link #refresh()}.
 */
public abstract class Menu implements InventoryHolder {

    /** List menus use the top five rows for entries and the last row for buttons. */
    protected static final int LIST_SIZE = 45;
    protected static final int BACK = 45;
    private static final int PREVIOUS = 46;
    private static final int NEXT = 52;

    protected final AsterKothPlugin plugin;
    protected final Player viewer;
    private final int size;
    private final Map<Integer, Consumer<InventoryClickEvent>> handlers = new HashMap<>();
    private @Nullable Inventory inventory;
    private int page;

    protected Menu(AsterKothPlugin plugin, Player viewer, int rows) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.size = rows * 9;
    }

    protected abstract Component title();

    protected abstract void build();

    /** Whether the player may still use this menu; checked on every click. */
    protected boolean mayUse() {
        return true;
    }

    /** Whether items from the player's inventory can be dropped in; see {@link #addItem}. */
    protected boolean acceptsItems() {
        return false;
    }

    protected void addItem(ItemStack item) {
    }

    /** Redraw every second, for menus with countdowns. */
    protected boolean live() {
        return false;
    }

    public final void open() {
        inventory = Bukkit.createInventory(this, size, title());
        redraw();
        viewer.openInventory(inventory);
        if (live()) {
            viewer.getScheduler().runAtFixedRate(plugin, task -> {
                if (isOpen()) {
                    redraw();
                } else {
                    task.cancel();
                }
            }, null, 20L, 20L);
        }
    }

    protected final void refresh() {
        if (isOpen()) {
            redraw();
        }
    }

    /** Change KoTH state on the global thread, then redraw. */
    protected final void runGlobal(Runnable action) {
        Tasks.global(plugin, () -> {
            action.run();
            Tasks.entity(plugin, viewer, this::refresh);
        });
    }

    private boolean isOpen() {
        return viewer.getOpenInventory().getTopInventory().getHolder(false) == this;
    }

    private void redraw() {
        handlers.clear();
        getInventory().clear();
        build();
    }

    final void click(InventoryClickEvent event) {
        Consumer<InventoryClickEvent> handler = handlers.get(event.getRawSlot());
        if (handler != null) {
            handler.accept(event);
        } else if (acceptsItems() && !event.getCursor().isEmpty()) {
            ItemStack copy = event.getCursor().clone();
            Tasks.entity(plugin, viewer, () -> addItem(copy));
        }
    }

    final Player viewer() {
        return viewer;
    }

    // ── Building blocks ──

    protected final void set(int slot, ItemStack item, @Nullable Consumer<InventoryClickEvent> onClick) {
        getInventory().setItem(slot, item);
        if (onClick != null) {
            handlers.put(slot, onClick);
        }
    }

    /** An item whose name and lore come from {@code key.name} and {@code key.lore}. */
    protected final ItemStack icon(Material material, String key, TagResolver... tags) {
        return decorate(new ItemStack(material), plugin.lang().item(key + ".name", tags),
                plugin.lang().itemList(key + ".lore", tags));
    }

    protected static ItemStack decorate(ItemStack item, Component name, List<Component> lore) {
        item.editMeta(meta -> {
            meta.displayName(name);
            meta.lore(lore);
            meta.addItemFlags(ItemFlag.values());
        });
        return item;
    }

    protected final void fill(int from, int to) {
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        pane.editMeta(meta -> meta.setHideTooltip(true));
        for (int slot = from; slot < to; slot++) {
            if (getInventory().getItem(slot) == null) {
                getInventory().setItem(slot, pane);
            }
        }
    }

    protected final void back(int slot, Runnable action) {
        set(slot, icon(Material.ARROW, "gui.back"), e -> action.run());
    }

    /** Show one page of a list in the top five rows, with page buttons when needed. */
    protected final <T> void list(List<T> entries, BiConsumer<Integer, T> draw) {
        int pages = Math.max(1, (entries.size() + LIST_SIZE - 1) / LIST_SIZE);
        page = Math.clamp(page, 0, pages - 1);
        int start = page * LIST_SIZE;
        for (int i = start; i < Math.min(entries.size(), start + LIST_SIZE); i++) {
            draw.accept(i - start, entries.get(i));
        }
        TagResolver[] tags = { Lang.tag("page", page + 1), Lang.tag("pages", pages) };
        if (page > 0) {
            set(PREVIOUS, icon(Material.SPECTRAL_ARROW, "gui.previous", tags), e -> turn(-1));
        }
        if (page < pages - 1) {
            set(NEXT, icon(Material.SPECTRAL_ARROW, "gui.next", tags), e -> turn(1));
        }
    }

    private void turn(int pages) {
        page += pages;
        refresh();
    }

    @Override
    public final @NotNull Inventory getInventory() {
        if (inventory == null) {
            throw new IllegalStateException("Menu is not open yet");
        }
        return inventory;
    }
}
