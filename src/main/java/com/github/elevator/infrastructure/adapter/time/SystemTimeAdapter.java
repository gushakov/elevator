package com.github.elevator.infrastructure.adapter.time;

import com.github.elevator.core.port.time.TimeOperationsOutputPort;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
public class SystemTimeAdapter implements TimeOperationsOutputPort {

    /*
        The system clock is finer than what the store keeps. Cut to the millisecond here,
        an instant is the same before it is saved and after it is loaded.
     */
    @Override
    public Instant currentTime() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

}
