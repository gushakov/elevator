package com.github.elevator.core.usecase.ride;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.model.elevator.Transition;
import lombok.Value;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * The presenter of a test which runs several interactions one after the other: it keeps
 * what was presented, in order, and renders nothing.
 */
class RecordingPresenter implements PersonTakesElevatorRidePresenterOutputPort {

    enum Outcome {
        ELEVATOR_AS_IT_STANDS,
        CALL_PENDING,
        CALL_NOT_REGISTERED,
        INVALID_PARAMETERS,
        CAR_STARTED,
        FLOOR_PASSED,
        CAR_STOPPED,
        DOORS_OPENED,
        DOORS_CLOSED,
        NOTHING_DUE,
        TRANSITION_DEFERRED,
        TICK_FAILED,
        ERROR
    }

    /**
     * One presentation. The elevator and the time are those which were passed, if any.
     */
    @Value
    static class Presented {
        Outcome outcome;
        Elevator elevator;
        Instant asOf;
    }

    private final List<Presented> presented = new ArrayList<>();

    List<Presented> presented() {
        return List.copyOf(presented);
    }

    @Override
    public void presentElevatorAsItStands(Elevator elevator, Instant asOf) {
        presented.add(new Presented(Outcome.ELEVATOR_AS_IT_STANDS, elevator, asOf));
    }

    @Override
    public void presentCallPending(Elevator elevator, Instant asOf) {
        presented.add(new Presented(Outcome.CALL_PENDING, elevator, asOf));
    }

    @Override
    public void presentCallNotRegistered(Floor floor) {
        presented.add(new Presented(Outcome.CALL_NOT_REGISTERED, null, null));
    }

    @Override
    public void presentInvalidParametersError(InvalidDomainObjectError e) {
        presented.add(new Presented(Outcome.INVALID_PARAMETERS, null, null));
    }

    @Override
    public void presentCarStarted(Elevator elevator, Instant asOf) {
        presented.add(new Presented(Outcome.CAR_STARTED, elevator, asOf));
    }

    @Override
    public void presentFloorPassed(Elevator elevator, Instant asOf) {
        presented.add(new Presented(Outcome.FLOOR_PASSED, elevator, asOf));
    }

    @Override
    public void presentCarStopped(Elevator elevator, Instant asOf) {
        presented.add(new Presented(Outcome.CAR_STOPPED, elevator, asOf));
    }

    @Override
    public void presentDoorsOpened(Elevator elevator, Instant asOf) {
        presented.add(new Presented(Outcome.DOORS_OPENED, elevator, asOf));
    }

    @Override
    public void presentDoorsClosed(Elevator elevator, Instant asOf) {
        presented.add(new Presented(Outcome.DOORS_CLOSED, elevator, asOf));
    }

    @Override
    public void presentNothingDue() {
        presented.add(new Presented(Outcome.NOTHING_DUE, null, null));
    }

    @Override
    public void presentTransitionDeferred(Transition transition) {
        presented.add(new Presented(Outcome.TRANSITION_DEFERRED, null, null));
    }

    @Override
    public void presentTickFailed(Exception e) {
        presented.add(new Presented(Outcome.TICK_FAILED, null, null));
    }

    @Override
    public void presentError(Exception e) {
        presented.add(new Presented(Outcome.ERROR, null, null));
    }

}
