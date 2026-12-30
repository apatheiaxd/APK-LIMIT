package com.apklimit.island;

/**
 * Pure state transitions for the floating island.
 * Adapted from IslandReducer in Android-Island (MIT, see THIRD_PARTY_NOTICES).
 */
public final class IslandStateMachine {
    public enum State { HIDDEN, COMPACT, PEEK, EXPANDED, DISMISSED }
    public enum Input { SHOW, NOTICE, TAP, SWIPE_UP, SWIPE_DOWN, TOUCH_OUTSIDE, TIMEOUT, HIDE }

    private IslandStateMachine() { }

    public static State next(State current, Input input) {
        switch (input) {
            case HIDE:
                return State.HIDDEN;
            case SHOW:
                return current == State.HIDDEN ? State.COMPACT : current;
            case NOTICE:
                // A notice also brings back an island that was swiped away.
                return current == State.EXPANDED ? State.EXPANDED : State.PEEK;
            case TAP:
                if (current == State.COMPACT || current == State.PEEK) return State.EXPANDED;
                return current == State.EXPANDED ? State.COMPACT : current;
            case SWIPE_DOWN:
                return current == State.COMPACT || current == State.PEEK ? State.EXPANDED : current;
            case SWIPE_UP:
                if (current == State.EXPANDED) return State.COMPACT;
                return current == State.HIDDEN ? State.HIDDEN : State.DISMISSED;
            case TOUCH_OUTSIDE:
            case TIMEOUT:
                return current == State.EXPANDED || current == State.PEEK ? State.COMPACT : current;
            default:
                return current;
        }
    }
}
