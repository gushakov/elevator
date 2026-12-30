package com.github.elevator.core.port.concurrency;

/**
 * A versioned save lost: what it was about to replace has changed since it was loaded.
 *
 * <p>This is no fault. The store is not broken and the transaction did what it should:
 * somebody else got there first, which an interaction on contested state has to expect.
 * The persistence port raises it and the transaction port reacts to it, and it belongs to
 * neither, so it sits in a package of its own on which both depend.
 */
public class OptimisticLockingError extends RuntimeException {

    public OptimisticLockingError(String message, Throwable cause) {
        super(message, cause);
    }

}
