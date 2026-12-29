package io.github.n7onx.asterkoth.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.arena.region.Region;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.gui.ArenaListMenu;
import io.github.n7onx.asterkoth.gui.LeaderboardMenu;
import io.github.n7onx.asterkoth.gui.MainMenu;
import io.github.n7onx.asterkoth.hook.WorldGuardHook;
import io.github.n7onx.asterkoth.manager.ArenaManager;
import io.github.n7onx.asterkoth.manager.StatsManager;
import io.github.n7onx.asterkoth.manager.StatsManager.Period;
import io.github.n7onx.asterkoth.manager.WandManager;
import io.github.n7onx.asterkoth.reward.RewardCodec;
import io.github.n7onx.asterkoth.reward.RewardEntry;
import io.github.n7onx.asterkoth.scheduler.ScheduleEntry;
import io.github.n7onx.asterkoth.storage.PlayerStats;
import io.github.n7onx.asterkoth.util.Tasks;
import io.github.n7onx.asterkoth.util.TimeText;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.ObjIntConsumer;
import java.util.function.Predicate;
import java.util.logging.Level;

/**
 * The /akoth command (also /koth, unless another plugin has it), built with Paper's Brigadier API so players get suggestions as they type.
 */
public final class KothCommand {

    private static final String ADMIN = "asterkoth.admin";
    private static final int MAX_SECONDS = 86_400;

    private final AsterKothPlugin plugin;

    public KothCommand(AsterKothPlugin plugin) {
        this.plugin = plugin;
        var root = literal("akoth").requires(source -> source.getSender().hasPermission("asterkoth.use"));
        addPlayerCommands(root);
        addArenaCommands(root);
        root.then(settings()).then(rewards()).then(schedule()).then(leaderboard());
        var command = root.build();
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> event.registrar().register(command, "King of the Hill", List.of("koth")));
    }

    // ── Building blocks ──

    private static LiteralArgumentBuilder<CommandSourceStack> literal(String name) {
        return Commands.literal(name);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
        return literal(name).requires(source -> source.getSender().hasPermission(ADMIN));
    }

    private static <T> RequiredArgumentBuilder<CommandSourceStack, T> argument(String name, ArgumentType<T> type) {
        return Commands.argument(name, type);
    }

    /** One word, with suggestions that match what was typed so far. */
    private static RequiredArgumentBuilder<CommandSourceStack, String> word(String name,
            Function<CommandSourceStack, List<String>> suggestions) {
        return argument(name, StringArgumentType.word()).suggests((ctx, builder) -> {
            suggestions.apply(ctx.getSource()).stream()
                    .filter(s -> s.toLowerCase(Locale.ROOT).startsWith(builder.getRemainingLowerCase()))
                    .forEach(builder::suggest);
            return builder.buildFuture();
        });
    }

    private RequiredArgumentBuilder<CommandSourceStack, String> arena() {
        return word("arena", source -> arenaIds());
    }

    private static <E extends Enum<E>> RequiredArgumentBuilder<CommandSourceStack, String> choice(String name,
            Class<E> type) {
        return word(name, source -> Arrays.stream(type.getEnumConstants())
                .map(e -> e.name().toLowerCase(Locale.ROOT)).toList());
    }

    private List<String> arenaIds() {
        return List.copyOf(plugin.getArenaManager().getArenaIds());
    }

    private static Command<CommandSourceStack> run(
            Consumer<CommandContext<CommandSourceStack>> action) {
        return ctx -> {
            action.accept(ctx);
            return Command.SINGLE_SUCCESS;
        };
    }

    private Command<CommandSourceStack> asPlayer(
            BiConsumer<CommandContext<CommandSourceStack>, Player> action) {
        return run(ctx -> {
            if (sender(ctx) instanceof Player player) {
                action.accept(ctx, player);
            } else {
                plugin.lang().send(sender(ctx), "admin.players-only");
            }
        });
    }

    private Command<CommandSourceStack> onArena(
            BiConsumer<CommandContext<CommandSourceStack>, Arena> action) {
        return run(ctx -> {
            String id = text(ctx, "arena");
            Arena arena = plugin.getArenaManager().getArena(id);
            if (arena == null) {
                plugin.lang().send(sender(ctx), "admin.arena-not-found", Lang.tag("arena", id));
            } else {
                action.accept(ctx, arena);
            }
        });
    }

    /** Runs the action with the chosen constant, or tells the sender what they can choose. */
    private <E extends Enum<E>> void withChoice(CommandContext<CommandSourceStack> ctx, String name, Class<E> type,
            Consumer<E> action) {
        for (E constant : type.getEnumConstants()) {
            if (constant.name().equalsIgnoreCase(text(ctx, name))) {
                action.accept(constant);
                return;
            }
        }
        plugin.lang().send(sender(ctx), "admin.invalid-choice", Lang.tag("choices", String.join(", ",
                Arrays.stream(type.getEnumConstants()).map(e -> e.name().toLowerCase(Locale.ROOT)).toList())));
    }

    private static CommandSender sender(CommandContext<CommandSourceStack> ctx) {
        return ctx.getSource().getSender();
    }

    private static String text(CommandContext<CommandSourceStack> ctx, String name) {
        return StringArgumentType.getString(ctx, name);
    }

    // ── Player commands ──

    private void addPlayerCommands(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.executes(run(ctx -> openMenu(sender(ctx))));
        root.then(literal("menu").executes(run(ctx -> openMenu(sender(ctx)))));
        root.then(literal("help").executes(run(ctx -> help(sender(ctx)))));
        root.then(literal("stats").executes(asPlayer((ctx, player) -> {
            StatsManager stats = plugin.getStatsManager();
            plugin.lang().list("stats",
                    Lang.tag("daily", stats.wins(player.getUniqueId(), Period.DAILY)),
                    Lang.tag("weekly", stats.wins(player.getUniqueId(), Period.WEEKLY)),
                    Lang.tag("total", stats.wins(player.getUniqueId(), Period.TOTAL)))
                    .forEach(player::sendMessage);
        })));
        root.then(literal("top").executes(run(ctx -> top(sender(ctx), Period.TOTAL)))
                .then(choice("period", Period.class).executes(run(ctx -> withChoice(ctx, "period", Period.class,
                        period -> top(sender(ctx), period))))));
        root.then(literal("next").executes(run(ctx -> next(sender(ctx), null)))
                .then(arena().executes(onArena((ctx, arena) -> next(sender(ctx), arena)))));
    }

    private void openMenu(CommandSender sender) {
        if (sender instanceof Player player) {
            Tasks.entity(plugin, player, () -> new MainMenu(plugin, player).open());
        } else {
            help(sender);
        }
    }

    private void help(CommandSender sender) {
        plugin.lang().list("help.player").forEach(sender::sendMessage);
        if (sender.hasPermission(ADMIN)) {
            plugin.lang().list("help.admin").forEach(sender::sendMessage);
        }
    }

    private void top(CommandSender sender, Period period) {
        if (sender instanceof Player player) {
            Tasks.entity(plugin, player, () -> new LeaderboardMenu(plugin, player, period).open());
            return;
        }
        Lang lang = plugin.lang();
        lang.sendPlain(sender, "leaderboard.title", Lang.tag("period", lang.get("leaderboard." + period.key())));
        List<PlayerStats> top = plugin.getStatsManager().top(period, plugin.config().getInt("leaderboard.size"));
        for (int i = 0; i < top.size(); i++) {
            lang.sendPlain(sender, "leaderboard.line", Lang.tag("rank", i + 1),
                    Lang.tag("player", top.get(i).playerName()), Lang.tag("wins", top.get(i).totalWins()));
        }
        if (top.isEmpty()) {
            lang.sendPlain(sender, "leaderboard.empty");
        }
    }

    private void next(CommandSender sender, @Nullable Arena arena) {
        var next = plugin.getSchedulerManager().next(arena == null ? null : arena.id());
        if (next == null) {
            plugin.lang().send(sender, "next.none");
        } else {
            Arena starting = plugin.getArenaManager().getArena(next.entry().arenaId());
            plugin.lang().send(sender, "next.scheduled",
                    Lang.styled("arena", starting == null ? next.entry().arenaId() : starting.displayName()),
                    Lang.tag("time", TimeText.countdown(next.secondsLeft())));
        }
    }

    // ── Arenas ──

    private void addArenaCommands(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(admin("admin").executes(asPlayer((ctx, player) -> Tasks.entity(plugin, player,
                () -> new ArenaListMenu(plugin, player).open()))));
        root.then(admin("wand").executes(asPlayer((ctx, player) -> {
            player.getInventory().addItem(WandManager.createWand(plugin));
            plugin.lang().send(player, "admin.wand-given");
        })));
        root.then(admin("create").then(argument("name", StringArgumentType.word())
                .executes(asPlayer((ctx, player) -> create(player, text(ctx, "name"),
                        plugin.getWandManager().getRegion(player), "admin.selection-incomplete")))
                .then(literal("worldguard").then(word("region",
                        source -> WorldGuardHook.regionNames(source.getLocation().getWorld()))
                        .executes(asPlayer((ctx, player) -> {
                            if (!WorldGuardHook.isAvailable()) {
                                plugin.lang().send(player, "admin.worldguard-missing");
                                return;
                            }
                            create(player, text(ctx, "name"), copyRegion(player.getWorld(), text(ctx, "region")),
                                    "admin.worldguard-no-region");
                        }))))));
        root.then(admin("delete").then(arena().executes(onArena((ctx, arena) -> Tasks.global(plugin, () -> {
            plugin.getCaptureManager().stopArena(arena);
            plugin.getArenaManager().removeArena(arena.id());
            plugin.lang().send(sender(ctx), "admin.arena-deleted", Lang.tag("arena", arena.id()));
        })))));
        root.then(control("start", plugin.getCaptureManager()::startArena, "admin.already-running"));
        root.then(control("stop", plugin.getCaptureManager()::stopArena, "admin.not-running"));
        root.then(control("pause", plugin.getCaptureManager()::pauseArena, "admin.not-running"));
        root.then(control("resume", plugin.getCaptureManager()::resumeArena, "admin.not-paused"));

        root.then(admin("list").executes(run(ctx -> {
            var arenas = plugin.getArenaManager().getArenas();
            Lang lang = plugin.lang();
            lang.send(sender(ctx), "admin.list-title", Lang.tag("count", arenas.size()));
            for (Arena arena : arenas) {
                lang.sendPlain(sender(ctx), "admin.list-line", Lang.tag("id", arena.id()),
                        Lang.tag("state", lang.get("gui.state." + arena.state().name().toLowerCase(Locale.ROOT))),
                        Lang.tag("mode", lang.get("gui.mode." + arena.captureMode().name().toLowerCase(Locale.ROOT))));
            }
        })));
        root.then(admin("reload").executes(run(ctx -> Tasks.global(plugin, () -> plugin.lang().send(sender(ctx),
                plugin.reload() ? "admin.reloaded" : "admin.reload-failed")))));
        root.then(admin("webhook").then(literal("test")
                .executes(run(ctx -> ArenaListMenu.testWebhook(plugin, sender(ctx))))));
    }

    private LiteralArgumentBuilder<CommandSourceStack> control(String name, Predicate<Arena> action,
            String refusedKey) {
        return admin(name).then(arena().executes(onArena((ctx, arena) -> Tasks.global(plugin,
                () -> plugin.lang().send(sender(ctx), action.test(arena) ? "admin.done-" + name : refusedKey,
                        Lang.tag("arena", arena.id()))))));
    }

    private @Nullable Region copyRegion(World world, String name) {
        try {
            return WorldGuardHook.copyRegion(world, name);
        } catch (ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Could not read WorldGuard region " + name, e);
            return null;
        }
    }

    private void create(Player player, String name, @Nullable Region region, String noRegionKey) {
        String id = name.toLowerCase(Locale.ROOT);
        if (!ArenaManager.isValidId(id)) {
            plugin.lang().send(player, "admin.invalid-name");
        } else if (plugin.getArenaManager().arenaExists(id)) {
            plugin.lang().send(player, "admin.arena-exists", Lang.tag("arena", id));
        } else if (region == null) {
            plugin.lang().send(player, noRegionKey);
        } else {
            plugin.getArenaManager().create(id, region);
            plugin.getWandManager().clearSelection(player);
            plugin.lang().send(player, "admin.arena-created", Lang.tag("arena", id));
        }
    }

    // ── Arena settings ──

    private LiteralArgumentBuilder<CommandSourceStack> settings() {
        var set = admin("set");
        set.then(literal("mode").then(arena().then(choice("mode", Arena.CaptureMode.class)
                .executes(onArena((ctx, arena) -> withChoice(ctx, "mode", Arena.CaptureMode.class, mode -> {
                    arena.setCaptureMode(mode);
                    changed(ctx, arena, "mode", mode.name().toLowerCase(Locale.ROOT));
                }))))));
        set.then(number("time", 1, MAX_SECONDS, Arena::setCaptureTime));
        set.then(number("score", 1, 1_000_000, Arena::setMaxScore));
        set.then(number("grace", 0, MAX_SECONDS, Arena::setGracePeriod));
        set.then(number("duration", 0, MAX_SECONDS, Arena::setMaxDuration));
        set.then(literal("name").then(arena().then(argument("text", StringArgumentType.greedyString())
                .executes(onArena((ctx, arena) -> {
                    arena.setDisplayName(text(ctx, "text"));
                    changed(ctx, arena, "name", arena.displayName());
                })))));
        set.then(literal("region").then(arena().executes(onArena((ctx, arena) -> {
            Region region = sender(ctx) instanceof Player player ? plugin.getWandManager().getRegion(player) : null;
            if (region == null) {
                plugin.lang().send(sender(ctx), "admin.selection-incomplete");
                return;
            }
            arena.setRegion(region);
            plugin.getArenaManager().save(arena);
            plugin.getWandManager().clearSelection((Player) sender(ctx));
            plugin.lang().send(sender(ctx), "admin.region-updated", Lang.tag("arena", arena.id()));
        }))));
        set.then(literal("hologram").then(arena()
                .executes(onArena((ctx, arena) -> {
                    if (sender(ctx) instanceof Player player) {
                        moveHologram(player, arena, player.getLocation().add(0, 1.5, 0));
                    } else {
                        plugin.lang().send(sender(ctx), "admin.players-only");
                    }
                }))
                .then(literal("reset").executes(onArena((ctx, arena) -> moveHologram(sender(ctx), arena, null))))
                .then(argument("x", DoubleArgumentType.doubleArg())
                        .then(argument("y", DoubleArgumentType.doubleArg())
                                .then(argument("z", DoubleArgumentType.doubleArg())
                                        .executes(onArena((ctx, arena) -> moveHologram(sender(ctx), arena,
                                                new Location(arena.region().getWorld(),
                                                        DoubleArgumentType.getDouble(ctx, "x"),
                                                        DoubleArgumentType.getDouble(ctx, "y"),
                                                        DoubleArgumentType.getDouble(ctx, "z"))))))))));
        return set;
    }

    private LiteralArgumentBuilder<CommandSourceStack> number(String name, int min, int max,
            ObjIntConsumer<Arena> setter) {
        return literal(name).then(arena().then(argument("value", IntegerArgumentType.integer(min, max))
                .executes(onArena((ctx, arena) -> {
                    int value = IntegerArgumentType.getInteger(ctx, "value");
                    setter.accept(arena, value);
                    changed(ctx, arena, name, value);
                }))));
    }

    private void changed(CommandContext<CommandSourceStack> ctx, Arena arena, String property, Object value) {
        plugin.getArenaManager().save(arena);
        plugin.lang().send(sender(ctx), "admin.setting-changed", Lang.tag("arena", arena.id()),
                Lang.tag("property", property), Lang.tag("value", value));
    }

    private void moveHologram(CommandSender sender, Arena arena, @Nullable Location location) {
        if (location != null && !location.getWorld().equals(arena.region().getWorld())) {
            plugin.lang().send(sender, "admin.wrong-world");
            return;
        }
        arena.setHologramLocation(location);
        plugin.getArenaManager().save(arena);
        plugin.lang().send(sender, location == null ? "admin.hologram-reset" : "admin.hologram-moved");
    }

    // ── Rewards ──

    private LiteralArgumentBuilder<CommandSourceStack> rewards() {
        return admin("reward")
                .then(literal("add").then(arena().then(argument("reward", StringArgumentType.greedyString())
                        .executes(onArena((ctx, arena) -> {
                            RewardEntry reward = RewardCodec.parse(text(ctx, "reward"));
                            if (reward == null) {
                                plugin.lang().send(sender(ctx), "reward.invalid");
                                return;
                            }
                            arena.rewards().add(reward);
                            plugin.getArenaManager().save(arena);
                            plugin.lang().send(sender(ctx), "reward.added", describe(reward));
                        })))))
                .then(literal("remove").then(arena().then(argument("number", IntegerArgumentType.integer(1))
                        .executes(onArena((ctx, arena) -> {
                            int index = IntegerArgumentType.getInteger(ctx, "number") - 1;
                            if (index >= arena.rewards().size()) {
                                plugin.lang().send(sender(ctx), "reward.unknown-number");
                                return;
                            }
                            RewardEntry removed = arena.rewards().remove(index);
                            plugin.getArenaManager().save(arena);
                            plugin.lang().send(sender(ctx), "reward.removed", describe(removed));
                        })))))
                .then(literal("clear").then(arena().executes(onArena((ctx, arena) -> {
                    arena.rewards().clear();
                    plugin.getArenaManager().save(arena);
                    plugin.lang().send(sender(ctx), "reward.cleared", Lang.tag("arena", arena.id()));
                }))))
                .then(literal("list").then(arena().executes(onArena((ctx, arena) -> {
                    plugin.lang().send(sender(ctx), "reward.list-title", Lang.tag("arena", arena.id()),
                            Lang.tag("count", arena.rewards().size()));
                    int number = 1;
                    for (RewardEntry reward : arena.rewards()) {
                        plugin.lang().sendPlain(sender(ctx), "reward.list-line", Lang.tag("number", number++),
                                describe(reward));
                    }
                }))));
    }

    private static TagResolver describe(RewardEntry entry) {
        return TagResolver.resolver(Lang.tag("reward", entry.reward().describe()),
                Lang.tag("chance", entry.chanceText()));
    }

    // ── Schedule ──

    private LiteralArgumentBuilder<CommandSourceStack> schedule() {
        List<String> days = new ArrayList<>(List.of("daily"));
        for (DayOfWeek day : DayOfWeek.values()) {
            days.add(day.name().toLowerCase(Locale.ROOT));
        }
        var arena = word("arena", source -> {
            List<String> ids = new ArrayList<>(arenaIds());
            ids.add(ScheduleEntry.RANDOM);
            return ids;
        });
        return admin("schedule")
                // The time comes last so that it can contain a colon without needing quotes.
                .then(literal("add").then(word("day", source -> days).then(arena.then(
                        argument("time", StringArgumentType.greedyString()).suggests((ctx, builder) -> {
                            List.of("12:00", "18:00", "20:30").forEach(builder::suggest);
                            return builder.buildFuture();
                        }).executes(run(this::addSchedule))))))
                .then(literal("remove").then(argument("number", IntegerArgumentType.integer(1)).executes(run(
                        ctx -> plugin.lang().send(sender(ctx), plugin.getSchedulerManager()
                                .remove(IntegerArgumentType.getInteger(ctx, "number") - 1)
                                        ? "schedule.removed" : "schedule.unknown-number")))))
                .then(literal("list").executes(run(ctx -> {
                    List<ScheduleEntry> entries = plugin.getSchedulerManager().getEntries();
                    plugin.lang().send(sender(ctx), "schedule.list-title", Lang.tag("count", entries.size()),
                            Lang.tag("timezone", plugin.timezone().getId()));
                    for (int i = 0; i < entries.size(); i++) {
                        plugin.lang().sendPlain(sender(ctx), "schedule.list-line", Lang.tag("number", i + 1),
                                scheduleTags(entries.get(i)));
                    }
                })));
    }

    private void addSchedule(CommandContext<CommandSourceStack> ctx) {
        ScheduleEntry entry;
        try {
            entry = ScheduleEntry.parse(text(ctx, "day") + ":" + text(ctx, "time") + ":" + text(ctx, "arena"));
        } catch (RuntimeException e) {
            plugin.lang().send(sender(ctx), "schedule.invalid");
            return;
        }
        if (!entry.isRandom() && plugin.getArenaManager().getArena(entry.arenaId()) == null) {
            plugin.lang().send(sender(ctx), "admin.arena-not-found", Lang.tag("arena", entry.arenaId()));
            return;
        }
        plugin.getSchedulerManager().add(entry);
        plugin.lang().send(sender(ctx), "schedule.added", scheduleTags(entry));
    }

    private TagResolver scheduleTags(ScheduleEntry entry) {
        return TagResolver.resolver(
                Lang.tag("day", plugin.lang().get("day." + entry.dayName().toLowerCase(Locale.ROOT))),
                Lang.tag("clock", entry.timeText()), Lang.tag("arena", entry.arenaId()));
    }

    // ── Leaderboard holograms ──

    private LiteralArgumentBuilder<CommandSourceStack> leaderboard() {
        return admin("leaderboard")
                .then(literal("place").then(choice("period", Period.class).executes(asPlayer(
                        (ctx, player) -> withChoice(ctx, "period", Period.class, period -> {
                            plugin.getLeaderboardHolograms().place(period, player.getLocation().add(0, 1.5, 0));
                            plugin.lang().send(player, "leaderboard.placed");
                        })))))
                .then(literal("remove").then(choice("period", Period.class).executes(run(
                        ctx -> withChoice(ctx, "period", Period.class, period -> plugin.lang().send(sender(ctx),
                                plugin.getLeaderboardHolograms().remove(period)
                                        ? "leaderboard.removed" : "leaderboard.not-placed"))))));
    }
}
