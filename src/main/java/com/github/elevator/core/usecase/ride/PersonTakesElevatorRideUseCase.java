package com.github.elevator.core.usecase.ride;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.experimental.FieldDefaults;

/*
    No interaction asserts its actor: the demo has no security port, and the elevator
    cannot know who is standing in front of it.
 */
@RequiredArgsConstructor
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
public class PersonTakesElevatorRideUseCase implements PersonTakesElevatorRideInputPort {

    /*
        How many times a call is attempted before the person is told that it was not
        registered. The person presses once: there is no next press to count on.
     */
    private static final int CALL_ATTEMPTS = 3;

    PersonTakesElevatorRidePresenterOutputPort presenter;
    PersistenceGatewayOutputPort gatewayOps;
    TransactionOperationsOutputPort txOps;

    @Override
    public void personWalksUpToElevator() {
        try {

            Elevator elevator = gatewayOps.loadElevator();

            presenter.presentElevatorAsItStands(elevator);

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

            for (int attempt = 1; attempt <= CALL_ATTEMPTS; attempt++) {

                Elevator elevator = gatewayOps.loadElevator();

                // a call which is pending already stays as it is: nothing is written
                if (elevator.hasPendingCallAt(floor)) {
                    presenter.presentCallPending(elevator);
                    return;
                }

                Elevator called = elevator.registerCall(floor);

                Registration registration = txOps.doInTransactionWithResult(
                        () -> new Registered(gatewayOps.saveElevator(called)),
                        Lost.TO_ANOTHER_CHANGE);

                // the call is committed: it is pending in the elevator as it is stored
                if (registration instanceof Registered registered) {
                    presenter.presentCallPending(registered.getElevator());
                    return;
                }

                /*
                    The elevator changed between the load and the save. The call is as
                    valid as it was, so it is decided again on the elevator as it is now.
                 */
            }

            presenter.presentCallNotRegistered(floor);

        } catch (Exception e) {
            presenter.presentError(e);
        }
    }

    /*
        How the transaction of one attempt to register a call can end. It never leaves
        "person calls the elevator".
     */
    private sealed interface Registration {
    }

    @Value
    private static class Registered implements Registration {
        Elevator elevator;
    }

    private enum Lost implements Registration {
        TO_ANOTHER_CHANGE
    }

}
