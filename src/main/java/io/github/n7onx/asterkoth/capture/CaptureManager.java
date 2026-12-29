package io.github.n7onx.asterkoth.capture;

import io.github.n7onx.asterkoth.AsterKothPlugin;
import io.github.n7onx.asterkoth.api.event.KothCaptureStartEvent;
import io.github.n7onx.asterkoth.api.event.KothCaptureStopEvent;
import io.github.n7onx.asterkoth.api.event.KothStartEvent;
import io.github.n7onx.asterkoth.api.event.KothStopEvent;
import io.github.n7onx.asterkoth.api.event.KothWinEvent;
import io.github.n7onx.asterkoth.arena.Arena;
import io.github.n7onx.asterkoth.arena.Arena.ArenaState;
import io.github.n7onx.asterkoth.arena.Arena.CommandTrigger;
import io.github.n7onx.asterkoth.config.Lang;
import io.github.n7onx.asterkoth.util.TimeText;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runs live KoTHs: once a second it feeds who is on each hill into its {@link CaptureSession}
 * and reacts to the result. Everything that changes state runs on the global region thread.
 */
public final class CaptureManager {

    private final AsterKothPlugin plugin;
    private final Map<String, CaptureSession> sessions = new ConcurrentHashMap<>();
    private @Nullable ScheduledTask tickTask;
    private int gameTicks;

    public CaptureManager(AsterKothPlugin plugin) {
        this.plugin = plugin;
    }

    public @Nullable CaptureSession getSession(String arenaId) {
        return sessions.get(arenaId);
    }

    /**
     * Check if a player is currently capturing any hill.
     */
    public boolean isCapturing(Player player) {
        return sessions.values().stream().anyMatch(s -> player.getUniqueId().equals(s.capturer()));
    }

    /**
     * Get all living, non-spectating players currently inside an arena's region.
     */
    public List<Player> getPlayersOnHill(Arena arena) {
        List<Player> players = new ArrayList<>();
        for (Player player : arena.region().getWorld().getPlayers()) {
            if (!player.isDead() && player.getGameMode() != GameMode.SPECTATOR
                    && arena.region().contains(player.getLocation())) {
                players.add(player);
            }
        }
        return players;
    }

    /** Called on every movement: notices a capturer stepping out between two ticks. */
    public void onMove(Player player, Location to) {
        if (sessions.isEmpty()) {
            return;
        }
        sessions.forEach((id, session) -> {
            if (player.getUniqueId().equals(session.capturer())) {
                Arena arena = plugin.getArenaManager().getArena(id);
                if (arena != null && !arena.region().contains(to)) {
                    session.playerLeft(player.getUniqueId());
                }
            }
        });
    }

    /** Called when a player dies or disconnects. */
    public void onGone(Player player) {
        sessions.values().forEach(s -> s.playerLeft(player.getUniqueId()));
    }

    private void everyGameTick() {
        // Folia does not fire an event for every teleport, so events alone could miss a short exit.
        for (CaptureSession session : sessions.values()) {
            Player capturer = session.capturer() == null ? null : Bukkit.getPlayer(session.capturer());
            if (capturer != null) {
                onMove(capturer, capturer.getLocation());
            }
        }
        if (++gameTicks % 20 == 0) {
            tick();
        }
    }

    private void tick() {
        for (Arena arena : plugin.getArenaManager().getActiveArenas()) {
            CaptureSession session = sessions.get(arena.id());
            if (session != null) {
                tickArena(arena, session);
            }
        }
        plugin.getDisplayManager().getScoreboardManager().updateAll();
    }

    private void tickArena(Arena arena, CaptureSession session) {
        List<Player> onHill = getPlayersOnHill(arena);
        boolean wasContested = session.isContested();
        UUID before = session.capturer();

        CaptureSession.Tick tick = session.tick(
                onHill.stream().map(Player::getUniqueId).toList(),
                (a, b) -> plugin.getTeamManager().isSameTeam(Bukkit.getPlayer(a), Bukkit.getPlayer(b)),
                plugin.config().getBoolean("capture.contest-enabled"),
                plugin.config().getBoolean("capture.team-shared-timer"),
                arena.gracePeriod());

        if (tick.lost() != null) {
            onCaptureLost(arena, tick.lost(), onHill.isEmpty() && arena.gracePeriod() > 0
                    ? KothCaptureStopEvent.Reason.GRACE_EXPIRED : KothCaptureStopEvent.Reason.LEFT_HILL);
        }

        CaptureSession.State state = tick.state();
        if (state == CaptureSession.State.READY) {
            Player player = Bukkit.getPlayer(tick.candidate());
            if (player != null && new KothCaptureStartEvent(arena, player).callEvent()) {
                session.begin(player.getUniqueId());
                plugin.getDisplayManager().playCaptureStartSound(player);
                plugin.getDisplayManager().broadcast("event.capture-start", arena, player);
                plugin.runCommands(arena, CommandTrigger.CAPTURE, player);
                state = CaptureSession.State.CAPTURING;
            }
        } else if (state == CaptureSession.State.CONTESTED) {
            onContested(arena, session, onHill, before, !wasContested);
        }

        if (state == CaptureSession.State.CAPTURING && creditCapturer(arena, session, onHill)) {
            return;
        }
        if (arena.maxDuration() > 0 && session.runningSeconds() >= arena.maxDuration()) {
            finish(arena, KothStopEvent.Reason.EXPIRED);
            return;
        }
        plugin.getDisplayManager().update(arena, session);
    }

    private void onCaptureLost(Arena arena, UUID lost, KothCaptureStopEvent.Reason reason) {
        Player player = Bukkit.getPlayer(lost);
        if (player != null) {
            new KothCaptureStopEvent(arena, player, reason).callEvent();
            plugin.lang().send(player, "event.capture-lost", Lang.styled("arena", arena.displayName()));
        }
    }

    private void onContested(Arena arena, CaptureSession session, List<Player> onHill,
            @Nullable UUID capturer, boolean justStarted) {
        if (justStarted) {
            plugin.getDisplayManager().broadcast("event.contested", arena, null);
            Player player = capturer == null ? null : Bukkit.getPlayer(capturer);
            if (player != null && capturer.equals(session.capturer())) {
                new KothCaptureStopEvent(arena, player, KothCaptureStopEvent.Reason.CONTESTED).callEvent();
            }
        }
        if (justStarted || session.runningSeconds() % 3 == 0) {
            for (Player player : onHill) {
                plugin.getDisplayManager().showContested(player, arena);
            }
        }
    }

    /** @return true if this second won the KoTH */
    private boolean creditCapturer(Arena arena, CaptureSession session, List<Player> onHill) {
        Player capturer = Bukkit.getPlayer(session.capturer());
        if (capturer == null) {
            return false;
        }
        boolean won = switch (arena.captureMode()) {
            case CAPTURE -> session.elapsedSeconds() >= arena.captureTime();
            case SCORE -> session.addScore(scoreIdentifier(capturer), 1) >= arena.maxScore();
        };
        for (Player player : onHill) {
            plugin.getDisplayManager().showCapturing(player, capturer, arena, session);
        }
        plugin.getZoneEffects().applyToCapturer(capturer);
        if (won) {
            handleWin(arena, session, capturer);
        }
        return won;
    }

    private void handleWin(Arena arena, CaptureSession session, Player winner) {
        int seconds = session.elapsedSeconds();
        String team = plugin.getTeamManager().getTeamName(winner);
        new KothWinEvent(arena, winner, seconds).callEvent();
        plugin.getDisplayManager().broadcast("event.win", arena, winner);
        plugin.getDisplayManager().playWinSound();
        plugin.discord().winner(arena, winner, team, seconds);
        plugin.runCommands(arena, CommandTrigger.WIN, winner);

        List<Player> winners = new ArrayList<>(List.of(winner));
        if (team != null && "TEAM".equalsIgnoreCase(plugin.config().getString("capture.reward-target"))) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!online.equals(winner) && plugin.getTeamManager().isSameTeam(winner, online)) {
                    winners.add(online);
                }
            }
        }
        for (Player player : winners) {
            plugin.getRewardManager().grantRewards(player, arena);
            plugin.getStatsManager().recordWin(player.getUniqueId(), player.getName(), arena.id());
            plugin.getDisplayManager().showWinTitle(player, arena);
        }
        finish(arena, KothStopEvent.Reason.WON);
    }

    /**
     * Start a KoTH.
     *
     * @return false if it was already running or another plugin cancelled it
     */
    public boolean startArena(Arena arena) {
        if (arena.state() != ArenaState.IDLE || !new KothStartEvent(arena).callEvent()) {
            return false;
        }
        CaptureSession session = new CaptureSession();
        sessions.put(arena.id(), session);
        arena.setState(ArenaState.ACTIVE);
        plugin.getDisplayManager().start(arena, session);
        plugin.discord().started(arena);
        plugin.runCommands(arena, CommandTrigger.START, null);
        if (tickTask == null) {
            gameTicks = 0;
            tickTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, t -> everyGameTick(), 1L, 1L);
        }
        return true;
    }

    /**
     * Stop a KoTH without a winner.
     *
     * @return false if it was not running
     */
    public boolean stopArena(Arena arena) {
        if (arena.state() == ArenaState.IDLE) {
            return false;
        }
        finish(arena, KothStopEvent.Reason.STOPPED);
        return true;
    }

    private void finish(Arena arena, KothStopEvent.Reason reason) {
        CaptureSession session = sessions.remove(arena.id());
        arena.setState(ArenaState.IDLE);
        Player capturer = session == null || session.capturer() == null ? null : Bukkit.getPlayer(session.capturer());
        if (capturer != null) {
            new KothCaptureStopEvent(arena, capturer, KothCaptureStopEvent.Reason.EVENT_STOPPED).callEvent();
        }
        plugin.getDisplayManager().end(arena);
        new KothStopEvent(arena, reason).callEvent();
        if (reason != KothStopEvent.Reason.WON) {
            String key = reason == KothStopEvent.Reason.EXPIRED ? "event.expired" : "event.stop";
            plugin.getDisplayManager().broadcast(key, arena, null);
            plugin.discord().ended(arena, reason);
        }
        plugin.runCommands(arena, CommandTrigger.END, null);
        if (sessions.isEmpty()) {
            stopTickLoop();
        }
    }

    public boolean pauseArena(Arena arena) {
        if (arena.state() != ArenaState.ACTIVE) {
            return false;
        }
        arena.setState(ArenaState.PAUSED);
        plugin.getDisplayManager().broadcast("event.paused", arena, null);
        return true;
    }

    public boolean resumeArena(Arena arena) {
        if (arena.state() != ArenaState.PAUSED) {
            return false;
        }
        arena.setState(ArenaState.ACTIVE);
        plugin.getDisplayManager().broadcast("event.resumed", arena, null);
        return true;
    }

    /** End every KoTH quietly, for reloads and server shutdown. */
    public void shutdown() {
        stopTickLoop();
        for (Arena arena : plugin.getArenaManager().getLiveArenas()) {
            arena.setState(ArenaState.IDLE);
            plugin.getDisplayManager().end(arena);
        }
        sessions.clear();
    }

    private void stopTickLoop() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
    }

    /** Teams share a score; players without one score alone. */
    private String scoreIdentifier(Player player) {
        String team = plugin.getTeamManager().getTeamName(player);
        return team != null ? "TEAM:" + team : player.getUniqueId().toString();
    }

    // ── Values for displays and placeholders ──

    /** The capturing player's name, or null. */
    public @Nullable Player capturer(Arena arena) {
        CaptureSession session = sessions.get(arena.id());
        UUID uuid = session == null ? null : session.capturer();
        return uuid == null ? null : Bukkit.getPlayer(uuid);
    }

    /** Seconds left in CAPTURE mode, or points left in SCORE mode. */
    public int remaining(Arena arena) {
        CaptureSession session = sessions.get(arena.id());
        return Math.max(0, target(arena) - (session == null ? 0 : progress(arena, session)));
    }

    /** From 0 to 1. */
    public float progressFraction(Arena arena, CaptureSession session) {
        return Math.clamp((float) progress(arena, session) / target(arena), 0f, 1f);
    }

    /** "1:15" remaining in CAPTURE mode, "20/300" in SCORE mode. */
    public String progressText(Arena arena) {
        return arena.captureMode() == Arena.CaptureMode.CAPTURE ? TimeText.clock(remaining(arena))
                : target(arena) - remaining(arena) + "/" + target(arena);
    }

    private static int target(Arena arena) {
        return arena.captureMode() == Arena.CaptureMode.CAPTURE ? arena.captureTime() : arena.maxScore();
    }

    private int progress(Arena arena, CaptureSession session) {
        if (arena.captureMode() == Arena.CaptureMode.CAPTURE) {
            return session.elapsedSeconds();
        }
        Player capturer = capturer(arena);
        return capturer == null ? 0 : session.score(scoreIdentifier(capturer));
    }
}
