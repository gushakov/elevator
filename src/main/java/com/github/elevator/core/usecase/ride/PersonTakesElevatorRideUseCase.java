package com.github.elevator.core.usecase.ride;

import com.github.elevator.core.model.Floor;
import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

import java.util.Set;

/*
    No interaction asserts its actor: the demo has no security port, and the elevator
    cannot know who is standing in front of it.
 */
@RequiredArgsConstructor
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class PersonTakesElevatorRideUseCase implements PersonTakesElevatorRideInputPort {

    PersonTakesElevatorRidePresenterOutputPort presenter;
    PersistenceGatewayOutputPort gatewayOps;
    TransactionOperationsOutputPort txOps;

    @Override
    public void personWalksUpToElevator() {
        try {

            Set<Floor> pendingCalls = gatewayOps.loadPendingCalls();

            presenter.presentElevatorAsItStands(pendingCalls);

        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

    @Override
    public void personCallsElevator(int floorArg) {
        try {

            Floor floor;
            try {
                floor = new Floor(floorArg);
            } catch (InvalidDomainObjectError e) {
                presenter.presentInvalidParametersError(e);
                return;
            }

            // a call which is pending already stays as it is: there is one path, not two
            txOps.doInTransaction(() -> gatewayOps.registerPendingCall(floor));

            // the call is committed: it is pending, whoever registered it first
            presenter.presentCallPending(floor);

        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

}
