package com.github.elevator.infrastructure.adapter.persistence;

import lombok.Value;
import lombok.With;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.List;

/**
 * The one row of {@code elevator}.
 *
 * <p>The version makes every save a check: the row is updated only where it still has the
 * version of this object, and the framework raises a failure otherwise. It also tells the
 * framework that the row exists: a version of 0 would be taken for a row to insert.
 *
 * <p>The situation of the car is the two instants, of which at most one is set: neither
 * when the car is stopped with its doors closed.
 */
@Value
@Table("elevator")
public class ElevatorDbEntity {

    /**
     * The key of the one row there is.
     */
    public static final int THE_ELEVATOR = 1;

    @Id
    Integer id;

    /*
        The framework sets the new version on the object which a save returns. The object
        never changes, so it does that through this wither.
     */
    @With
    @Version
    long version;

    Integer carFloor;

    String direction;

    /**
     * Set while the car is stopped with its doors open.
     */
    Instant doorsOpenedAt;

    /**
     * Set while the car is moving.
     */
    Instant arrivesAt;

    List<Integer> pendingCalls;

}
