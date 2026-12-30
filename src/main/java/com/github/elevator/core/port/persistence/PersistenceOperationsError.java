package com.github.elevator.core.port.persistence;

/**
 * The store failed, or what it holds cannot be read back as a model object.
 */
public class PersistenceOperationsError extends RuntimeException {

    public PersistenceOperationsError(String message) {
        super(message);
    }

    public PersistenceOperationsError(String message, Throwable cause) {
        super(message, cause);
    }

}
