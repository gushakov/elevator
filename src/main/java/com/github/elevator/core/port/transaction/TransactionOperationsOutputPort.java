package com.github.elevator.core.port.transaction;

import java.util.function.Supplier;

/**
 * Transaction demarcation, asked for by the use cases. A method returns once its
 * transaction is over; a transaction which fails leaves it by throwing. What must follow
 * the commit is therefore the statement after the call: the port offers no hook.
 */
public interface TransactionOperationsOutputPort {

    /**
     * Runs the action in one transaction, which a versioned save inside it may lose.
     *
     * <p>When the transaction commits, the result of the action is returned. When a save
     * loses a version conflict, the transaction is rolled back and {@code onLockDetected}
     * is returned instead: the caller chose that value, and what to do about the loss is
     * the caller's next statement.
     *
     * <p>Whatever else the action throws rolls the transaction back and reaches the caller
     * as it is. A failure of the demarcation itself, or a call made while another
     * transaction is running, is raised as {@link TransactionOperationsError}.
     *
     * @param action         the writes which must commit together
     * @param onLockDetected what to return when a save loses; never {@code null}
     */
    <T> T doInTransactionWithResult(Supplier<T> action, T onLockDetected);

}
