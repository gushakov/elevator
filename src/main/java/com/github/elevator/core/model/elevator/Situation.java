package com.github.elevator.core.model.elevator;

import lombok.Value;

import java.time.Duration;
import java.time.Instant;

import static com.github.elevator.core.model.DomainValidation.notNull;

/**
 * What the car is doing: one of three things, and never two at once. Each case holds the
 * one instant which matters to it, so a car which moves with its doors open, or doors
 * which are open since no instant, cannot be written down at all.
 */
public sealed interface Situation {

    /**
     * Stopped at its floor with its doors closed. Nothing is timed: the car stays so until
     * something is pending.
     */
    enum StoppedDoorsClosed implements Situation {
        STOPPED_DOORS_CLOSED
    }

    /**
     * Stopped at its floor with its doors open since an instant.
     */
    @Value
    class StoppedDoorsOpen implements Situation {

        Instant since;

        public StoppedDoorsOpen(Instant since) {
            this.since = notNull(since, "The instant since which the doors are open");
        }

        /**
         * Whether the doors have been open for that long at this instant.
         */
        public boolean hasBeenOpenFor(Duration dwell, Instant now) {
            return !now.isBefore(since.plus(dwell));
        }

    }

    /**
     * Moving from the floor it left last, and arriving at the next one at an instant.
     */
    @Value
    class Moving implements Situation {

        Instant arrival;

        public Moving(Instant arrival) {
            this.arrival = notNull(arrival, "The instant of the arrival");
        }

        public boolean hasArrivedAt(Instant now) {
            return !now.isBefore(arrival);
        }

        /**
         * The time left until the arrival at this instant: none once the arrival is
         * reached, never less.
         */
        public Duration timeLeftAt(Instant now) {
            Duration left = Duration.between(now, arrival);
            return left.isNegative() ? Duration.ZERO : left;
        }

    }

}
