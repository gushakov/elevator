package com.github.elevator.core.model.elevator;

import lombok.Value;

import static com.github.elevator.core.model.DomainValidation.between;

/**
 * One of the levels the car serves. A call is a floor too: the floor from which the car
 * was asked to come.
 */
@Value
public class Floor {

    public static final int LOWEST = 1;
    public static final int HIGHEST = 5;

    int number;

    public Floor(int number) {
        this.number = between(number, LOWEST, HIGHEST, "The floor");
    }

    /**
     * Whether a car at the other floor, travelling in that direction, has this floor
     * ahead of it.
     */
    public boolean isBeyond(Floor other, Direction direction) {
        return direction == Direction.UP ? number > other.number : number < other.number;
    }

    /**
     * The floor next to this one in that direction. The highest floor has none above it
     * and the lowest none below.
     */
    public Floor next(Direction direction) {
        return new Floor(direction == Direction.UP ? number + 1 : number - 1);
    }

}
