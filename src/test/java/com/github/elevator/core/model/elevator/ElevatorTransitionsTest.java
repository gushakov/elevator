package com.github.elevator.core.model.elevator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;

import static com.github.elevator.core.model.elevator.Elevator.DWELL_TIME;
import static com.github.elevator.core.model.elevator.Elevator.TRAVEL_TIME;
import static com.github.elevator.core.model.elevator.ElevatorFixtures.*;
import static com.github.elevator.core.model.elevator.Situation.StoppedDoorsClosed.STOPPED_DOORS_CLOSED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The transitions, one row of their table at a time: when each is due, what it changes,
 * and that it refuses when it is not due.
 */
class ElevatorTransitionsTest {

    static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");
    static final Duration A_MOMENT = Duration.ofMillis(100);

    // moving

    @Test
    void whileTheCarHasNotArrivedNothingIsDue() {
        Elevator moving = movingUpFromFloorOne(NOW.plus(TRAVEL_TIME), 4);

        assertThat(moving.transitionDueAt(NOW)).isEmpty();
        assertThat(moving.transitionDueAt(NOW.plus(TRAVEL_TIME).minusMillis(1))).isEmpty();
    }

    @Test
    void aCarWhichArrivesWhereNothingIsPendingPassesTheFloor() {
        Instant arrival = NOW;
        Elevator moving = movingUpFromFloorOne(arrival, 4);

        assertThat(moving.transitionDueAt(arrival)).contains(Transition.PASS_FLOOR);

        Elevator passed = moving.passFloor(arrival);

        assertThat(passed.getCarFloor()).isEqualTo(new Floor(2));
        assertThat(passed.getSituation()).isEqualTo(new Situation.Moving(arrival.plus(TRAVEL_TIME)));
        assertThat(passed.getDirection()).isEqualTo(Direction.UP);
        assertThat(passed.getPendingCalls()).isEqualTo(floors(4));
        assertThat(passed.getVersion()).isEqualTo(moving.getVersion());
    }

    @Test
    void aCarWhichArrivesWhereSomethingIsPendingStopsWithItsDoorsClosedAndTheCallStillPending() {
        Instant arrival = NOW;
        Elevator moving = elevatorAtRest()
                .carFloor(new Floor(3))
                .situation(new Situation.Moving(arrival))
                .pendingCalls(floors(4))
                .build();

        assertThat(moving.transitionDueAt(arrival)).contains(Transition.STOP_CAR);

        Elevator stopped = moving.stopCar(arrival);

        assertThat(stopped.getCarFloor()).isEqualTo(new Floor(4));
        assertThat(stopped.getSituation()).isEqualTo(STOPPED_DOORS_CLOSED);
        assertThat(stopped.getDirection()).isEqualTo(Direction.UP);
        assertThat(stopped.getPendingCalls()).isEqualTo(floors(4));
        assertThat(stopped.getVersion()).isEqualTo(moving.getVersion());
    }

    /*
        A call from the floor the car has just left is behind it. It does not stop the car
        at the next floor.
     */
    @Test
    void aCallFromTheFloorTheCarHasLeftDoesNotStopItAtTheNext() {
        Elevator moving = movingUpFromFloorOne(NOW, 1, 4);

        assertThat(moving.transitionDueAt(NOW)).contains(Transition.PASS_FLOOR);
    }

    // stopped, doors open

    @Test
    void whileTheDoorsHaveBeenOpenForLessThanTheDwellTimeNothingIsDue() {
        Elevator open = withDoorsOpenSince(NOW, 2);

        assertThat(open.transitionDueAt(NOW)).isEmpty();
        assertThat(open.transitionDueAt(NOW.plus(DWELL_TIME).minusMillis(1))).isEmpty();
    }

    @Test
    void doorsWhichHaveBeenOpenForTheDwellTimeClose() {
        Elevator open = withDoorsOpenSince(NOW, 2);
        Instant later = NOW.plus(DWELL_TIME);

        assertThat(open.transitionDueAt(later)).contains(Transition.CLOSE_DOORS);

        Elevator closed = open.closeDoors(later);

        assertThat(closed.getSituation()).isEqualTo(STOPPED_DOORS_CLOSED);
        assertThat(closed.getCarFloor()).isEqualTo(open.getCarFloor());
        assertThat(closed.getDirection()).isEqualTo(open.getDirection());
        assertThat(closed.getPendingCalls()).isEqualTo(floors(2));
        assertThat(closed.getVersion()).isEqualTo(open.getVersion());
    }

    /*
        The doors close by time alone. A call from the floor where they stand open is
        registered like any other, and does not hold them.
     */
    @Test
    void aCallFromTheFloorWhereTheDoorsStandOpenDoesNotHoldThem() {
        Elevator open = withDoorsOpenSince(NOW).registerCall(new Floor(1));

        assertThat(open.transitionDueAt(NOW.plus(A_MOMENT))).isEmpty();
        assertThat(open.transitionDueAt(NOW.plus(DWELL_TIME))).contains(Transition.CLOSE_DOORS);
    }

    // stopped, doors closed

    @Test
    void aStoppedCarOpensItsDoorsForWhatIsPendingAtItsFloorAndServesIt() {
        Elevator stopped = elevatorAtRest().carFloor(new Floor(4)).pendingCalls(floors(2, 4)).build();

        assertThat(stopped.transitionDueAt(NOW)).contains(Transition.OPEN_DOORS);

        Elevator open = stopped.openDoors(NOW);

        assertThat(open.getSituation()).isEqualTo(new Situation.StoppedDoorsOpen(NOW));
        assertThat(open.getPendingCalls()).isEqualTo(floors(2));
        assertThat(open.getCarFloor()).isEqualTo(new Floor(4));
        assertThat(open.getDirection()).isEqualTo(stopped.getDirection());
        assertThat(open.getVersion()).isEqualTo(stopped.getVersion());
    }

    @Test
    void aStoppedCarStartsTowardsWhatIsPendingElsewhereAndArrivesOneTravelTimeLater() {
        Elevator stopped = elevatorAtRest().pendingCalls(floors(4)).build();

        assertThat(stopped.transitionDueAt(NOW)).contains(Transition.START_CAR);

        Elevator started = stopped.startCar(NOW);

        assertThat(started.getSituation()).isEqualTo(new Situation.Moving(NOW.plus(TRAVEL_TIME)));
        assertThat(started.getDirection()).isEqualTo(Direction.UP);
        assertThat(started.getCarFloor()).isEqualTo(new Floor(1));
        assertThat(started.getPendingCalls()).isEqualTo(floors(4));
        assertThat(started.getVersion()).isEqualTo(stopped.getVersion());
    }

    @Test
    void aStoppedCarWithNothingPendingHasNothingDueHoweverLongItWaits() {
        Elevator atRest = elevatorAtRest().build();

        assertThat(atRest.transitionDueAt(NOW)).isEmpty();
        assertThat(atRest.transitionDueAt(NOW.plus(Duration.ofDays(1)))).isEmpty();
    }

    // the direction

    /*
        The car keeps its direction while something is pending beyond it that way, and
        reverses otherwise. Nearest first would make it go back and forth.
     */
    @ParameterizedTest(name = "at floor 3 heading {0} with calls from {1}: starts {2}")
    @CsvSource({
            "UP,   5,     UP",
            "UP,   1;5,   UP",
            "UP,   2;5,   UP",
            "UP,   1,     DOWN",
            "UP,   1;2,   DOWN",
            "DOWN, 1,     DOWN",
            "DOWN, 1;5,   DOWN",
            "DOWN, 2;4,   DOWN",
            "DOWN, 5,     UP",
            "DOWN, 4;5,   UP"
    })
    void theCarKeepsItsDirectionWhileSomethingIsPendingBeyondItThatWay(Direction heading, String calls,
                                                                        Direction expected) {
        int[] from = Arrays.stream(calls.split(";")).mapToInt(Integer::parseInt).toArray();
        Elevator stopped = elevatorAtRest()
                .carFloor(new Floor(3))
                .direction(heading)
                .pendingCalls(floors(from))
                .build();

        assertThat(stopped.startCar(NOW).getDirection()).isEqualTo(expected);
    }

    // the timing

    /*
        The car is noticed at a floor a little after it arrived there. The next arrival is
        counted from when it arrived, so the lateness does not add up from floor to floor.
     */
    @Test
    void aFloorPassedALittleLateDoesNotDelayTheNextArrival() {
        Instant arrival = NOW;
        Elevator moving = movingUpFromFloorOne(arrival, 4);

        Elevator passed = moving.passFloor(arrival.plus(A_MOMENT));

        assertThat(passed.getSituation()).isEqualTo(new Situation.Moving(arrival.plus(TRAVEL_TIME)));
    }

    /*
        After a pause longer than a travel time (a breakpoint, a restart), an arrival
        counted from the previous one would be in the past already, and the car would jump
        one floor per tick until it had caught up.
     */
    @Test
    void aFloorPassedMoreThanATravelTimeLateCountsTheNextArrivalFromNow() {
        Instant arrival = NOW;
        Elevator moving = movingUpFromFloorOne(arrival, 4);
        Instant muchLater = arrival.plus(TRAVEL_TIME).plus(A_MOMENT);

        Elevator passed = moving.passFloor(muchLater);

        assertThat(passed.getSituation()).isEqualTo(new Situation.Moving(muchLater.plus(TRAVEL_TIME)));
        assertThat(passed.transitionDueAt(muchLater)).isEmpty();
    }

    @Test
    void aFloorPassedExactlyATravelTimeLateCountsTheNextArrivalFromNowToo() {
        Instant arrival = NOW;
        Elevator moving = movingUpFromFloorOne(arrival, 4);
        Instant aTravelTimeLater = arrival.plus(TRAVEL_TIME);

        Elevator passed = moving.passFloor(aTravelTimeLater);

        assertThat(passed.transitionDueAt(aTravelTimeLater)).isEmpty();
    }

    // refusing

    /*
        Each elevator below has exactly one transition due at NOW. Asked for any other, it
        refuses.
     */
    static final Map<Transition, Elevator> WITH_DUE = Map.of(
            Transition.START_CAR, elevatorAtRest().pendingCalls(floors(4)).build(),
            Transition.PASS_FLOOR, movingUpFromFloorOne(NOW, 4),
            Transition.STOP_CAR, movingUpFromFloorOne(NOW, 2),
            Transition.OPEN_DOORS, elevatorAtRest().pendingCalls(floors(1)).build(),
            Transition.CLOSE_DOORS, withDoorsOpenSince(NOW.minus(DWELL_TIME)));

    @ParameterizedTest
    @EnumSource(Transition.class)
    void anElevatorAcceptsTheTransitionWhichIsDueAndRefusesEveryOther(Transition due) {
        Elevator elevator = WITH_DUE.get(due);

        assertThat(elevator.transitionDueAt(NOW)).contains(due);
        for (Transition transition : Transition.values()) {
            if (transition == due) {
                assertThat(applied(transition, elevator, NOW)).isNotEqualTo(elevator);
            } else {
                assertThatThrownBy(() -> applied(transition, elevator, NOW))
                        .isInstanceOf(TransitionNotDueError.class)
                        .hasMessageContaining(transition.name());
            }
        }
    }

    @ParameterizedTest
    @EnumSource(Transition.class)
    void anElevatorForWhichNothingIsDueRefusesEveryTransition(Transition transition) {
        Elevator atRest = elevatorAtRest().build();
        Elevator notArrived = movingUpFromFloorOne(NOW.plus(A_MOMENT), 4);
        Elevator doorsJustOpened = withDoorsOpenSince(NOW);

        for (Elevator elevator : new Elevator[]{atRest, notArrived, doorsJustOpened}) {
            assertThatThrownBy(() -> applied(transition, elevator, NOW))
                    .isInstanceOf(TransitionNotDueError.class);
        }
    }

    private static Elevator movingUpFromFloorOne(Instant arrival, int... calls) {
        return elevatorAtRest()
                .situation(new Situation.Moving(arrival))
                .pendingCalls(floors(calls))
                .build();
    }

    private static Elevator withDoorsOpenSince(Instant since, int... calls) {
        return elevatorAtRest()
                .situation(new Situation.StoppedDoorsOpen(since))
                .pendingCalls(floors(calls))
                .build();
    }

}
