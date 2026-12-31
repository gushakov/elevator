package com.github.elevator.core.model.elevator;

/**
 * The way the car travels. It is a fact about the car, not about a button, and the car
 * keeps it while it is stopped: it is then the way it travelled last.
 */
public enum Direction {

    UP,
    DOWN;

    public Direction reversed() {
        return this == UP ? DOWN : UP;
    }

}
