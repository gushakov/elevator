package com.github.elevator.core.model.elevator;

import com.github.elevator.core.model.InvalidDomainObjectError;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import static com.github.elevator.core.model.elevator.ElevatorFixtures.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ElevatorTest {

    static final Instant ARRIVAL = Instant.parse("2026-01-01T12:00:02Z");

    @Test
    void anElevatorWithoutTheFloorOfItsCarCannotBeBuilt() {
        assertThatThrownBy(() -> elevatorAtRest().carFloor(null).build())
                .isInstanceOf(InvalidDomainObjectError.class)
                .hasMessageContaining("floor of the car");
    }

    @Test
    void anElevatorWithoutTheSituationOfItsCarCannotBeBuilt() {
        assertThatThrownBy(() -> elevatorAtRest().situation(null).build())
                .isInstanceOf(InvalidDomainObjectError.class)
                .hasMessageContaining("situation");
    }

    @Test
    void anElevatorWithoutTheDirectionOfItsCarCannotBeBuilt() {
        assertThatThrownBy(() -> elevatorAtRest().direction(null).build())
                .isInstanceOf(InvalidDomainObjectError.class)
                .hasMessageContaining("direction");
    }

    @Test
    void anElevatorWithoutItsPendingCallsCannotBeBuilt() {
        assertThatThrownBy(() -> elevatorAtRest().pendingCalls(null).build())
                .isInstanceOf(InvalidDomainObjectError.class)
                .hasMessageContaining("pending calls");
    }

    @Test
    void anElevatorWithACallFromNoFloorCannotBeBuilt() {
        Set<Floor> calls = new HashSet<>();
        calls.add(null);

        assertThatThrownBy(() -> elevatorAtRest().pendingCalls(calls).build())
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    @Test
    void aCarCanMoveTowardsSomethingPendingAheadOfIt() {
        Elevator elevator = elevatorAtRest()
                .carFloor(new Floor(2))
                .situation(new Situation.Moving(ARRIVAL))
                .direction(Direction.UP)
                .pendingCalls(floors(1, 4))
                .build();

        assertThat(elevator.nextFloor()).isEqualTo(new Floor(3));
    }

    @Test
    void aMovingCarWithNothingPendingCannotBeBuilt() {
        assertThatThrownBy(() -> elevatorAtRest().situation(new Situation.Moving(ARRIVAL)).build())
                .isInstanceOf(InvalidDomainObjectError.class)
                .hasMessageContaining("ahead");
    }

    /*
        What is pending behind the car, or at the floor it has just left, does not make it
        move on: it would run to the end of the shaft, and past it.
     */
    @Test
    void aMovingCarWithNothingPendingAheadOfItCannotBeBuilt() {
        assertThatThrownBy(() -> elevatorAtRest()
                .carFloor(new Floor(3))
                .situation(new Situation.Moving(ARRIVAL))
                .direction(Direction.UP)
                .pendingCalls(floors(1, 3))
                .build())
                .isInstanceOf(InvalidDomainObjectError.class)
                .hasMessageContaining("ahead");

        assertThatThrownBy(() -> elevatorAtRest()
                .carFloor(new Floor(3))
                .situation(new Situation.Moving(ARRIVAL))
                .direction(Direction.DOWN)
                .pendingCalls(floors(3, 5))
                .build())
                .isInstanceOf(InvalidDomainObjectError.class)
                .hasMessageContaining("ahead");
    }

    @Test
    void anElevatorKeepsItsOwnPendingCalls() {
        Set<Floor> calls = new HashSet<>(floors(2));
        Elevator elevator = elevatorAtRest().pendingCalls(calls).build();

        calls.add(new Floor(4));

        assertThat(elevator.getPendingCalls()).containsExactly(new Floor(2));
        assertThatThrownBy(() -> elevator.getPendingCalls().add(new Floor(4)))
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void registeringACallMakesItPendingAndLeavesTheRestAsItWas() {
        Elevator elevator = elevatorWithCallsFrom(2);

        Elevator called = elevator.registerCall(new Floor(4));

        assertThat(called.hasPendingCallAt(new Floor(4))).isTrue();
        assertThat(called.getPendingCalls()).containsExactlyInAnyOrder(new Floor(2), new Floor(4));
        assertThat(called.getCarFloor()).isEqualTo(elevator.getCarFloor());
        assertThat(called.getSituation()).isEqualTo(elevator.getSituation());
        assertThat(called.getDirection()).isEqualTo(elevator.getDirection());
        assertThat(called.getVersion()).isEqualTo(elevator.getVersion());
    }

    @Test
    void registeringACallDoesNotChangeTheElevatorItWasRegisteredWith() {
        Elevator elevator = elevatorWithCallsFrom(2);

        elevator.registerCall(new Floor(4));

        assertThat(elevator.hasPendingCallAt(new Floor(4))).isFalse();
    }

    @Test
    void registeringACallTwiceChangesNothing() {
        Elevator called = elevatorWithCallsFrom(2).registerCall(new Floor(4));

        assertThat(called.registerCall(new Floor(4))).isSameAs(called);
    }

    @Test
    void aCallCanBeRegisteredWhileTheCarIsMoving() {
        Elevator moving = elevatorAtRest()
                .situation(new Situation.Moving(ARRIVAL))
                .pendingCalls(floors(4))
                .build();

        Elevator called = moving.registerCall(new Floor(1));

        assertThat(called.getPendingCalls()).containsExactlyInAnyOrder(new Floor(1), new Floor(4));
        assertThat(called.getSituation()).isEqualTo(moving.getSituation());
    }

    @Test
    void twoElevatorsWhichStandTheSameAreEqualWhateverTheirVersions() {
        Elevator elevator = elevatorWithCallsFrom(2);
        Elevator sameAtAnotherVersion = atVersion(elevator, elevator.getVersion() + 1);

        assertThat(sameAtAnotherVersion).isEqualTo(elevator).hasSameHashCodeAs(elevator);
        assertThat(elevator.registerCall(new Floor(4))).isNotEqualTo(elevator);
    }

    @Test
    void twoElevatorsWhoseCarsAreNotInTheSameSituationAreNotEqual() {
        Elevator arrivingThen = elevatorAtRest()
                .situation(new Situation.Moving(ARRIVAL))
                .pendingCalls(floors(4))
                .build();
        Elevator arrivingLater = elevatorAtRest()
                .situation(new Situation.Moving(ARRIVAL.plusSeconds(1)))
                .pendingCalls(floors(4))
                .build();
        Elevator headingDown = elevatorAtRest().direction(Direction.DOWN).build();

        assertThat(arrivingLater).isNotEqualTo(arrivingThen);
        assertThat(headingDown).isNotEqualTo(elevatorAtRest().build());
    }

    private static Elevator elevatorWithCallsFrom(int floor) {
        return elevatorAtRest()
                .pendingCalls(floors(floor))
                .version(7)
                .build();
    }

}
