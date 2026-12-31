package com.github.elevator.core.model.elevator;

import java.time.Instant;

/**
 * A transition was asked of an elevator for which it is not due. Whoever applies a
 * transition asks first which one is due, so this is never an outcome: it is a fault of
 * the caller.
 */
public class TransitionNotDueError extends RuntimeException {

    public TransitionNotDueError(Transition transition, Instant now, Elevator elevator) {
        super("%s is not due at %s for %s".formatted(transition, now, elevator));
    }

}
