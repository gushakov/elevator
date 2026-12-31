package com.github.elevator.core.usecase.ride;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.model.elevator.Transition;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.time.TimeOperationsOutputPort;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.util.Optional;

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
    TimeOperationsOutputPort timeOps;

    /*
        An interaction of the person decides nothing by the time. It reads the time when it
        presents, and for that alone: the car may be moving, and how long it still has to
        go depends on when the elevator is shown.
     */
    @Override
    public void personWalksUpToElevator() {
        try {

            Elevator elevator = gatewayOps.loadElevator();

            presenter.presentElevatorAsItStands(elevator, timeOps.currentTime());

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
                    presenter.presentCallPending(elevator, timeOps.currentTime());
                    return;
                }

                Elevator called = elevator.registerCall(floor);

                Registration registration = txOps.doInTransactionWithResult(
                        () -> new Registered(gatewayOps.saveElevator(called)),
                        Lost.TO_ANOTHER_CHANGE);

                // the call is committed: it is pending in the elevator as it is stored
                if (registration instanceof Registered registered) {
                    presenter.presentCallPending(registered.getElevator(), timeOps.currentTime());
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
        The steps of the system. None is chosen here: the elevator says which transition is
        due, and it is the same question on every tick. What belongs to the use case is the
        tick as an interaction: the time is read once, at most one transition is applied,
        in one transaction, and exactly one outcome is presented, whichever way it went.
     */
    @Override
    public void clockTicks() {
        try {

            // the one reading of the clock: what is due, the instants written and the
            // time left which is presented all follow from it
            Instant now = timeOps.currentTime();

            Elevator elevator = gatewayOps.loadElevator();

            Optional<Transition> due = elevator.transitionDueAt(now);

            // on most ticks nothing is due, and nothing is written
            if (due.isEmpty()) {
                presenter.presentNothingDue();
                return;
            }
            Transition transition = due.get();

            Elevator changed = switch (transition) {
                // steps 2 and 9: starts the car towards what is pending
                case START_CAR -> elevator.startCar(now);
                // steps 3 and 10: the car reaches the next floor; nothing is pending there, it continues
                case PASS_FLOOR -> elevator.passFloor(now);
                // steps 4 and 11: the car reaches the next floor; something is pending there, it stops
                case STOP_CAR -> elevator.stopCar(now);
                // steps 5 and 12: opens the doors; what was pending at the floor is served
                case OPEN_DOORS -> elevator.openDoors(now);
                // steps 8 and 14: closes the doors
                case CLOSE_DOORS -> elevator.closeDoors(now);
            };

            Application application = txOps.doInTransactionWithResult(
                    () -> new Applied(gatewayOps.saveElevator(changed)),
                    Deferred.TO_THE_NEXT_TICK);

            /*
                The elevator changed between the load and the save. A tick does not try
                again: the next one is a moment away, and decides on the elevator as it is
                then, where something else may be due.
             */
            if (!(application instanceof Applied applied)) {
                presenter.presentTransitionDeferred(transition);
                return;
            }

            // the transition is committed: each step of the system is presented as what it is
            Elevator stored = applied.getElevator();
            switch (transition) {
                case START_CAR -> presenter.presentCarStarted(stored, now);
                case PASS_FLOOR -> presenter.presentFloorPassed(stored, now);
                case STOP_CAR -> presenter.presentCarStopped(stored, now);
                case OPEN_DOORS -> presenter.presentDoorsOpened(stored, now);
                case CLOSE_DOORS -> presenter.presentDoorsClosed(stored, now);
            }

        } catch (Exception e) {
            presenter.presentTickFailed(e);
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

    /*
        How the transaction of a tick can end: the transition is applied, or it is left to
        the next tick. It never leaves "clock ticks".
     */
    private sealed interface Application {
    }

    @Value
    private static class Applied implements Application {
        Elevator elevator;
    }

    private enum Deferred implements Application {
        TO_THE_NEXT_TICK
    }

}
