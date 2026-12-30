package com.github.elevator.core.usecase.ride;

/**
 * A person takes an elevator ride. Each method is one step the person takes; none returns
 * anything, and every outcome is presented.
 */
public interface PersonTakesElevatorRideInputPort {

    /**
     * The person walks up to the elevator and sees it as it stands. Not a step of the
     * scenario: it is what opening the page amounts to.
     */
    void personWalksUpToElevator();

    /**
     * Step 1: the person calls the elevator from a floor. The call is registered as
     * pending, and one which is pending already stays as it is. The car does not start
     * here: that is for "clock ticks".
     *
     * <p>Registering a call changes the elevator, which somebody else may be changing
     * too. A call which loses to another change is made again on the elevator as it is
     * then, a few times, before the person is told that it was not registered.
     *
     * @param floor the number of the floor the call is made from
     */
    void personCallsElevator(int floor);

}
