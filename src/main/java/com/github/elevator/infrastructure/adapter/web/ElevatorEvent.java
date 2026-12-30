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
 */
@Value
public class ElevatorEvent {

    long version;

    int carFloor;

    List<Integer> pendingCalls;

}
