package com.github.elevator.infrastructure.adapter.web;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.model.elevator.Situation;
import com.github.elevator.core.model.elevator.Transition;
import com.github.elevator.core.usecase.ride.PersonTakesElevatorRidePresenterOutputPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Presents each outcome as one server-sent event. It decides nothing: which event is sent
 * follows from which method the use case called.
 *
 * <p>Some outcomes of a tick send no event. The clock ticks many times a second and
 * nobody is waiting for it: what the page would do with "nothing was due" is nothing.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SsePersonTakesElevatorRidePresenter implements PersonTakesElevatorRidePresenterOutputPort {

    private final OpenEmitter openEmitter;

    /*
        A tick which fails is followed by another, a moment later, which most likely fails
        the same way. Only the first failure of such a run is logged, and the end of the
        run. Any other outcome of a tick ends it: the tick went through.
     */
    private final AtomicInteger failedTicksInARow = new AtomicInteger();

    @Override
    public void presentElevatorAsItStands(Elevator elevator, Instant asOf) {
        openEmitter.send("snapshot", eventOf(elevator, asOf));
    }

    @Override
    public void presentCallPending(Elevator elevator, Instant asOf) {
        openEmitter.send("call-pending", eventOf(elevator, asOf));
    }

    @Override
    public void presentCallNotRegistered(Floor floor) {
        log.warn("The call from floor {} lost every attempt to register it", floor.getNumber());
        openEmitter.send("failure", new FailureEvent(
                "The elevator is busy: the call from floor %d was not registered. Call again."
                        .formatted(floor.getNumber())));
    }

    @Override
    public void presentInvalidParametersError(InvalidDomainObjectError e) {
        openEmitter.send("failure", new FailureEvent(e.getMessage()));
    }

    @Override
    public void presentCarStarted(Elevator elevator, Instant asOf) {
        theTickWentThrough();
        openEmitter.send("car-started", eventOf(elevator, asOf));
    }

    @Override
    public void presentFloorPassed(Elevator elevator, Instant asOf) {
        theTickWentThrough();
        openEmitter.send("floor-passed", eventOf(elevator, asOf));
    }

    @Override
    public void presentCarStopped(Elevator elevator, Instant asOf) {
        theTickWentThrough();
        openEmitter.send("car-stopped", eventOf(elevator, asOf));
    }

    @Override
    public void presentDoorsOpened(Elevator elevator, Instant asOf) {
        theTickWentThrough();
        openEmitter.send("doors-opened", eventOf(elevator, asOf));
    }

    @Override
    public void presentDoorsClosed(Elevator elevator, Instant asOf) {
        theTickWentThrough();
        openEmitter.send("doors-closed", eventOf(elevator, asOf));
    }

    @Override
    public void presentNothingDue() {
        theTickWentThrough();
    }

    /*
        The one place where the page could show that a conflict happened. For now it is
        only logged.
     */
    @Override
    public void presentTransitionDeferred(Transition transition) {
        theTickWentThrough();
        log.info("{} lost to another change of the elevator and is left to the next tick", transition);
    }

    @Override
    public void presentTickFailed(Exception e) {
        if (failedTicksInARow.incrementAndGet() == 1) {
            log.error("A tick failed. The ticks which fail after it are not logged, until one goes through", e);
        }
    }

    @Override
    public void presentError(Exception e) {
        log.error("An interaction failed", e);
        openEmitter.send("failure", new FailureEvent("The elevator is out of order: " + e.getMessage()));
    }

    private void theTickWentThrough() {
        int failed = failedTicksInARow.getAndSet(0);
        if (failed > 0) {
            log.info("A tick went through again, after {} which failed", failed);
        }
    }

    /*
        The model knows a moving car by the instant of its arrival. The page gets the time
        which is left as of the time the elevator is presented, and the travel time of a
        floor, from which it can tell how far the car has come.
     */
    private ElevatorEvent eventOf(Elevator elevator, Instant asOf) {
        Situation situation = elevator.getSituation();
        String doors = situation instanceof Situation.StoppedDoorsOpen
                ? ElevatorEvent.DOORS_OPEN
                : ElevatorEvent.DOORS_CLOSED;
        ElevatorEvent.Travel travel = situation instanceof Situation.Moving moving
                ? new ElevatorEvent.Travel(
                        elevator.nextFloor().getNumber(),
                        moving.timeLeftAt(asOf).toMillis(),
                        Elevator.TRAVEL_TIME.toMillis())
                : null;
        List<Integer> floorsWithPendingCall = elevator.getPendingCalls().stream()
                .map(Floor::getNumber)
                .sorted()
                .toList();
        return new ElevatorEvent(elevator.getVersion(), elevator.getCarFloor().getNumber(), doors, travel,
                floorsWithPendingCall);
    }

}
