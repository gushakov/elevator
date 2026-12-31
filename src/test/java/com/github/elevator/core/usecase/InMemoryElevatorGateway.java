package com.github.elevator.core.usecase;

import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.ElevatorFixtures;
import com.github.elevator.core.port.concurrency.OptimisticLockingError;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;

/**
 * The store of a test which runs several interactions one after the other: it keeps the
 * elevator between them. It behaves as the real one where an interaction can tell: a save
 * is refused unless the elevator still has the version it was loaded at, and the elevator
 * it hands back has the next version.
 */
public class InMemoryElevatorGateway implements PersistenceGatewayOutputPort {

    private Elevator stored = ElevatorFixtures.elevatorAtRest().build();
    private int saves;
    private Runnable afterNextLoad;

    @Override
    public Elevator loadElevator() {
        Elevator loaded = stored;
        if (afterNextLoad != null) {
            Runnable somebodyElse = afterNextLoad;
            afterNextLoad = null;
            somebodyElse.run();
        }
        return loaded;
    }

    @Override
    public Elevator saveElevator(Elevator elevator) {
        if (elevator.getVersion() != stored.getVersion()) {
            throw new OptimisticLockingError(
                    "The elevator is no longer at version %d".formatted(elevator.getVersion()), null);
        }
        stored = ElevatorFixtures.atVersion(elevator, elevator.getVersion() + 1);
        saves++;
        return stored;
    }

    /**
     * The elevator as it is stored, for a test to look at: nobody is loading it.
     */
    public Elevator stored() {
        return stored;
    }

    /**
     * How many saves went through.
     */
    public int saves() {
        return saves;
    }

    /**
     * Has somebody else act right after the next load, before whoever asked for it gets
     * the elevator: what they then hold is no longer what is stored.
     */
    public void afterNextLoad(Runnable somebodyElse) {
        this.afterNextLoad = somebodyElse;
    }

}
