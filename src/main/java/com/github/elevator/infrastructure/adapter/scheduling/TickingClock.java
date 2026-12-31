package com.github.elevator.infrastructure.adapter.scheduling;

import com.github.elevator.core.usecase.ride.PersonTakesElevatorRideInputPort;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * The clock, ticking: a scheduled thread which calls "clock ticks" and passes nothing. It
 * chooses nothing either. Which step of the system a tick carries out depends on how the
 * elevator stands, and that is not for a driving adapter to know.
 *
 * <p>The delay is counted from the end of a tick to the start of the next, so two ticks
 * never run at once. How long it is changes nothing about what is due: the elevator goes
 * by the time, not by the number of ticks.
 *
 * <p>The clock ticks only where it is told to. An integration test leaves it standing
 * still and calls "clock ticks" itself, when it wants one.
 */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "elevator.clock.ticking", havingValue = "true")
@RequiredArgsConstructor
public class TickingClock {

    private final ObjectProvider<PersonTakesElevatorRideInputPort> useCase;

    @Scheduled(fixedDelayString = "${elevator.clock.tick-millis}")
    public void tick() {
        useCase.getObject().clockTicks();
    }

}
