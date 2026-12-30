package com.github.elevator.infrastructure.adapter.transaction;

import com.github.elevator.core.port.concurrency.OptimisticLockingError;
import com.github.elevator.core.port.transaction.TransactionOperationsError;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Objects;
import java.util.function.Supplier;

@Component
public class SpringTransactionAdapter implements TransactionOperationsOutputPort {

    private final TransactionTemplate transactionTemplate;

    public SpringTransactionAdapter(PlatformTransactionManager transactionManager) {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /*
        The conflict is caught outside the template: by then the template has rolled the
        transaction back, and the loss value is returned with nothing left open.

        Only the framework's own failure is wrapped. Whatever else the action throws is a
        port's error already, and must reach the use case as it is.

        The block must be the outermost transaction. Joined to another one, a lost save
        would hand back the loss value while that transaction, which can no longer commit,
        is still running.
     */
    @Override
    public <T> T doInTransactionWithResult(Supplier<T> action, T onLockDetected) {
        Objects.requireNonNull(onLockDetected, "The value to return on a conflict must be given");
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new TransactionOperationsError(
                    "A transaction which may lose a conflict cannot run inside another transaction");
        }
        try {
            return transactionTemplate.execute(status -> action.get());
        } catch (OptimisticLockingError e) {
            return onLockDetected;
        } catch (TransactionException e) {
            throw new TransactionOperationsError("Cannot complete the transaction", e);
        }
    }

}
