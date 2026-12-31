package com.github.elevator.core.usecase;

import com.github.elevator.core.port.time.TimeOperationsOutputPort;

import java.time.Duration;
import java.time.Instant;

/**
 * The clock of a test: it shows the time the test has set, and stands still otherwise.
 */
public class SettableClock implements TimeOperationsOutputPort {

    private Instant now = Instant.parse("2026-01-01T12:00:00Z");

    @Override
    public Instant currentTime() {
        return now;
    }

    public void advance(Duration time) {
        now = now.plus(time);
    }

}
