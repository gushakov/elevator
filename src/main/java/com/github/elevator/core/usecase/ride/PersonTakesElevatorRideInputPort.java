package com.github.elevator.core.usecase.ride;

/**
 * A person takes an elevator ride. Each method is a stimulus from outside the elevator:
 * the person does something, or the clock ticks. None returns anything, and every outcome
 * is presented.
 *
 * <p>The steps of the system have no method here. They are what a tick of the clock may
 * bring about, and show as the outcomes of {@link #clockTicks()}.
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

    /**
     * The clock ticks, and passes nothing. Every step of the system is carried out here:
     * starting the car, passing a floor, stopping, opening the doors, closing them. The
     * elevator says which one is due now, if any, and a tick carries out that one and no
     * other.
     *
     * <p>A tick changes the elevator, which a person may be changing too. A tick which
     * loses to another change gives up: the next tick decides again on the elevator as it
     * is then.
     */
    void clockTicks();

}
