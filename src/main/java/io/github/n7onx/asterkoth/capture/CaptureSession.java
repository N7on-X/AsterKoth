package io.github.n7onx.asterkoth.capture;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;

/**
 * The running count for one KOTH. Holds the rules for who is capturing and when their count
 * resets, with no server access, so the rules can be unit tested.
 */
public final class CaptureSession {

    public enum State {
        /** Nobody is capturing. */
        IDLE,
        /** A player is inside and nobody holds the count yet; call {@link #begin}. */
        READY,
        /** The capturer is inside unopposed and gained a second. */
        CAPTURING,
        /** Enemies are inside together; the count is paused. */
        CONTESTED,
        /** The capturer is outside but still within the grace period. */
        GRACE
    }

    /**
     * @param lost      player whose count was reset this second, if any
     * @param candidate player who should start capturing, only for {@link State#READY}
     */
    public record Tick(State state, @Nullable UUID lost, @Nullable UUID candidate) {
    }

    private volatile @Nullable UUID capturer;
    /** Set the moment the capturer steps out, so leaving and returning between ticks still counts. */
    private volatile boolean capturerLeft;
    private volatile int elapsedSeconds;
    private volatile int runningSeconds;
    private volatile boolean contested;
    private int graceTimer;
    private final Map<String, Integer> scores = new HashMap<>();

    /**
     * Advance by one second.
     *
     * @param onHill      players inside, in a stable order
     * @param sameTeam    whether two players are teammates
     * @param contest     whether enemies pause the count
     * @param sharedTimer whether a teammate inside takes over when the capturer leaves
     * @param gracePeriod seconds the capturer may be outside before losing the count
     */
    public Tick tick(List<UUID> onHill, BiPredicate<UUID, UUID> sameTeam,
            boolean contest, boolean sharedTimer, int gracePeriod) {
        runningSeconds++;
        UUID lost = null;

        UUID current = capturer;
        if (current != null) {
            boolean present = onHill.contains(current) && !(capturerLeft && gracePeriod <= 0);
            if (present) {
                graceTimer = 0;
            } else {
                UUID heir = sharedTimer
                        ? onHill.stream().filter(p -> sameTeam.test(current, p)).findFirst().orElse(null)
                        : null;
                if (heir != null) {
                    capturer = heir;
                    graceTimer = 0;
                } else if (!onHill.isEmpty() || ++graceTimer >= gracePeriod) {
                    lost = current;
                    clearCapturer();
                }
            }
        }
        capturerLeft = false;

        if (onHill.isEmpty()) {
            contested = false;
            return new Tick(capturer == null ? State.IDLE : State.GRACE, lost, null);
        }

        UUID first = onHill.getFirst();
        contested = contest && onHill.stream().skip(1).anyMatch(p -> !sameTeam.test(first, p));
        if (contested) {
            return new Tick(State.CONTESTED, lost, null);
        }
        if (capturer == null) {
            return new Tick(State.READY, lost, first);
        }
        elapsedSeconds++;
        return new Tick(State.CAPTURING, lost, null);
    }

    /** Start a fresh count for this player, crediting the current second. */
    public void begin(UUID player) {
        clearCapturer();
        capturer = player;
        elapsedSeconds = 1;
    }

    /** Tell the session that a player just left the region. */
    public void playerLeft(UUID player) {
        if (player.equals(capturer)) {
            capturerLeft = true;
        }
    }

    private void clearCapturer() {
        capturer = null;
        elapsedSeconds = 0;
        graceTimer = 0;
    }

    public @Nullable UUID capturer() {
        return capturer;
    }

    /** Seconds the current capturer has held the hill. */
    public int elapsedSeconds() {
        return elapsedSeconds;
    }

    /** Seconds since the KOTH started, not counting pauses. */
    public int runningSeconds() {
        return runningSeconds;
    }

    public boolean isContested() {
        return contested;
    }

    public synchronized int addScore(String identifier, int points) {
        return scores.merge(identifier, points, Integer::sum);
    }

    public synchronized int score(String identifier) {
        return scores.getOrDefault(identifier, 0);
    }
}
