package com.github.elevator.core.usecase.ride;

import com.github.elevator.core.model.Floor;
import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.port.ErrorHandlingPresenterOutputPort;

import java.util.Set;

/**
 * The outcomes of {@link PersonTakesElevatorRideInputPort}, one method each.
 */
public interface PersonTakesElevatorRidePresenterOutputPort extends ErrorHandlingPresenterOutputPort {

    /**
     * The elevator as the person finds it on walking up to it.
     *
     * @param pendingCalls the floors with a pending call
     */
    void presentElevatorAsItStands(Set<Floor> pendingCalls);

    /**
     * A call is pending at this floor, whether it was registered just now or before.
     */
    void presentCallPending(Floor floor);

    /**
     * What the person passed does not make sense, such as a floor the car does not serve.
     */
    void presentInvalidParametersError(InvalidDomainObjectError e);

}
