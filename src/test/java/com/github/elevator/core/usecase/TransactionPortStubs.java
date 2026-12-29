package com.github.elevator.core.usecase;

import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

/**
 * The transaction double of the use case tests. It mirrors the adapter: the action runs
 * inline, and whatever it throws propagates. What follows the block in an interaction is
 * then observed directly, on a commit as on a rollback.
 */
public final class TransactionPortStubs {

    private TransactionPortStubs() {
    }

    public static void runActionsInline(TransactionOperationsOutputPort txOps) {
        doAnswer(invocation -> {
            invocation.<Runnable>getArgument(0).run();
            return null;
        }).when(txOps).doInTransaction(any());
    }

}
