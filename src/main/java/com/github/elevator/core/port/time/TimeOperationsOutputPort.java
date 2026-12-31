package com.github.elevator.core.port.time;

import java.time.Instant;

/**
 * The clock, read. The clock is an actor with two faces: it ticks, which starts an
 * interaction, and it can be asked for the time, which is this port.
 *
 * <p>Nothing in the core reads a clock by itself. An interaction asks here and passes the
 * time on, to the model and to the presenter: a test can then decide what time it is.
 */
public interface TimeOperationsOutputPort {

    /**
     * The time it is now, no finer than a millisecond: an instant goes through the model,
     * the store and the page, and must be the same in all three.
     */
    Instant currentTime();

}
