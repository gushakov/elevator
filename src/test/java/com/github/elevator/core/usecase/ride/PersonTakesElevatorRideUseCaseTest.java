package com.github.elevator.core.usecase.ride;

import com.github.elevator.core.model.Floor;
import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.persistence.PersistenceOperationsError;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Set;

import static com.github.elevator.core.usecase.TransactionPortStubs.runActionsInline;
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
        Set<Floor> pendingCalls = Set.of(new Floor(2), new Floor(4));
        when(gatewayOps.loadPendingCalls()).thenReturn(pendingCalls);

        useCase.personWalksUpToElevator();

        verify(presenter).presentElevatorAsItStands(pendingCalls);
        verifyNoMoreInteractions(presenter);
        verifyNoInteractions(txOps);
    }

    @Test
    void walkingUpToAnElevatorWhoseStateCannotBeLoadedPresentsOnlyTheError() {
        PersistenceOperationsError fault = new PersistenceOperationsError("Cannot load the pending calls", null);
        when(gatewayOps.loadPendingCalls()).thenThrow(fault);

        useCase.personWalksUpToElevator();

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void callingTheElevatorRegistersTheCallThenPresentsItAsPending() {
        runActionsInline(txOps);

        useCase.personCallsElevator(4);

        InOrder inOrder = inOrder(txOps, gatewayOps, presenter);
        inOrder.verify(txOps).doInTransaction(any());
        inOrder.verify(gatewayOps).registerPendingCall(new Floor(4));
        inOrder.verify(presenter).presentCallPending(new Floor(4));
        verifyNoMoreInteractions(presenter);
    }

    @Test
    void callingTheElevatorWritesNothingOutsideTheTransaction() {
        // the transaction port is left unstubbed: the block never runs

        useCase.personCallsElevator(4);

        verify(txOps).doInTransaction(any());
        verifyNoInteractions(gatewayOps);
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
        PersistenceOperationsError fault = new PersistenceOperationsError("Cannot register the pending call", null);
        doThrow(fault).when(gatewayOps).registerPendingCall(new Floor(4));

        useCase.personCallsElevator(4);

        verify(presenter).presentError(fault);
        verifyNoMoreInteractions(presenter);
    }

}
