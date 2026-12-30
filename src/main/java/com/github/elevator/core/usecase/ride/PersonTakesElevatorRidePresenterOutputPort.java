package com.github.elevator.core.usecase.ride;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.port.ErrorHandlingPresenterOutputPort;

/**
 * The outcomes of {@link PersonTakesElevatorRideInputPort}, one method each. An outcome
 * which states something about the elevator is passed the whole elevator as it stands,
 * with its version: whoever renders it can tell a newer state from an older one.
 */
public interface PersonTakesElevatorRidePresenterOutputPort extends ErrorHandlingPresenterOutputPort {

    /**
     * The elevator as the person finds it on walking up to it.
     */
    void presentElevatorAsItStands(Elevator elevator);

    /**
     * The call the person made is pending, whether it was registered just now or before.
     *
     * @param elevator the elevator with that call pending
     */
    void presentCallPending(Elevator elevator);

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

}
