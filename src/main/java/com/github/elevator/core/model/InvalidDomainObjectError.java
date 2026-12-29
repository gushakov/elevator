package com.github.elevator.core.model;

/**
 * The one error which the construction of a model object raises: the values it was given
 * do not make a valid object. A use case catches it where it turns literals into model
 * objects, and presents it as invalid parameters.
 */
public class InvalidDomainObjectError extends RuntimeException {

    public InvalidDomainObjectError(String message) {
        super(message);
    }

}
