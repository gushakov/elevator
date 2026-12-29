package com.github.elevator.infrastructure.adapter.web;

import lombok.Value;

/**
 * Data of the event {@code call-pending}: the call button of this floor is lit.
 */
@Value
public class CallPendingEvent {

    int floor;

}
