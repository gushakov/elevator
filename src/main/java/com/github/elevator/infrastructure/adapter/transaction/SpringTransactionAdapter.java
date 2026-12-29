package com.github.elevator.infrastructure.adapter.transaction;

import com.github.elevator.core.port.transaction.TransactionOperationsError;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class SpringTransactionAdapter implements TransactionOperationsOutputPort {

    private final TransactionTemplate transactionTemplate;

    public SpringTransactionAdapter(PlatformTransactionManager transactionManager) {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /*
        Only the framework's own failure is wrapped. What the action throws is a port's
        error already, and must reach the use case as it is.
     */
    @Override
    public void doInTransaction(Runnable action) {
        try {
            transactionTemplate.executeWithoutResult(status -> action.run());
        } catch (TransactionException e) {
            throw new TransactionOperationsError("Cannot complete the transaction", e);
        }
    }

}
