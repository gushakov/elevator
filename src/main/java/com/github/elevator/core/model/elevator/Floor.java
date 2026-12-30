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

}
