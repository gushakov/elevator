package com.github.elevator.core.usecase.ride;

import com.github.elevator.core.model.elevator.Direction;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.model.elevator.Situation;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;
import com.github.elevator.core.usecase.InMemoryElevatorGateway;
import com.github.elevator.core.usecase.SettableClock;
import lombok.Value;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;

import static com.github.elevator.core.model.elevator.Elevator.DWELL_TIME;
import static com.github.elevator.core.model.elevator.Elevator.TRAVEL_TIME;
import static com.github.elevator.core.model.elevator.Situation.StoppedDoorsClosed.STOPPED_DOORS_CLOSED;
import static com.github.elevator.core.usecase.TransactionPortStubs.runActionsInline;
import static com.github.elevator.core.usecase.ride.RecordingPresenter.Outcome.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * The use case as it is written, played from its first step on: the person does something,
 * the clock runs, and what the system did in the meantime is looked at. The use case and
 * the model are the real ones. The store keeps the elevator in memory, and the clock shows
 * the time the test gives it.
 *
 * <p>The clock runs as the scheduled thread makes it run: a tick every 100 ms. Most ticks
 * find nothing due. What a test looks at is the steps of the system, in order, each with
 * the floor of the car.
 */
class PersonTakesElevatorRideScenarioTest {

    static final Duration A_TICK = Duration.ofMillis(100);

    InMemoryElevatorGateway gateway = new InMemoryElevatorGateway();
    SettableClock clock = new SettableClock();
    RecordingPresenter presenter = new RecordingPresenter();
    TransactionOperationsOutputPort txOps = mock(TransactionOperationsOutputPort.class);

    int ticks;

    @BeforeEach
    void setUp() {
        runActionsInline(txOps);
    }

    /*
        The main scenario, as far as it is written. The person is on floor 4 and the car at
        floor 1, stopped with its doors closed; nothing is pending.
     */
    @Test
    void thePersonCallsTheElevatorAndTheCarComesAndOpensItsDoors() {

        // 1. the person calls the elevator from their floor [4]
        assertThat(thePersonCallsFrom(4)).isEqualTo(CALL_PENDING);
        assertThat(elevator().getPendingCalls()).containsExactly(new Floor(4));

        // 2. the system starts the car towards the pending call [up]
        assertThat(theClockRunsFor(A_TICK)).containsExactly(carStarted(1));
        assertThat(elevator().getDirection()).isEqualTo(Direction.UP);
        assertThat(timeLeftAsLastPresented()).isEqualTo(TRAVEL_TIME);

        // 3. the car reaches the next floor; nothing is pending there, it continues [2, then 3]
        assertThat(theClockRunsFor(TRAVEL_TIME)).containsExactly(floorPassed(2));
        assertThat(timeLeftAsLastPresented()).isEqualTo(TRAVEL_TIME);
        assertThat(theClockRunsFor(TRAVEL_TIME)).containsExactly(floorPassed(3));

        // 4. the car reaches the next floor; a call is pending there, it stops [4]
        assertThat(theClockRunsFor(TRAVEL_TIME)).containsExactly(carStopped(4));
        assertThat(elevator().getSituation()).isEqualTo(STOPPED_DOORS_CLOSED);
        assertThat(elevator().getPendingCalls()).containsExactly(new Floor(4));

        // 5. the system opens the doors; the call is served
        assertThat(theClockRunsFor(A_TICK)).containsExactly(doorsOpened(4));
        assertThat(elevator().getSituation()).isInstanceOf(Situation.StoppedDoorsOpen.class);
        assertThat(elevator().getPendingCalls()).isEmpty();

        // 6 and 7, entering the car and selecting a destination, are not written yet

        // 8. the system closes the doors, once they have been open for the dwell time
        assertThat(theClockRunsFor(DWELL_TIME.minus(A_TICK))).isEmpty();
        assertThat(theClockRunsFor(A_TICK)).containsExactly(doorsClosed(4));

        // the car is stopped at the floor of the person with its doors closed; nothing is pending
        assertThat(theClockRunsFor(Duration.ofMinutes(1))).isEmpty();
        assertThat(elevator().getCarFloor()).isEqualTo(new Floor(4));
        assertThat(elevator().getSituation()).isEqualTo(STOPPED_DOORS_CLOSED);
        assertThat(elevator().getPendingCalls()).isEmpty();

        // of several hundred ticks, six wrote: the call was the seventh write
        assertThat(ticks).isGreaterThan(600);
        assertThat(gateway.saves()).isEqualTo(7);
    }

    // extensions

    /*
        The car moves floor by floor, and decides at each floor on the elevator as it is
        then. A call made while the car is under way needs no handling of its own.
     */
    @Test
    void aCallMadeAheadOfTheCarWhileItIsUnderWayStopsItThereFirst() {
        thePersonCallsFrom(4);
        assertThat(theClockRunsFor(A_TICK)).containsExactly(carStarted(1));

        // the car is between floors 1 and 2
        assertThat(thePersonCallsFrom(2)).isEqualTo(CALL_PENDING);

        assertThat(theClockRunsFor(Duration.ofMinutes(1))).containsExactly(
                carStopped(2), doorsOpened(2), doorsClosed(2),
                carStarted(2), floorPassed(3),
                carStopped(4), doorsOpened(4), doorsClosed(4));
        assertThat(elevator().getDirection()).isEqualTo(Direction.UP);
    }

    /*
        The car keeps going one way while something is pending beyond it that way, then
        reverses.
     */
    @Test
    void aCallMadeBehindTheCarIsServedOnceTheCarHasGoneAsFarAsItWasGoing() {
        thePersonCallsFrom(4);
        assertThat(theClockRunsFor(A_TICK.plus(TRAVEL_TIME))).containsExactly(carStarted(1), floorPassed(2));

        // the car is between floors 2 and 3: floor 1 is behind it
        thePersonCallsFrom(1);

        assertThat(theClockRunsFor(Duration.ofMinutes(1))).containsExactly(
                floorPassed(3),
                carStopped(4), doorsOpened(4), doorsClosed(4),
                carStarted(4), floorPassed(3), floorPassed(2),
                carStopped(1), doorsOpened(1), doorsClosed(1));
        assertThat(elevator().getDirection()).isEqualTo(Direction.DOWN);
    }

    @Test
    void aCallFromTheFloorWhereTheCarStandsOpensTheDoorsWithoutMovingIt() {
        thePersonCallsFrom(1);

        assertThat(theClockRunsFor(A_TICK)).containsExactly(doorsOpened(1));
        assertThat(theClockRunsFor(DWELL_TIME)).containsExactly(doorsClosed(1));
        assertThat(theClockRunsFor(Duration.ofMinutes(1))).isEmpty();
    }

    /*
        The call is registered like any other. The doors close by time alone, and the
        ordinary "opens the doors" serves it on the next tick.
     */
    @Test
    void aCallFromTheFloorWhereTheDoorsStandOpenClosesThenReopensThem() {
        thePersonCallsFrom(1);
        assertThat(theClockRunsFor(A_TICK)).containsExactly(doorsOpened(1));

        assertThat(thePersonCallsFrom(1)).isEqualTo(CALL_PENDING);
        assertThat(elevator().getPendingCalls()).containsExactly(new Floor(1));

        assertThat(theClockRunsFor(DWELL_TIME)).containsExactly(doorsClosed(1));
        assertThat(theClockRunsFor(A_TICK)).containsExactly(doorsOpened(1));
        assertThat(elevator().getPendingCalls()).isEmpty();
    }

    /*
        A floor is noticed on the first tick after the car arrived there. The next arrival
        stays where it was planned, so the car has less than a whole travel time left: the
        page is told so, and the lateness does not add up.
     */
    @Test
    void aFloorNoticedLateLeavesTheCarLessTimeToTheNextOne() {
        thePersonCallsFrom(4);
        assertThat(theClockRunsFor(A_TICK)).containsExactly(carStarted(1));
        Duration late = Duration.ofMillis(70);

        assertThat(theClockTicksAfter(TRAVEL_TIME.plus(late))).containsExactly(floorPassed(2));

        assertThat(timeLeftAsLastPresented()).isEqualTo(TRAVEL_TIME.minus(late));
        assertThat(theClockTicksAfter(TRAVEL_TIME.minus(late))).containsExactly(floorPassed(3));
        assertThat(timeLeftAsLastPresented()).isEqualTo(TRAVEL_TIME);
    }

    /*
        The clock stood still for ten seconds: a breakpoint, a machine which slept. The car
        does not make up for it by jumping a floor on every tick: it passes one floor, and
        takes a whole travel time to the next.
     */
    @Test
    void afterALongPauseTheCarPassesOneFloorAndGoesOnAtItsPace() {
        thePersonCallsFrom(5);
        assertThat(theClockRunsFor(A_TICK)).containsExactly(carStarted(1));

        assertThat(theClockTicksAfter(Duration.ofSeconds(10))).containsExactly(floorPassed(2));

        assertThat(timeLeftAsLastPresented()).isEqualTo(TRAVEL_TIME);
        assertThat(theClockRunsFor(TRAVEL_TIME.minus(A_TICK))).isEmpty();
        assertThat(theClockRunsFor(A_TICK)).containsExactly(floorPassed(3));
    }

    /*
        The person calls from floor 1, where the car stands, exactly between the load and
        the save of a tick which was about to start the car towards floor 4. The tick loses
        and gives up. It does not try again, and rightly so: on the elevator as it is now,
        starting the car is no longer what is due.
     */
    @Test
    void aTickWhichLosesToACallGivesUpAndTheNextTickDecidesAgain() {
        thePersonCallsFrom(4);
        gateway.afterNextLoad(() -> useCase().personCallsElevator(1));

        // the call is presented first: it is committed before the tick finds out that it lost
        assertThat(theClockRunsFor(A_TICK)).containsExactly(callPending(1), transitionDeferred());
        assertThat(elevator().getPendingCalls()).containsExactlyInAnyOrder(new Floor(1), new Floor(4));
        assertThat(elevator().getSituation()).isEqualTo(STOPPED_DOORS_CLOSED);

        assertThat(theClockRunsFor(A_TICK)).containsExactly(doorsOpened(1));
    }

    @Test
    void walkingUpToTheElevatorWhileTheCarIsUnderWayShowsTheTimeItHasLeftThen() {
        thePersonCallsFrom(4);
        theClockRunsFor(A_TICK);
        clock.advance(Duration.ofMillis(600));

        useCase().personWalksUpToElevator();

        assertThat(presenter.presented().getLast().getOutcome()).isEqualTo(ELEVATOR_AS_IT_STANDS);
        assertThat(timeLeftAsLastPresented()).isEqualTo(TRAVEL_TIME.minusMillis(600));
    }

    /**
     * A step of the system as it was presented, with the floor of the car in the elevator
     * which was presented with it.
     */
    @Value
    static class Step {
        RecordingPresenter.Outcome outcome;
        Integer carFloor;
    }

    private static Step callPending(int carFloor) {
        return new Step(CALL_PENDING, carFloor);
    }

    private static Step transitionDeferred() {
        return new Step(TRANSITION_DEFERRED, null);
    }

    private static Step carStarted(int fromFloor) {
        return new Step(CAR_STARTED, fromFloor);
    }

    private static Step floorPassed(int floor) {
        return new Step(FLOOR_PASSED, floor);
    }

    private static Step carStopped(int atFloor) {
        return new Step(CAR_STOPPED, atFloor);
    }

    private static Step doorsOpened(int atFloor) {
        return new Step(DOORS_OPENED, atFloor);
    }

    private static Step doorsClosed(int atFloor) {
        return new Step(DOORS_CLOSED, atFloor);
    }

    /*
        A use case holds nothing between two interactions: each gets a new one, as each
        request does.
     */
    private PersonTakesElevatorRideInputPort useCase() {
        return new PersonTakesElevatorRideUseCase(presenter, gateway, txOps, clock);
    }

    private Elevator elevator() {
        return gateway.stored();
    }

    private RecordingPresenter.Outcome thePersonCallsFrom(int floor) {
        int before = presenter.presented().size();
        useCase().personCallsElevator(floor);
        List<RecordingPresenter.Presented> during = presentedSince(before);
        assertThat(during).hasSize(1);
        return during.getFirst().getOutcome();
    }

    /*
        The clock runs as the scheduled thread makes it run. What comes back is what the
        system did in that time: every outcome of a tick but "nothing was due".
     */
    private List<Step> theClockRunsFor(Duration time) {
        int before = presenter.presented().size();
        for (long tick = 0; tick < time.dividedBy(A_TICK); tick++) {
            clock.advance(A_TICK);
            useCase().clockTicks();
            ticks++;
        }
        return stepsSince(before);
    }

    /*
        One tick, after a time during which there was none.
     */
    private List<Step> theClockTicksAfter(Duration time) {
        int before = presenter.presented().size();
        clock.advance(time);
        useCase().clockTicks();
        ticks++;
        return stepsSince(before);
    }

    private List<Step> stepsSince(int before) {
        return presentedSince(before).stream()
                .filter(presented -> presented.getOutcome() != NOTHING_DUE)
                .map(presented -> new Step(
                        presented.getOutcome(),
                        presented.getElevator() == null ? null : presented.getElevator().getCarFloor().getNumber()))
                .toList();
    }

    private List<RecordingPresenter.Presented> presentedSince(int before) {
        List<RecordingPresenter.Presented> all = presenter.presented();
        return all.subList(before, all.size());
    }

    /*
        The time the car has left, as whoever renders the last presentation works it out:
        from the elevator and the time which were presented together.
     */
    private Duration timeLeftAsLastPresented() {
        RecordingPresenter.Presented last = presenter.presented().stream()
                .filter(presented -> presented.getOutcome() != NOTHING_DUE)
                .reduce((earlier, later) -> later)
                .orElseThrow();
        return ((Situation.Moving) last.getElevator().getSituation()).timeLeftAt(last.getAsOf());
    }

}
