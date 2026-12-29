package io.github.n7onx.asterkoth.api.event;

import io.github.n7onx.asterkoth.arena.Arena;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * Fired when a KoTH ends for any reason, including after a win.
 */
public class KothStopEvent extends Event {

    public enum Reason {
        /** Someone won. */
        WON,
        /** Stopped by an admin, or its arena was deleted. */
        STOPPED,
        /** Reached the arena's maximum duration without a winner. */
        EXPIRED
    }

    private static final HandlerList HANDLER_LIST = new HandlerList();
    private final Arena arena;
    private final Reason reason;

    public KothStopEvent(Arena arena, Reason reason) {
        this.arena = arena;
        this.reason = reason;
    }

    public Arena getArena() {
        return arena;
    }

    public Reason getReason() {
        return reason;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLER_LIST;
    }

    public static HandlerList getHandlerList() {
        return HANDLER_LIST;
    }
}
