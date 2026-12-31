package com.github.elevator.core.usecase.ride;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.model.elevator.Transition;
import com.github.elevator.core.port.ErrorHandlingPresenterOutputPort;

import java.time.Instant;

/**
 * The outcomes of {@link PersonTakesElevatorRideInputPort}, one method each. An outcome
 * which states something about the elevator is passed the whole elevator as it stands,
 * with its version: whoever renders it can tell a newer state from an older one.
 *
 * <p>It is also passed the time as of which the elevator is presented. A moving car is
 * known by the instant of its arrival, which says nothing to somebody who reads another
 * clock: with the time, whoever renders it can say how long is left.
 *
 * <p>The steps of the system are here and nowhere else in the use case's interfaces: each
 * is an outcome of "clock ticks".
 */
public interface PersonTakesElevatorRidePresenterOutputPort extends ErrorHandlingPresenterOutputPort {

    /**
     * The elevator as the person finds it on walking up to it.
     */
    void presentElevatorAsItStands(Elevator elevator, Instant asOf);

    /**
     * The call the person made is pending, whether it was registered just now or before.
     *
     * @param elevator the elevator with that call pending
     */
    void presentCallPending(Elevator elevator, Instant asOf);

    /**
     * The call was not registered: every attempt found that the elevator had changed
     * since it was loaded. Nothing is wrong with the call, and the person may make it
     * again.
     *
     * @param floor the floor the call was made from
     */
    void presentCallNotRegistered(Floor floor);

    /**
     * What the person passed does not make sense, such as a floor the car does not serve.
     */
    void presentInvalidParametersError(InvalidDomainObjectError e);

    /**
     * Steps 2 and 9: the car started towards what is pending.
     */
    void presentCarStarted(Elevator elevator, Instant asOf);

    /**
     * Steps 3 and 10: the car reached a floor at which nothing is pending, and continues.
     */
    void presentFloorPassed(Elevator elevator, Instant asOf);

    /**
     * Steps 4 and 11: the car reached a floor at which something is pending, and stopped.
     */
    void presentCarStopped(Elevator elevator, Instant asOf);

    /**
     * Steps 5 and 12: the doors opened, and what was pending at that floor is served.
     */
    void presentDoorsOpened(Elevator elevator, Instant asOf);

    /**
     * Steps 8 and 14: the doors closed.
     */
    void presentDoorsClosed(Elevator elevator, Instant asOf);

    /**
     * The clock ticked and nothing was due. It is an outcome like the others: whether
     * anything is shown for it is for whoever renders it to decide.
     */
    void presentNothingDue();

    /**
     * A transition was due, and the tick lost to another change of the elevator. Nothing
     * was changed: the next tick decides again.
     *
     * @param transition the transition which was due
     */
    void presentTransitionDeferred(Transition transition);

    /**
     * The tick failed. Nobody asked for it, and the next one is a moment away: the same
     * failure may be presented many times in a row, which a failure of something the
     * person did never is.
     */
    void presentTickFailed(Exception e);

}
