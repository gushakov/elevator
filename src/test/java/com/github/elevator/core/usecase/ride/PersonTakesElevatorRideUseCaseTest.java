package com.github.elevator.core.usecase.ride;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.port.concurrency.OptimisticLockingError;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.persistence.PersistenceOperationsError;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.github.elevator.core.usecase.TransactionPortStubs.runActionsInline;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PersonTakesElevatorRideUseCaseTest {

    @Mock
    PersonTakesElevatorRidePresenterOutputPort presenter;

    @Mock
    PersistenceGatewayOutputPort gatewayOps;

    @Mock
    TransactionOperationsOutputPort txOps;

    PersonTakesElevatorRideInputPort useCase;

    @BeforeEach
    void setUp() {
        useCase = new PersonTakesElevatorRideUseCase(presenter, gatewayOps, txOps);
    }

    @Test
    void walkingUpToTheElevatorPresentsItAsItStands() {
        Elevator elevator = elevatorAtVersion(3, 2, 4);
        when(gatewayOps.loadElevator()).thenReturn(elevator);

        useCase.personWalksUpToElevator();

        verify(presenter).presentElevatorAsItStands(same(elevator));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps);
    }

    @Test
    void walkingUpToAnElevatorWhichCannotBeLoadedPresentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("Cannot load the elevator");
        when(gatewayOps.loadElevator()).thenThrow(fault);

        useCase.personWalksUpToElevator();

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void callingTheElevatorSavesItWithTheCallThenPresentsItAsItIsStored() {
        runActionsInline(txOps);
        Elevator stored = elevatorAtVersion(4, 4);
        when(gatewayOps.loadElevator()).thenReturn(elevatorAtVersion(3));
        when(gatewayOps.saveElevator(any())).thenReturn(stored);

        useCase.personCallsElevator(4);

        InOrder inOrder = inOrder(gatewayOps, txOps, presenter);
        inOrder.verify(gatewayOps).loadElevator();
        inOrder.verify(txOps).doInTransactionWithResult(any(), any());
        inOrder.verify(gatewayOps).saveElevator(any());
        inOrder.verify(presenter).presentCallPending(same(stored));
        verifyNoMoreInteractions(presenter);

        // what is saved is the loaded elevator with the call, at the version it was loaded at
        Elevator saved = savedElevators(1).getFirst();
        assertThat(saved.getPendingCalls()).containsExactly(new Floor(4));
        assertThat(saved.getVersion()).isEqualTo(3);
    }

    @Test
    void callingTheElevatorFromAFloorWhoseCallIsPendingWritesNothing() {
        Elevator elevator = elevatorAtVersion(3, 4);
        when(gatewayOps.loadElevator()).thenReturn(elevator);

        useCase.personCallsElevator(4);

        verify(presenter).presentCallPending(same(elevator));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps);
        verify(gatewayOps, never()).saveElevator(any());
    }

    @Test
    void callingTheElevatorWritesNothingOutsideTheTransaction() {
        // the transaction port is left unstubbed: no block ever runs
        when(gatewayOps.loadElevator()).thenReturn(elevatorAtVersion(3));

        useCase.personCallsElevator(4);

        verify(txOps, atLeastOnce()).doInTransactionWithResult(any(), any());
        verify(gatewayOps, never()).saveElevator(any());
    }

    @Test
    void callingTheElevatorFromAFloorWhichDoesNotExistPresentsInvalidParametersAndWritesNothing() {
        useCase.personCallsElevator(9);

        verify(presenter).presentInvalidParametersError(any(InvalidDomainObjectError.class));
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps, gatewayOps);
    }

    @Test
    void aFaultInsideTheTransactionPresentsOnlyTheError() {
        runActionsInline(txOps);
        PersistenceOperationsError fault = new PersistenceOperationsError("Cannot save the elevator");
        when(gatewayOps.loadElevator()).thenReturn(elevatorAtVersion(3));
        when(gatewayOps.saveElevator(any())).thenThrow(fault);

        useCase.personCallsElevator(4);

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
        verify(gatewayOps, times(1)).saveElevator(any());
    }

    /*
        Between the load and the save somebody else registered a call from floor 2. The
        first save loses. The call is decided again on the elevator as it is then, so what
        is saved the second time holds both calls, at the newer version.
     */
    @Test
    void aCallWhichLosesAVersionConflictOnceIsMadeAgainOnTheElevatorAsItIsThen() {
        runActionsInline(txOps);
        Elevator stored = elevatorAtVersion(5, 2, 4);
        when(gatewayOps.loadElevator()).thenReturn(elevatorAtVersion(3), elevatorAtVersion(4, 2));
        when(gatewayOps.saveElevator(any())).thenThrow(conflict()).thenReturn(stored);

        useCase.personCallsElevator(4);

        verify(gatewayOps, times(2)).loadElevator();
        Elevator savedAgain = savedElevators(2).getLast();
        assertThat(savedAgain.getPendingCalls()).containsExactlyInAnyOrder(new Floor(2), new Floor(4));
        assertThat(savedAgain.getVersion()).isEqualTo(4);
        verify(presenter).presentCallPending(same(stored));
        verifyNoMoreInteractions(presenter);
    }

    /*
        Between the load and the save somebody else registered the same call. On the
        elevator as it is then, there is nothing left to write.
     */
    @Test
    void aCallWhichLosesAVersionConflictToTheSameCallIsNotSavedAgain() {
        runActionsInline(txOps);
        Elevator withTheCall = elevatorAtVersion(4, 4);
        when(gatewayOps.loadElevator()).thenReturn(elevatorAtVersion(3), withTheCall);
        when(gatewayOps.saveElevator(any())).thenThrow(conflict());

        useCase.personCallsElevator(4);

        verify(gatewayOps, times(1)).saveElevator(any());
        verify(presenter).presentCallPending(same(withTheCall));
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void aCallWhichLosesEveryAttemptIsPresentedAsNotRegistered() {
        runActionsInline(txOps);
        when(gatewayOps.loadElevator()).thenReturn(elevatorAtVersion(3), elevatorAtVersion(4), elevatorAtVersion(5));
        when(gatewayOps.saveElevator(any())).thenThrow(conflict());

        useCase.personCallsElevator(4);

        verify(gatewayOps, times(3)).loadElevator();
        assertThat(savedElevators(3)).extracting(Elevator::getVersion).containsExactly(3L, 4L, 5L);
        verify(presenter).presentCallNotRegistered(new Floor(4));
        verifyNoMoreInteractions(presenter);
    }

    private List<Elevator> savedElevators(int times) {
        ArgumentCaptor<Elevator> saved = ArgumentCaptor.forClass(Elevator.class);
        verify(gatewayOps, times(times)).saveElevator(saved.capture());
        return saved.getAllValues();
    }

    private static Elevator elevatorAtVersion(long version, int... pendingCalls) {
        Set<Floor> calls = Arrays.stream(pendingCalls)
                .mapToObj(Floor::new)
                .collect(Collectors.toSet());
        return Elevator.builder()
                .carFloor(new Floor(1))
                .pendingCalls(calls)
                .version(version)
                .build();
    }

    private static OptimisticLockingError conflict() {
        return new OptimisticLockingError("The elevator is no longer at that version", null);
    }

}
