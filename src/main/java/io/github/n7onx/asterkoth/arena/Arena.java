package io.github.n7onx.asterkoth.arena;

import io.github.n7onx.asterkoth.arena.region.Region;
import io.github.n7onx.asterkoth.reward.RewardEntry;
import org.bukkit.Location;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Represents a King of the Hill arena with all its configuration and state.
 */
public final class Arena {

    private final String id;
    private String displayName;
    private Region region;
    private int captureTime;
    private CaptureMode captureMode;
    private volatile ArenaState state;
    private List<RewardEntry> rewards;
    private int gracePeriod;
    private int maxScore;
    private int maxDuration;
    private Location hologramLocation;
    private final Map<CommandTrigger, List<String>> commands = new EnumMap<>(CommandTrigger.class);

    public Arena(String id, String displayName, Region region, int captureTime,
            CaptureMode captureMode, int gracePeriod, int maxScore) {
        this.id = id;
        this.displayName = displayName;
        this.region = region;
        this.captureTime = captureTime;
        this.captureMode = captureMode;
        this.state = ArenaState.IDLE;
        this.rewards = new CopyOnWriteArrayList<>();
        this.gracePeriod = gracePeriod;
        this.maxScore = maxScore;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public Region region() {
        return region;
    }

    public void setRegion(Region region) {
        this.region = region;
    }

    public int captureTime() {
        return captureTime;
    }

    public void setCaptureTime(int captureTime) {
        this.captureTime = captureTime;
    }

    public CaptureMode captureMode() {
        return captureMode;
    }

    public void setCaptureMode(CaptureMode captureMode) {
        this.captureMode = captureMode;
    }

    public ArenaState state() {
        return state;
    }

    public void setState(ArenaState state) {
        this.state = state;
    }

    public List<RewardEntry> rewards() {
        return rewards;
    }

    public void setRewards(List<RewardEntry> rewards) {
        this.rewards = new CopyOnWriteArrayList<>(rewards);
    }

    public int gracePeriod() {
        return gracePeriod;
    }

    public void setGracePeriod(int gracePeriod) {
        this.gracePeriod = gracePeriod;
    }

    public int maxScore() {
        return maxScore;
    }

    public void setMaxScore(int maxScore) {
        this.maxScore = maxScore;
    }

    /** Seconds until the KOTH ends without a winner, or 0 for no limit. */
    public int maxDuration() {
        return maxDuration;
    }

    public void setMaxDuration(int maxDuration) {
        this.maxDuration = maxDuration;
    }

    /** Console commands this arena runs in addition to the global ones. */
    public List<String> commands(CommandTrigger trigger) {
        return commands.getOrDefault(trigger, List.of());
    }

    public void setCommands(CommandTrigger trigger, List<String> lines) {
        commands.put(trigger, List.copyOf(lines));
    }

    public Location hologramLocation() {
        return hologramLocation;
    }

    public void setHologramLocation(Location hologramLocation) {
        this.hologramLocation = hologramLocation;
    }

    /** Moments at which console commands can run. */
    public enum CommandTrigger {
        START, CAPTURE, WIN, END;

        public String key() {
            return name().toLowerCase();
        }
    }

    /**
     * Mode of capture for this arena.
     */
    public enum CaptureMode {
        /** Player must stay on the hill for captureTime seconds to win. */
        CAPTURE,
        /** Players earn points per second on the hill; first to maxScore wins. */
        SCORE
    }

    /**
     * Current runtime state of the arena.
     */
    public enum ArenaState {
        IDLE,
        ACTIVE,
        PAUSED
    }
}
