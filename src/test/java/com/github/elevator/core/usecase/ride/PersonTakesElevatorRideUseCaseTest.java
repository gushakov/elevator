package com.github.elevator.core.usecase.ride;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.model.elevator.Situation;
import com.github.elevator.core.model.elevator.Transition;
import com.github.elevator.core.port.concurrency.OptimisticLockingError;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.persistence.PersistenceOperationsError;
import com.github.elevator.core.port.time.TimeOperationsOutputPort;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;

import static com.github.elevator.core.model.elevator.Elevator.DWELL_TIME;
import static com.github.elevator.core.model.elevator.ElevatorFixtures.*;
import static com.github.elevator.core.usecase.TransactionPortStubs.runActionsInline;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PersonTakesElevatorRideUseCaseTest {

    static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");

    @Mock
    PersonTakesElevatorRidePresenterOutputPort presenter;

    @Mock
    PersistenceGatewayOutputPort gatewayOps;

    @Mock
    TransactionOperationsOutputPort txOps;

    @Mock
    TimeOperationsOutputPort timeOps;

    PersonTakesElevatorRideInputPort useCase;

    /*
        The clock is stubbed for every test, also for the few in which nobody reads it:
        which they are is asserted where it matters, not left to an unused stub.
     */
    @BeforeEach
    void setUp() {
        lenient().when(timeOps.currentTime()).thenReturn(NOW);
        useCase = new PersonTakesElevatorRideUseCase(presenter, gatewayOps, txOps, timeOps);
    }

    // person walks up to the elevator

    @Test
    void walkingUpToTheElevatorPresentsItAsItStandsNow() {
        Elevator elevator = elevatorAtVersion(3, 2, 4);
        when(gatewayOps.loadElevator()).thenReturn(elevator);

        useCase.personWalksUpToElevator();

        verify(presenter).presentElevatorAsItStands(same(elevator), eq(NOW));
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

    // person calls the elevator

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
        inOrder.verify(presenter).presentCallPending(same(stored), eq(NOW));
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

        verify(presenter).presentCallPending(same(elevator), eq(NOW));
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
        verify(presenter).presentCallPending(same(stored), eq(NOW));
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
        verify(presenter).presentCallPending(same(withTheCall), eq(NOW));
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
        verifyNoInteractions(timeOps);
    }

    // clock ticks

    @Test
    void aTickOnWhichNothingIsDuePresentsThatAndOpensNoTransaction() {
        when(gatewayOps.loadElevator()).thenReturn(elevatorAtVersion(3));

        useCase.clockTicks();

        verify(presenter).presentNothingDue();
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps);
        verify(gatewayOps, never()).saveElevator(any());
    }

    /*
        The same path for each of the five steps of the system: the elevator is asked what
        is due at the time which was read, that transition is applied and saved in the
        transaction, and the step is presented with the elevator as it is stored.
     */
    @ParameterizedTest
    @EnumSource(Transition.class)
    void aTickAppliesTheTransitionWhichIsDueSavesTheElevatorThenPresentsTheStepAsItIsStored(Transition due) {
        runActionsInline(txOps);
        Elevator loaded = elevatorWithDue(due);
        Elevator changed = applied(due, loaded, NOW);
        Elevator stored = atVersion(changed, loaded.getVersion() + 1);
        when(gatewayOps.loadElevator()).thenReturn(loaded);
        when(gatewayOps.saveElevator(any())).thenReturn(stored);

        useCase.clockTicks();

        InOrder inOrder = inOrder(timeOps, gatewayOps, txOps, presenter);
        inOrder.verify(timeOps).currentTime();
        inOrder.verify(gatewayOps).loadElevator();
        inOrder.verify(txOps).doInTransactionWithResult(any(), any());
        inOrder.verify(gatewayOps).saveElevator(any());
        verifyPresented(inOrder.verify(presenter), due, stored);
        verifyNoMoreInteractions(presenter);

        // what is saved is the loaded elevator after the transition, at the version it was loaded at
        Elevator saved = savedElevators(1).getFirst();
        assertThat(saved).isEqualTo(changed);
        assertThat(saved.getVersion()).isEqualTo(loaded.getVersion());

        // the clock is read once: what is due and what is presented go by the same time
        verify(timeOps, times(1)).currentTime();
    }

    /*
        Between the load and the save a person called. The tick does not try again: the
        next tick is a moment away.
     */
    @Test
    void aTickWhichLosesAVersionConflictGivesUpAndPresentsTheTransitionAsDeferred() {
        runActionsInline(txOps);
        when(gatewayOps.loadElevator()).thenReturn(elevatorWithDue(Transition.START_CAR));
        when(gatewayOps.saveElevator(any())).thenThrow(conflict());

        useCase.clockTicks();

        verify(presenter).presentTransitionDeferred(Transition.START_CAR);
        verifyNoMoreInteractions(presenter);
        verify(gatewayOps, times(1)).loadElevator();
        verify(gatewayOps, times(1)).saveElevator(any());
    }

    @Test
    void aTickWritesNothingOutsideTheTransaction() {
        // the transaction port is left unstubbed: no block ever runs
        when(gatewayOps.loadElevator()).thenReturn(elevatorWithDue(Transition.START_CAR));

        useCase.clockTicks();

        verify(txOps).doInTransactionWithResult(any(), any());
        verify(gatewayOps, never()).saveElevator(any());
    }

    /*
        A tick which fails is not presented as the failure of something the person did:
        the same failure is about to be presented again, by the next tick.
     */
    @Test
    void aTickWhichCannotLoadTheElevatorPresentsOnlyThatItFailed() {
        PersistenceOperationsError fault = new PersistenceOperationsError("Cannot load the elevator");
        when(gatewayOps.loadElevator()).thenThrow(fault);

        useCase.clockTicks();

        verify(presenter).presentTickFailed(fault);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void aFaultInsideTheTransactionOfATickPresentsOnlyThatItFailed() {
        runActionsInline(txOps);
        PersistenceOperationsError fault = new PersistenceOperationsError("Cannot save the elevator");
        when(gatewayOps.loadElevator()).thenReturn(elevatorWithDue(Transition.OPEN_DOORS));
        when(gatewayOps.saveElevator(any())).thenThrow(fault);

        useCase.clockTicks();

        verify(presenter).presentTickFailed(fault);
        verifyNoMoreInteractions(presenter);
    }

    private static void verifyPresented(PersonTakesElevatorRidePresenterOutputPort presenter, Transition step,
                                        Elevator stored) {
        switch (step) {
            case START_CAR -> presenter.presentCarStarted(same(stored), eq(NOW));
            case PASS_FLOOR -> presenter.presentFloorPassed(same(stored), eq(NOW));
            case STOP_CAR -> presenter.presentCarStopped(same(stored), eq(NOW));
            case OPEN_DOORS -> presenter.presentDoorsOpened(same(stored), eq(NOW));
            case CLOSE_DOORS -> presenter.presentDoorsClosed(same(stored), eq(NOW));
        }
    }

    /*
        An elevator at version 3 for which this transition, and so no other, is due at NOW.
     */
    private static Elevator elevatorWithDue(Transition transition) {
        Elevator.ElevatorBuilder elevator = elevatorAtRest().version(3);
        return switch (transition) {
            case START_CAR -> elevator.pendingCalls(floors(4)).build();
            case PASS_FLOOR -> elevator.situation(new Situation.Moving(NOW)).pendingCalls(floors(4)).build();
            case STOP_CAR -> elevator.situation(new Situation.Moving(NOW)).pendingCalls(floors(2)).build();
            case OPEN_DOORS -> elevator.pendingCalls(floors(1)).build();
            case CLOSE_DOORS -> elevator.situation(new Situation.StoppedDoorsOpen(NOW.minus(DWELL_TIME))).build();
        };
    }

    private List<Elevator> savedElevators(int times) {
        ArgumentCaptor<Elevator> saved = ArgumentCaptor.forClass(Elevator.class);
        verify(gatewayOps, times(times)).saveElevator(saved.capture());
        return saved.getAllValues();
    }

    private static Elevator elevatorAtVersion(long version, int... pendingCalls) {
        return elevatorAtRest()
                .pendingCalls(floors(pendingCalls))
                .version(version)
                .build();
    }

    private static OptimisticLockingError conflict() {
        return new OptimisticLockingError("The elevator is no longer at that version", null);
    }

}
