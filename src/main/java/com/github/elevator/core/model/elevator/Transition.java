package com.github.elevator.core.model.elevator;

/**
 * A change which the elevator makes by itself, because of how it stands and of the time.
 * At most one is due at any instant: {@link Elevator#transitionDueAt} says which.
 */
public enum Transition {

    /**
     * The car is stopped with its doors closed, nothing is pending at its floor and
     * something is pending elsewhere: it starts towards it.
     */
    START_CAR,

    /**
     * The car reaches a floor at which nothing is pending: it continues.
     */
    PASS_FLOOR,

    /**
     * The car reaches a floor at which something is pending: it stops there.
     */
    STOP_CAR,

    /**
     * The car is stopped with its doors closed at a floor at which something is pending:
     * the doors open, and what was pending at that floor is served.
     */
    OPEN_DOORS,

    /**
     * The doors have been open for the dwell time: they close.
     */
    CLOSE_DOORS

}
