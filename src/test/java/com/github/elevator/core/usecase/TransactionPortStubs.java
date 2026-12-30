package com.github.elevator.core.usecase;

import com.github.elevator.core.port.concurrency.OptimisticLockingError;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;

import java.util.function.Supplier;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * The transaction double of the use case tests. It mirrors the adapter: the action runs
 * inline, a save which loses a version conflict returns the caller's loss value, and
 * whatever else the action throws propagates. What follows the block in an interaction is
 * then observed directly, on a commit, on a loss and on a fault.
 */
public final class TransactionPortStubs {

    private TransactionPortStubs() {
    }

    public static void runActionsInline(TransactionOperationsOutputPort txOps) {
        when(txOps.doInTransactionWithResult(any(), any())).thenAnswer(invocation -> {
            try {
                return invocation.<Supplier<?>>getArgument(0).get();
            } catch (OptimisticLockingError e) {
                return invocation.getArgument(1);
            }
        });
    }

}
