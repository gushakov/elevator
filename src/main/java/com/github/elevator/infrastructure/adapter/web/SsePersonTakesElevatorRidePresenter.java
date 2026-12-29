package com.github.elevator.infrastructure.adapter.web;

import com.github.elevator.core.model.Floor;
import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.usecase.ride.PersonTakesElevatorRidePresenterOutputPort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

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
    public void presentElevatorAsItStands(Set<Floor> pendingCalls) {
        List<Integer> floorsWithPendingCall = pendingCalls.stream()
                .map(Floor::getNumber)
                .sorted()
                .toList();
        openEmitter.send("snapshot", new SnapshotEvent(floorsWithPendingCall));
    }

    @Override
    public void presentCallPending(Floor floor) {
        openEmitter.send("call-pending", new CallPendingEvent(floor.getNumber()));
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

}
