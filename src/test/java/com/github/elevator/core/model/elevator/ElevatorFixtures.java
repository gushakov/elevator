package com.github.elevator.core.model.elevator;

import java.time.Instant;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Elevators for tests. An elevator is always built whole, so a test starts from one which
 * is valid and says only what matters to it.
 */
public final class ElevatorFixtures {

    private ElevatorFixtures() {
    }

    /**
     * The elevator as it starts: the car at floor 1, stopped with its doors closed, its
     * direction up, nothing pending. The builder is returned so that a test can say what
     * is different.
     */
    public static Elevator.ElevatorBuilder elevatorAtRest() {
        return Elevator.builder()
                .carFloor(new Floor(1))
                .situation(Situation.StoppedDoorsClosed.STOPPED_DOORS_CLOSED)
                .direction(Direction.UP)
                .pendingCalls(Set.of())
                .version(1);
    }

    public static Set<Floor> floors(int... numbers) {
        return Arrays.stream(numbers)
                .mapToObj(Floor::new)
                .collect(Collectors.toSet());
    }

    /**
     * The same elevator at another version, as a store hands it back after a save.
     */
    public static Elevator atVersion(Elevator elevator, long version) {
        return Elevator.builder()
                .carFloor(elevator.getCarFloor())
                .situation(elevator.getSituation())
                .direction(elevator.getDirection())
                .pendingCalls(elevator.getPendingCalls())
                .version(version)
                .build();
    }

    /**
     * Applies a transition through the method which the elevator has for it.
     */
    public static Elevator applied(Transition transition, Elevator elevator, Instant now) {
        return switch (transition) {
            case START_CAR -> elevator.startCar(now);
            case PASS_FLOOR -> elevator.passFloor(now);
            case STOP_CAR -> elevator.stopCar(now);
            case OPEN_DOORS -> elevator.openDoors(now);
            case CLOSE_DOORS -> elevator.closeDoors(now);
        };
    }

}
