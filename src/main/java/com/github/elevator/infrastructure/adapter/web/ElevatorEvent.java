package com.github.elevator.infrastructure.adapter.web;

import lombok.Value;

import java.util.List;

/**
 * Data of every event which states something about the elevator: the whole elevator as it
 * stands, whatever the event is about. The name of the event says what happened.
 *
 * <p>The version orders the events. They are sent after commits, by threads which do not
 * wait for one another, so one may reach the page after a later one: the page draws only
 * what is newer than what it has drawn.
 *
 * <p>No instant is sent: the clock of the page is not the clock of the elevator. A moving
 * car is sent with the time it has left.
 */
@Value
public class ElevatorEvent {

    public static final String DOORS_OPEN = "open";
    public static final String DOORS_CLOSED = "closed";

    long version;

    /**
     * The floor at which the car stands or, when it is moving, the floor it left last.
     */
    int carFloor;

    /**
     * {@link #DOORS_OPEN} or {@link #DOORS_CLOSED}.
     */
    String doors;

    /**
     * Where the car is going, when it is moving; otherwise there is none.
     */
    Travel travel;

    List<Integer> pendingCalls;

    /**
     * A car on its way from one floor to the next.
     */
    @Value
    public static class Travel {

        /**
         * The floor at which the car arrives next.
         */
        int toFloor;

        /**
         * How long the car still has to go when the event is sent.
         */
        long millisLeft;

        /**
         * How long the car takes from one floor to the next: with the time left, it says
         * how far the car has come.
         */
        long millisPerFloor;

    }

}
