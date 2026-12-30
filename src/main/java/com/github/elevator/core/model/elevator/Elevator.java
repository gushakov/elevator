package com.github.elevator.core.model.elevator;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.HashSet;
import java.util.Objects;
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
 */
@Getter
@ToString
@EqualsAndHashCode
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class Elevator {

    /**
     * The floor at which the car stands.
     */
    Floor carFloor;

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

    @Builder
    public Elevator(Floor carFloor, Set<Floor> pendingCalls, long version) {
        this.carFloor = notNull(carFloor, "The floor of the car");
        notNull(pendingCalls, "The pending calls").forEach(call -> notNull(call, "A pending call"));
        this.pendingCalls = Set.copyOf(pendingCalls);
        this.version = version;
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

}
