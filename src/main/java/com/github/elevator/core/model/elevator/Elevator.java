package com.github.elevator.core.model.elevator;

import com.github.elevator.core.model.InvalidDomainObjectError;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import static com.github.elevator.core.model.DomainValidation.notNull;

/**
 * The elevator: the one aggregate, stored under one version. Whatever an interaction
 * changes, it changes here: it loads the elevator, calls one method of it and saves what
 * the method returned.
 *
 * <p>An elevator never changes. A method which changes something returns another
 * elevator, and that one carries the version of the elevator it came from: the store
 * compares it when the elevator is saved.
 *
 * <p>There is one elevator, so it has no identity of its own. Two elevators are equal
 * when they stand the same; the version takes no part in it.
 *
 * <p>The elevator is also a state machine. What it does by itself, it does in
 * {@linkplain Transition transitions}: it says which one is due at an instant, and has one
 * method for each. It never reads a clock: whoever asks passes the time.
 */
@Getter
@ToString
@EqualsAndHashCode
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class Elevator {

    /**
     * How long the car takes from one floor to the next.
     */
    public static final Duration TRAVEL_TIME = Duration.ofSeconds(2);

    /**
     * How long the doors stay open.
     */
    public static final Duration DWELL_TIME = Duration.ofSeconds(4);

    /**
     * The floor at which the car stands or, when it is moving, the floor it left last.
     */
    Floor carFloor;

    /**
     * What the car is doing.
     */
    Situation situation;

    /**
     * The way the car travels, or travelled last.
     */
    Direction direction;

    /**
     * The floors from which a call has been made and not served yet.
     */
    @With(AccessLevel.PRIVATE)
    Set<Floor> pendingCalls;

    /**
     * Set by the store when the elevator is loaded, compared by the store when it is
     * saved. Nothing in the model computes with it.
     */
    @EqualsAndHashCode.Exclude
    long version;

    /*
        A moving car always has something pending ahead of it. It holds when the car
        starts, passing a floor preserves it, and nothing pending is removed while the car
        moves. Checked here, it also keeps the car between the lowest and the highest
        floor: beyond them, nothing can be pending.
     */
    @Builder
    public Elevator(Floor carFloor, Situation situation, Direction direction, Set<Floor> pendingCalls,
                    long version) {
        this.carFloor = notNull(carFloor, "The floor of the car");
        this.situation = notNull(situation, "The situation of the car");
        this.direction = notNull(direction, "The direction of the car");
        notNull(pendingCalls, "The pending calls").forEach(call -> notNull(call, "A pending call"));
        this.pendingCalls = Set.copyOf(pendingCalls);
        this.version = version;

        if (situation instanceof Situation.Moving && !hasSomethingPendingBeyond(direction)) {
            throw new InvalidDomainObjectError(
                    "A car moving %s from floor %d must have something pending ahead of it"
                            .formatted(direction, carFloor.getNumber()));
        }
    }

    public boolean hasPendingCallAt(Floor floor) {
        return pendingCalls.contains(Objects.requireNonNull(floor));
    }

    /**
     * Registers a call from this floor as pending. A call which is pending already stays
     * as it is: the elevator returned is then this one.
     */
    public Elevator registerCall(Floor floor) {
        if (hasPendingCallAt(floor)) {
            return this;
        }
        Set<Floor> calls = new HashSet<>(pendingCalls);
        calls.add(floor);
        return withPendingCalls(calls);
    }

    /**
     * The floor next to the car's in its direction: where a moving car arrives. A car
     * stopped at the last floor of its direction has none.
     */
    public Floor nextFloor() {
        return carFloor.next(direction);
    }

    /**
     * The one transition which is due at this instant, if any. The cases below cover
     * every way the elevator can stand and overlap nowhere, so two transitions are never
     * due together.
     */
    public Optional<Transition> transitionDueAt(Instant now) {
        Objects.requireNonNull(now);
        return switch (situation) {
            case Situation.Moving moving -> {
                if (!moving.hasArrivedAt(now)) {
                    yield Optional.empty();
                }
                yield Optional.of(hasSomethingPendingAt(nextFloor()) ? Transition.STOP_CAR : Transition.PASS_FLOOR);
            }
            case Situation.StoppedDoorsOpen open -> open.hasBeenOpenFor(DWELL_TIME, now)
                    ? Optional.of(Transition.CLOSE_DOORS)
                    : Optional.empty();
            case Situation.StoppedDoorsClosed _ -> {
                if (hasSomethingPendingAt(carFloor)) {
                    yield Optional.of(Transition.OPEN_DOORS);
                }
                yield hasNothingPending() ? Optional.empty() : Optional.of(Transition.START_CAR);
            }
        };
    }

    /**
     * Starts the car towards what is pending. It keeps its direction while something is
     * pending beyond it that way, and reverses otherwise. It arrives at the next floor one
     * travel time from now.
     *
     * @throws TransitionNotDueError if starting the car is not due at this instant
     */
    public Elevator startCar(Instant now) {
        refuseUnlessDue(Transition.START_CAR, now);
        Direction ofTravel = hasSomethingPendingBeyond(direction) ? direction : direction.reversed();
        return new Elevator(carFloor, new Situation.Moving(now.plus(TRAVEL_TIME)), ofTravel, pendingCalls, version);
    }

    /**
     * The car reaches the next floor and continues, since nothing is pending there.
     *
     * <p>The next arrival is planned from the arrival which was planned for this floor,
     * not from now: the car is noticed a little late at every floor, and the lateness must
     * not add up. Noticed more than one travel time late, it is planned from now instead:
     * the car would otherwise jump from floor to floor until it had caught up.
     *
     * @throws TransitionNotDueError if passing a floor is not due at this instant
     */
    public Elevator passFloor(Instant now) {
        refuseUnlessDue(Transition.PASS_FLOOR, now);
        Instant planned = ((Situation.Moving) situation).getArrival().plus(TRAVEL_TIME);
        Instant nextArrival = planned.isAfter(now) ? planned : now.plus(TRAVEL_TIME);
        return new Elevator(nextFloor(), new Situation.Moving(nextArrival), direction, pendingCalls, version);
    }

    /**
     * The car reaches the next floor and stops, since something is pending there. Its
     * doors stay closed, and what is pending stays pending: opening the doors is a
     * transition of its own.
     *
     * @throws TransitionNotDueError if stopping the car is not due at this instant
     */
    public Elevator stopCar(Instant now) {
        refuseUnlessDue(Transition.STOP_CAR, now);
        return new Elevator(nextFloor(), Situation.StoppedDoorsClosed.STOPPED_DOORS_CLOSED, direction,
                pendingCalls, version);
    }

    /**
     * Opens the doors at the floor where the car is stopped, and serves what was pending
     * at that floor. The doors are open since now.
     *
     * @throws TransitionNotDueError if opening the doors is not due at this instant
     */
    public Elevator openDoors(Instant now) {
        refuseUnlessDue(Transition.OPEN_DOORS, now);
        Set<Floor> stillPending = new HashSet<>(pendingCalls);
        stillPending.remove(carFloor);
        return new Elevator(carFloor, new Situation.StoppedDoorsOpen(now), direction, stillPending, version);
    }

    /**
     * Closes the doors, which have been open for the dwell time.
     *
     * @throws TransitionNotDueError if closing the doors is not due at this instant
     */
    public Elevator closeDoors(Instant now) {
        refuseUnlessDue(Transition.CLOSE_DOORS, now);
        return new Elevator(carFloor, Situation.StoppedDoorsClosed.STOPPED_DOORS_CLOSED, direction,
                pendingCalls, version);
    }

    /*
        The guards are written once, in transitionDueAt. A transition which refuses asks
        there, so the two can never disagree.
     */
    private void refuseUnlessDue(Transition transition, Instant now) {
        if (!transitionDueAt(now).equals(Optional.of(transition))) {
            throw new TransitionNotDueError(transition, now, this);
        }
    }

    /*
        Calls are all there is to be pending for now. Destinations will be pending too,
        and every guard asks here, not the calls directly.
     */
    private boolean hasSomethingPendingAt(Floor floor) {
        return pendingCalls.contains(floor);
    }

    private boolean hasNothingPending() {
        return pendingCalls.isEmpty();
    }

    private boolean hasSomethingPendingBeyond(Direction direction) {
        return pendingCalls.stream().anyMatch(floor -> floor.isBeyond(carFloor, direction));
    }

}
