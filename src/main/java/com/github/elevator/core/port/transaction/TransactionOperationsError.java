package com.github.elevator.core.port.transaction;

/**
 * The transaction could not be started, committed or rolled back.
 */
public class TransactionOperationsError extends RuntimeException {

    public TransactionOperationsError(String message, Throwable cause) {
        super(message, cause);
    }

}
