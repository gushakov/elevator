package com.github.elevator.core.model.elevator;

import com.github.elevator.core.model.InvalidDomainObjectError;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ElevatorTest {

    @Test
    void anElevatorWithoutTheFloorOfItsCarCannotBeBuilt() {
        assertThatThrownBy(() -> Elevator.builder().pendingCalls(Set.of()).build())
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    @Test
    void anElevatorWithoutItsPendingCallsCannotBeBuilt() {
        assertThatThrownBy(() -> Elevator.builder().carFloor(new Floor(1)).build())
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    @Test
    void anElevatorWithACallFromNoFloorCannotBeBuilt() {
        Set<Floor> calls = new HashSet<>();
        calls.add(null);

        assertThatThrownBy(() -> Elevator.builder().carFloor(new Floor(1)).pendingCalls(calls).build())
                .isInstanceOf(InvalidDomainObjectError.class);
    }

    @Test
    void anElevatorKeepsItsOwnPendingCalls() {
        Set<Floor> calls = new HashSet<>(Set.of(new Floor(2)));
        Elevator elevator = Elevator.builder().carFloor(new Floor(1)).pendingCalls(calls).build();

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
    void twoElevatorsWhichStandTheSameAreEqualWhateverTheirVersions() {
        Elevator elevator = elevatorWithCallsFrom(2);
        Elevator sameAtAnotherVersion = Elevator.builder()
                .carFloor(elevator.getCarFloor())
                .pendingCalls(elevator.getPendingCalls())
                .version(elevator.getVersion() + 1)
                .build();

        assertThat(sameAtAnotherVersion).isEqualTo(elevator).hasSameHashCodeAs(elevator);
        assertThat(elevator.registerCall(new Floor(4))).isNotEqualTo(elevator);
    }

    private static Elevator elevatorWithCallsFrom(int floor) {
        return Elevator.builder()
                .carFloor(new Floor(1))
                .pendingCalls(Set.of(new Floor(floor)))
                .version(7)
                .build();
    }

}
