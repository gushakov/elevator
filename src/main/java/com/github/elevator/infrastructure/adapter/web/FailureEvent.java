package com.github.elevator.infrastructure.adapter.web;

import lombok.Value;

/**
 * Data of the event {@code failure}: something the person has to be told. The event is not
 * named {@code error}, which an {@code EventSource} raises itself when its connection
 * fails.
 */
@Value
public class FailureEvent {

    String message;

}
