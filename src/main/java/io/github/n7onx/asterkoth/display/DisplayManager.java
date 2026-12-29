package io.github.n7onx.asterkoth.display;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.capture.CaptureSession;
import io.github.n7onx.asterkoth.config.Lang;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages visual feedback for KoTH events: BossBar, ActionBar, titles, sounds, particles,
 * scoreboard and the arena hologram.
 */
public final class DisplayManager {

    private final AsterKothPlugin plugin;
    private final Map<String, BossBar> bossBars = new ConcurrentHashMap<>();
    private final ScoreboardManager scoreboardManager;

    public DisplayManager(AsterKothPlugin plugin) {
        this.plugin = plugin;
        this.scoreboardManager = new ScoreboardManager(plugin);
    }

    public ScoreboardManager getScoreboardManager() {
        return scoreboardManager;
    }

    private boolean enabled(String option) {
        return plugin.config().getBoolean("display." + option);
    }

    // ── Lifecycle ──

    public void start(Arena arena, CaptureSession session) {
        if (enabled("boss-bar")) {
            BossBar bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
            bossBars.put(arena.id(), bar);
            Bukkit.getOnlinePlayers().forEach(p -> p.showBossBar(bar));
        }
        update(arena, session);
        scoreboardManager.updateAll();
        showTitle(Bukkit.getServer(), "title.start", arena, 2000);
        broadcast("event.start", arena, null);
    }

    /** Redraw everything that shows this arena's progress. */
    public void update(Arena arena, CaptureSession session) {
        updateBossBar(arena, session);
        updateHologram(arena);
        plugin.getZoneEffects().drawBorder(arena, session);
        if (enabled("center-particles")) {
            Location center = arena.region().getCenter().add(0, 2, 0);
            center.getWorld().spawnParticle(Particle.END_ROD, center, 5, 1.5, 1.5, 1.5, 0.02);
        }
    }

    public void end(Arena arena) {
        BossBar bar = bossBars.remove(arena.id());
        if (bar != null) {
            Bukkit.getOnlinePlayers().forEach(p -> p.hideBossBar(bar));
        }
        plugin.getHolograms().remove(hologramName(arena));
        scoreboardManager.updateAll();
    }

    public void onJoin(Player player) {
        bossBars.values().forEach(player::showBossBar);
        scoreboardManager.update(player);
    }

    // ── BossBar and hologram ──

    private void updateBossBar(Arena arena, CaptureSession session) {
        BossBar bar = bossBars.get(arena.id());
        if (bar == null) {
            return;
        }
        String state = session.isContested() ? "contested" : session.capturer() != null ? "capturing" : "idle";
        bar.name(plugin.lang().get("boss-bar." + state, tags(arena, null)));
        bar.color(switch (state) {
            case "contested" -> BossBar.Color.RED;
            case "capturing" -> BossBar.Color.GREEN;
            default -> BossBar.Color.YELLOW;
        });
        bar.progress(plugin.getCaptureManager().progressFraction(arena, session));
    }

    /** Also used right after an admin moves the hologram. */
    public void updateHologram(Arena arena) {
        if (!enabled("hologram") || arena.state() == Arena.ArenaState.IDLE) {
            return;
        }
        Location at = arena.hologramLocation();
        if (at == null) {
            at = arena.region().getCenter().add(0, plugin.config().getDouble("display.hologram-y-offset"), 0);
        }
        plugin.getHolograms().show(hologramName(arena), at, plugin.lang().list("hologram", tags(arena, null)));
    }

    private static String hologramName(Arena arena) {
        return "arena:" + arena.id();
    }

    // ── Per-player feedback ──

    /** Everyone on the hill sees the count; the capturer also hears it. */
    public void showCapturing(Player viewer, Player capturer, Arena arena, CaptureSession session) {
        if (enabled("action-bar")) {
            viewer.sendActionBar(plugin.lang().get(viewer.equals(capturer) ? "action-bar.capturing"
                    : "action-bar.teammate", tags(arena, capturer)));
        }
        if (viewer.equals(capturer)) {
            play(viewer, "block.note_block.hat", 0.3f, 1.2f);
        }
    }

    public void showContested(Player player, Arena arena) {
        showTitle(player, "title.contested", arena, 1000);
        play(player, "block.note_block.bass", 1f, 0.8f);
    }

    public void showWinTitle(Player player, Arena arena) {
        showTitle(player, "title.win", arena, 3000);
    }

    private void showTitle(net.kyori.adventure.audience.Audience audience, String key, Arena arena, int stayMillis) {
        if (enabled("titles")) {
            audience.showTitle(Title.title(
                    plugin.lang().get(key + ".title", tags(arena, null)),
                    plugin.lang().get(key + ".subtitle", tags(arena, null)),
                    Title.Times.times(Duration.ofMillis(250), Duration.ofMillis(stayMillis), Duration.ofMillis(400))));
        }
    }

    public void playCaptureStartSound(Player player) {
        play(player, "block.note_block.pling", 1f, 1.5f);
    }

    public void playWinSound() {
        Bukkit.getOnlinePlayers().forEach(p -> play(p, "ui.toast.challenge_complete", 1f, 1f));
    }

    private void play(Player player, String sound, float volume, float pitch) {
        if (enabled("sounds")) {
            player.playSound(Sound.sound(Key.key(sound), Sound.Source.MASTER, volume, pitch));
        }
    }

    public void broadcast(String key, Arena arena, @Nullable Player player) {
        plugin.lang().send(Bukkit.getServer(), key, tags(arena, player));
    }

    // ── Placeholders ──

    /** {@code <arena> <player> <team> <capturer> <time>}; the player defaults to whoever is capturing. */
    public TagResolver tags(Arena arena, @Nullable Player player) {
        Lang lang = plugin.lang();
        Player capturer = plugin.getCaptureManager().capturer(arena);
        Player shown = player != null ? player : capturer;
        String team = shown == null ? null : plugin.getTeamManager().getTeamName(shown);
        CaptureSession session = plugin.getCaptureManager().getSession(arena.id());

        Component status;
        if (session != null && session.isContested()) {
            status = lang.get("status.contested");
        } else if (capturer == null) {
            status = lang.get("status.nobody");
        } else {
            String capturerTeam = plugin.getTeamManager().getTeamName(capturer);
            status = Component.text(capturerTeam == null || capturerTeam.isEmpty() ? capturer.getName()
                    : capturer.getName() + " [" + capturerTeam + "]");
        }
        return TagResolver.resolver(
                Lang.styled("arena", arena.displayName()),
                shown == null ? Lang.tag("player", lang.get("status.nobody")) : Lang.tag("player", shown.getName()),
                Lang.tag("team", team == null ? "" : team),
                Lang.tag("capturer", status),
                Lang.tag("time", plugin.getCaptureManager().progressText(arena)));
    }
}
