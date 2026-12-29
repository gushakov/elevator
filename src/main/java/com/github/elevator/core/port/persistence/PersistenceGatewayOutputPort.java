package com.github.elevator.core.port.persistence;

import com.github.elevator.core.model.Floor;

import java.util.Set;

/**
 * The state which outlives an interaction. Every method raises
 * {@link PersistenceOperationsError} when the store fails.
 */
public interface PersistenceGatewayOutputPort {

    /**
     * The floors with a pending call.
     */
    Set<Floor> loadPendingCalls();

    /**
     * Registers a call from this floor as pending. Registering a call which is already
     * pending changes nothing.
     */
    void registerPendingCall(Floor floor);

}
