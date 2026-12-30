package com.github.elevator.core.port.persistence;

import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.port.concurrency.OptimisticLockingError;

/**
 * The state which outlives an interaction. Every method raises
 * {@link PersistenceOperationsError} when the store fails.
 */
public interface PersistenceGatewayOutputPort {

    /**
     * The elevator as it stands, with the version under which it is stored.
     */
    Elevator loadElevator();

    /**
     * Saves the elevator in place of the one it was made from.
     *
     * @return the elevator as it is stored now, with its new version
     * @throws OptimisticLockingError if the stored elevator is no longer at the version
     *                                which this one carries: nothing is saved
     */
    Elevator saveElevator(Elevator elevator);

}
