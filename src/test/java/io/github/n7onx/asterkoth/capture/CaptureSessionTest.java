package io.github.n7onx.asterkoth.capture;

import io.github.n7onx.asterkoth.capture.CaptureSession.State;
import io.github.n7onx.asterkoth.capture.CaptureSession.Tick;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CaptureSessionTest {

    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID ALICES_TEAMMATE = new UUID(0, 2);
    private static final UUID ENEMY = new UUID(0, 3);

    private final CaptureSession session = new CaptureSession();
    private boolean contest = true;
    private boolean sharedTimer;
    private int grace;

    private Tick tick(UUID... onHill) {
        Tick tick = session.tick(List.of(onHill),
                (a, b) -> a.equals(b) || Set.of(a, b).equals(Set.of(ALICE, ALICES_TEAMMATE)),
                contest, sharedTimer, grace);
        if (tick.state() == State.READY) {
            session.begin(tick.candidate());
        }
        return tick;
    }

    private void aliceHoldsFor(int seconds) {
        for (int i = 0; i < seconds; i++) {
            tick(ALICE);
        }
        assertEquals(seconds, session.elapsedSeconds());
    }

    @Test
    void stayingInsideCountsUp() {
        aliceHoldsFor(5);
        assertEquals(ALICE, session.capturer());
    }

    @Test
    void leavingResetsAndRejoiningStartsAgain() {
        aliceHoldsFor(5);
        Tick left = tick();
        assertEquals(ALICE, left.lost());
        assertEquals(State.IDLE, left.state());
        assertNull(session.capturer());
        tick(ALICE);
        assertEquals(1, session.elapsedSeconds());
    }

    @Test
    void leavingAndReturningWithinOneSecondStillResets() {
        aliceHoldsFor(5);
        session.playerLeft(ALICE);
        Tick back = tick(ALICE);
        assertEquals(ALICE, back.lost());
        assertEquals(1, session.elapsedSeconds());
    }

    @Test
    void someoneElseLeavingDoesNotMatter() {
        aliceHoldsFor(5);
        session.playerLeft(ENEMY);
        tick(ALICE);
        assertEquals(6, session.elapsedSeconds());
    }

    @Test
    void enemyPausesTheCountAndItContinuesAfterwards() {
        aliceHoldsFor(5);
        assertEquals(State.CONTESTED, tick(ENEMY, ALICE).state());
        assertEquals(State.CONTESTED, tick(ENEMY, ALICE).state());
        assertEquals(5, session.elapsedSeconds());
        tick(ALICE);
        assertEquals(6, session.elapsedSeconds());
    }

    @Test
    void leavingWhileContestedLosesTheCount() {
        aliceHoldsFor(5);
        tick(ALICE, ENEMY);
        Tick tick = tick(ENEMY);
        assertEquals(ALICE, tick.lost());
        assertEquals(ENEMY, session.capturer());
        assertEquals(1, session.elapsedSeconds());
    }

    @Test
    void capturerKeepsTheCountWhateverOrderPlayersAreListedIn() {
        aliceHoldsFor(5);
        tick(ALICES_TEAMMATE, ALICE);
        assertEquals(ALICE, session.capturer());
        assertEquals(6, session.elapsedSeconds());
    }

    @Test
    void teammateStartsOverUnlessTimerIsShared() {
        aliceHoldsFor(5);
        tick(ALICES_TEAMMATE);
        assertEquals(ALICES_TEAMMATE, session.capturer());
        assertEquals(1, session.elapsedSeconds());
    }

    @Test
    void teammateContinuesASharedTimer() {
        sharedTimer = true;
        aliceHoldsFor(5);
        assertNull(tick(ALICES_TEAMMATE).lost());
        assertEquals(ALICES_TEAMMATE, session.capturer());
        assertEquals(6, session.elapsedSeconds());
    }

    @Test
    void gracePeriodAllowsAShortExit() {
        grace = 3;
        aliceHoldsFor(5);
        session.playerLeft(ALICE);
        assertEquals(State.GRACE, tick().state());
        assertEquals(State.GRACE, tick().state());
        tick(ALICE);
        assertEquals(6, session.elapsedSeconds());
        tick();
        tick();
        assertEquals(ALICE, tick().lost());
        assertEquals(0, session.elapsedSeconds());
    }

    @Test
    void withoutContestingTheFirstPlayerKeepsCounting() {
        contest = false;
        aliceHoldsFor(5);
        assertEquals(State.CAPTURING, tick(ENEMY, ALICE).state());
        assertEquals(ALICE, session.capturer());
        assertEquals(6, session.elapsedSeconds());
    }
}
