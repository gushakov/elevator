package com.github.elevator.core.port.transaction;

/**
 * The transaction could not be started, committed or rolled back, or it was asked for
 * where it cannot run.
 */
public class TransactionOperationsError extends RuntimeException {

    public TransactionOperationsError(String message) {
        super(message);
    }

    public TransactionOperationsError(String message, Throwable cause) {
        super(message, cause);
    }

}
