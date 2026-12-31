package com.github.elevator.core.model.elevator;

import lombok.Value;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

import static com.github.elevator.core.model.elevator.ElevatorFixtures.applied;
import static com.github.elevator.core.model.elevator.ElevatorFixtures.elevatorAtRest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Every way the elevator can come to stand, starting from how it starts, with the two
 * things which can happen to it: a person calls from a floor, or the transition which is
 * due is applied. Then, of every one of them, what must always be true.
 *
 * <p>Time is left out. What an elevator does next depends on whether its wait is over,
 * not on what time it is, so two elevators which differ only by their instants behave the
 * same and count as one. That leaves several hundred, and no port to mock: the model is
 * checked as plain values.
 */
class ElevatorReachableStatesTest {

    static final Instant SOME_INSTANT = Instant.parse("2026-01-01T12:00:00Z");

    /*
        Serving a call takes four transitions at most: start, stop, open, close. Passing
        floors adds at most one sweep up and one down. Thirty is more than that comes to,
        and far less than a car going back and forth for ever.
     */
    static final int MORE_TRANSITIONS_THAN_COMING_TO_REST_TAKES = 30;

    static final Map<Standing, Elevator> REACHED = everyWayTheElevatorCanStand();

    /*
        Five floors, three situations, two directions, thirty-two sets of calls: 960 ways
        to write the state down. Not all can be reached: a car stopped at the highest floor
        came up, and a moving car has something ahead of it. The bounds only say that the
        search went somewhere and stayed within what can be written.
     */
    @Test
    void theElevatorCanStandInSeveralHundredWays() {
        int waysItsStateCouldBeWritten = 5 * 3 * 2 * 32;

        assertThat(REACHED).hasSizeBetween(500, waysItsStateCouldBeWritten);
    }

    /*
        No ride is left unfinished with nothing to finish it. At rest, the person can act:
        they can call. Everywhere else the elevator acts by itself, as soon as its wait is
        over.
     */
    @Test
    void whereverTheElevatorStandsItIsAtRestOrATransitionComesDue() {
        assertThat(REACHED.values()).allSatisfy(elevator -> {
            if (isAtRest(elevator)) {
                assertThat(elevator.transitionDueAt(SOME_INSTANT.plus(Duration.ofDays(1)))).isEmpty();
            } else {
                assertThat(elevator.transitionDueAt(onceItsWaitIsOver(elevator))).isPresent();
            }
        });
    }

    /*
        Stronger than the above: the elevator does not only keep doing something, it gets
        done. Whatever is pending is served, and the car does not go back and forth
        between two floors.
     */
    @Test
    void leftAloneTheElevatorServesWhateverIsPendingAndComesToRest() {
        assertThat(REACHED.values()).allSatisfy(elevator -> {
            Elevator current = elevator;
            int transitions = 0;
            Optional<Elevator> next = afterWhatComesDue(current);
            while (next.isPresent()) {
                current = next.get();
                assertThat(++transitions)
                        .as("transitions without coming to rest")
                        .isLessThan(MORE_TRANSITIONS_THAN_COMING_TO_REST_TAKES);
                next = afterWhatComesDue(current);
            }
            assertThat(isAtRest(current)).isTrue();
        });
    }

    /*
        Only opening the doors at a floor serves what is pending there. No other
        transition makes anything pending go away, and none adds to it.
     */
    @Test
    void nothingPendingGoesAwayExceptAtTheFloorWhereTheDoorsOpen() {
        assertThat(REACHED.values()).allSatisfy(elevator -> {
            Instant now = onceItsWaitIsOver(elevator);
            elevator.transitionDueAt(now).ifPresent(due -> {
                Set<Floor> expected = new HashSet<>(elevator.getPendingCalls());
                if (due == Transition.OPEN_DOORS) {
                    expected.remove(elevator.getCarFloor());
                }
                assertThat(applied(due, elevator, now).getPendingCalls()).isEqualTo(expected);
            });
        });
    }

    @Test
    void whereverTheElevatorStandsItAcceptsTheTransitionWhichIsDueAndNoOther() {
        assertThat(REACHED.values()).allSatisfy(elevator -> {
            Instant now = onceItsWaitIsOver(elevator);
            Optional<Transition> due = elevator.transitionDueAt(now);
            for (Transition transition : Transition.values()) {
                if (due.equals(Optional.of(transition))) {
                    applied(transition, elevator, now);
                } else {
                    assertThatThrownBy(() -> applied(transition, elevator, now))
                            .isInstanceOf(TransitionNotDueError.class);
                }
            }
        });
    }

    /*
        Every elevator here was built by the constructor, which refuses a car moving with
        nothing pending ahead of it. So the car never left the five floors on the way: this
        states it once, in the open.
     */
    @Test
    void aMovingCarAlwaysHasAFloorToArriveAt() {
        assertThat(REACHED.values())
                .filteredOn(elevator -> elevator.getSituation() instanceof Situation.Moving)
                .isNotEmpty()
                .allSatisfy(elevator -> assertThat(elevator.nextFloor().getNumber())
                        .isBetween(Floor.LOWEST, Floor.HIGHEST));
    }

    /**
     * How an elevator stands, with the time left out: which situation, not since when.
     */
    @Value
    static class Standing {

        Floor carFloor;
        Class<? extends Situation> situation;
        Direction direction;
        Set<Floor> pendingCalls;

        static Standing of(Elevator elevator) {
            return new Standing(elevator.getCarFloor(), elevator.getSituation().getClass(),
                    elevator.getDirection(), elevator.getPendingCalls());
        }

    }

    private static Map<Standing, Elevator> everyWayTheElevatorCanStand() {
        Map<Standing, Elevator> reached = new LinkedHashMap<>();
        Deque<Elevator> toVisit = new ArrayDeque<>();

        Elevator asItStarts = elevatorAtRest().build();
        reached.put(Standing.of(asItStarts), asItStarts);
        toVisit.add(asItStarts);

        while (!toVisit.isEmpty()) {
            Elevator elevator = toVisit.remove();

            List<Elevator> next = new ArrayList<>();
            // the person: a call from any floor, whatever the elevator is doing
            for (int floor = Floor.LOWEST; floor <= Floor.HIGHEST; floor++) {
                next.add(elevator.registerCall(new Floor(floor)));
            }
            // the clock: the transition which comes due
            afterWhatComesDue(elevator).ifPresent(next::add);

            for (Elevator reachedNow : next) {
                if (reached.putIfAbsent(Standing.of(reachedNow), reachedNow) == null) {
                    toVisit.add(reachedNow);
                }
            }
        }
        return reached;
    }

    private static Optional<Elevator> afterWhatComesDue(Elevator elevator) {
        Instant now = onceItsWaitIsOver(elevator);
        return elevator.transitionDueAt(now).map(due -> applied(due, elevator, now));
    }

    /*
        The instant from which the elevator no longer waits for the time: the arrival of
        a moving car, the end of the dwell of open doors. A car stopped with its doors
        closed waits for no instant, and any will do.
     */
    private static Instant onceItsWaitIsOver(Elevator elevator) {
        return switch (elevator.getSituation()) {
            case Situation.Moving moving -> moving.getArrival();
            case Situation.StoppedDoorsOpen open -> open.getSince().plus(Elevator.DWELL_TIME);
            case Situation.StoppedDoorsClosed _ -> SOME_INSTANT;
        };
    }

    private static boolean isAtRest(Elevator elevator) {
        return elevator.getSituation() == Situation.StoppedDoorsClosed.STOPPED_DOORS_CLOSED
                && elevator.getPendingCalls().isEmpty();
    }

}
