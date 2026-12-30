package com.github.elevator.infrastructure.adapter.transaction;

import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.transaction.TransactionOperationsError;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;
import com.github.elevator.infrastructure.AbstractCommittingIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The transaction block against a real PostgreSQL, with the real gateway inside it: a
 * conflict here is one which the database reported. No test runs in a transaction of its
 * own, so what is read after a block is what the block left committed.
 */
@SpringBootTest
class SpringTransactionAdapterIT extends AbstractCommittingIT {

    @Autowired
    TransactionOperationsOutputPort txOps;

    @Autowired
    PersistenceGatewayOutputPort gateway;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Test
    void theResultOfTheActionIsReturnedOnceItsWritesAreCommitted() {
        Elevator loaded = gateway.loadElevator();

        Elevator stored = txOps.doInTransactionWithResult(
                () -> gateway.saveElevator(loaded.registerCall(new Floor(4))), loaded);

        assertThat(stored.getVersion()).isEqualTo(loaded.getVersion() + 1);
        assertThat(gateway.loadElevator().getPendingCalls()).containsExactly(new Floor(4));
    }

    /*
        The second save is made from an elevator which the first save has replaced: it
        loses. The first save goes with it, since both were one block.
     */
    @Test
    void aSaveWhichLosesAVersionConflictReturnsTheLossValueAndRollsTheWholeBlockBack() {
        Elevator loaded = gateway.loadElevator();

        String outcome = txOps.doInTransactionWithResult(() -> {
            gateway.saveElevator(loaded.registerCall(new Floor(4)));
            gateway.saveElevator(loaded.registerCall(new Floor(2)));
            return "committed";
        }, "lost");

        assertThat(outcome).isEqualTo("lost");
        Elevator after = gateway.loadElevator();
        assertThat(after.getPendingCalls()).isEmpty();
        assertThat(after.getVersion()).isEqualTo(loaded.getVersion());
    }

    @Test
    void whateverElseTheActionThrowsReachesTheCallerAsItIsAndRollsTheBlockBack() {
        Elevator loaded = gateway.loadElevator();
        IllegalStateException fault = new IllegalStateException("Thrown by the action");

        assertThatThrownBy(() -> txOps.doInTransactionWithResult(() -> {
            gateway.saveElevator(loaded.registerCall(new Floor(4)));
            throw fault;
        }, "lost")).isSameAs(fault);

        assertThat(gateway.loadElevator().getPendingCalls()).isEmpty();
    }

    @Test
    void theBlockRefusesToRunInsideAnotherTransaction() {
        TransactionTemplate anotherTransaction = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> anotherTransaction.executeWithoutResult(
                status -> txOps.doInTransactionWithResult(() -> "committed", "lost")))
                .isInstanceOf(TransactionOperationsError.class);
    }

    @Test
    void theBlockRefusesToRunWithoutAValueToReturnOnAConflict() {
        assertThatThrownBy(() -> txOps.doInTransactionWithResult(() -> "committed", null))
                .isInstanceOf(NullPointerException.class);
    }

}
