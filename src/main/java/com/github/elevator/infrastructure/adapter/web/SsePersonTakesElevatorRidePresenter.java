package com.github.elevator.infrastructure.adapter.web;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.usecase.ride.PersonTakesElevatorRidePresenterOutputPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Presents each outcome as one server-sent event. It decides nothing: which event is sent
 * follows from which method the use case called.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SsePersonTakesElevatorRidePresenter implements PersonTakesElevatorRidePresenterOutputPort {

    private final OpenEmitter openEmitter;

    @Override
    public void presentElevatorAsItStands(Elevator elevator) {
        openEmitter.send("snapshot", eventOf(elevator));
    }

    @Override
    public void presentCallPending(Elevator elevator) {
        openEmitter.send("call-pending", eventOf(elevator));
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
    public void presentError(Exception e) {
        log.error("An interaction failed", e);
        openEmitter.send("failure", new FailureEvent("The elevator is out of order: " + e.getMessage()));
    }

    private ElevatorEvent eventOf(Elevator elevator) {
        List<Integer> floorsWithPendingCall = elevator.getPendingCalls().stream()
                .map(Floor::getNumber)
                .sorted()
                .toList();
        return new ElevatorEvent(elevator.getVersion(), elevator.getCarFloor().getNumber(), floorsWithPendingCall);
    }

}
