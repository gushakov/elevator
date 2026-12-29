package com.github.elevator.infrastructure.adapter.web;

import lombok.Value;

import java.util.List;

/**
 * Data of the event {@code snapshot}: the whole elevator, as the page has to draw it on
 * connecting.
 */
@Value
public class SnapshotEvent {

    List<Integer> pendingCalls;

}
