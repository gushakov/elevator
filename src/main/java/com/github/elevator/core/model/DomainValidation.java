package com.github.elevator.core.model;

/**
 * Checks for validating constructors. Each returns the value it accepted and raises
 * {@link InvalidDomainObjectError} otherwise.
 */
public final class DomainValidation {

    private DomainValidation() {
    }

    public static int between(int value, int lowest, int highest, String name) {
        if (value < lowest || value > highest) {
            throw new InvalidDomainObjectError(
                    "%s must be between %d and %d, but was %d".formatted(name, lowest, highest, value));
        }
        return value;
    }

    public static <T> T notNull(T value, String name) {
        if (value == null) {
            throw new InvalidDomainObjectError("%s must be given".formatted(name));
        }
        return value;
    }

}
