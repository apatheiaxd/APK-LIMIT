package com.apklimit.island;

import com.apklimit.island.IslandNotices.Notice;
import com.apklimit.island.IslandStateMachine.Input;
import com.apklimit.island.IslandStateMachine.State;

import org.junit.Test;
import static org.junit.Assert.*;

public class IslandLogicTest {
    private static State run(State from, Input... inputs) {
        State s = from;
        for (Input i : inputs) s = IslandStateMachine.next(s, i);
        return s;
    }

    @Test public void tapOpensAndCloses() {
        assertEquals(State.EXPANDED, run(State.HIDDEN, Input.SHOW, Input.TAP));
        assertEquals(State.COMPACT, run(State.HIDDEN, Input.SHOW, Input.TAP, Input.TAP));
        assertEquals(State.COMPACT, run(State.EXPANDED, Input.TOUCH_OUTSIDE));
        assertEquals(State.COMPACT, run(State.PEEK, Input.TIMEOUT));
    }

    @Test public void swipedAwayIslandStaysAwayUntilANotice() {
        State away = run(State.COMPACT, Input.SWIPE_UP);
        assertEquals(State.DISMISSED, away);
        assertEquals(State.DISMISSED, run(away, Input.SHOW, Input.TIMEOUT));
        assertEquals(State.PEEK, run(away, Input.NOTICE));
        assertEquals(State.COMPACT, run(away, Input.HIDE, Input.SHOW));
    }

    @Test public void noticeDoesNotCloseAnOpenPanel() {
        assertEquals(State.EXPANDED, run(State.EXPANDED, Input.NOTICE));
    }

    @Test public void warningsFireOncePerCrossing() {
        IslandNotices n = new IslandNotices();
        assertEquals(Notice.OPENED, n.onTick(400_000L, 1.0d));
        assertEquals(Notice.NONE, n.onTick(301_000L, 1.0d));
        assertEquals(Notice.FIVE_MINUTES, n.onTick(300_000L, 1.0d));
        assertEquals(Notice.NONE, n.onTick(299_000L, 1.0d));
        assertEquals(Notice.MULTIPLIER_UP, n.onTick(200_000L, 1.5d));
        assertEquals(Notice.ONE_MINUTE, n.onTick(59_000L, 1.5d));
        assertEquals(Notice.NONE, n.onTick(58_000L, 1.5d));
        n.reset();
        assertEquals(Notice.ONE_MINUTE, n.onTick(30_000L, 1.0d));
    }

    @Test public void placementFollowsCentreCameraAndStaysOnScreen() {
        assertEquals(440, IslandPlacement.left(1080, 200, 540, 0, 24));
        assertEquals(440, IslandPlacement.left(1080, 200, 100, 0, 24));
        assertEquals(24, IslandPlacement.left(1080, 200, -1, -900, 24));
        assertEquals(856, IslandPlacement.left(1080, 200, -1, 900, 24));
        assertEquals(0, IslandPlacement.top(80, 8, -500, 1000));
        assertEquals(1000, IslandPlacement.top(80, 8, 5000, 1000));
    }
}
