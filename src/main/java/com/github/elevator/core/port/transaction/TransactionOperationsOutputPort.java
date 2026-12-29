package com.github.elevator.core.port.transaction;

/**
 * Transaction demarcation, asked for by the use cases. A method returns once its
 * transaction has committed; a transaction which rolls back leaves it by throwing. What
 * must follow the commit is therefore the statement after the call: the port offers no
 * hook.
 */
public interface TransactionOperationsOutputPort {

    /**
     * Runs the action in one transaction. Whatever the action throws rolls the transaction
     * back and reaches the caller as it is; a failure of the demarcation itself is raised
     * as {@link TransactionOperationsError}.
     */
    void doInTransaction(Runnable action);

}
