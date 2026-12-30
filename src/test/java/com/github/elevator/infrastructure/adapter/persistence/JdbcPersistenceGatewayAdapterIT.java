package com.github.elevator.infrastructure.adapter.persistence;

import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.port.concurrency.OptimisticLockingError;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.infrastructure.AbstractPostgresIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The gateway against a real PostgreSQL. Each test runs in a transaction which is rolled
 * back, so no test sees what another saved.
 */
@SpringBootTest
@Transactional
class JdbcPersistenceGatewayAdapterIT extends AbstractPostgresIT {

    @Autowired
    PersistenceGatewayOutputPort gateway;

    @Test
    void theElevatorIsThereAtFirstWithItsCarAtFloorOneAndNothingPending() {
        Elevator elevator = gateway.loadElevator();

        assertThat(elevator.getCarFloor()).isEqualTo(new Floor(1));
        assertThat(elevator.getPendingCalls()).isEmpty();
    }

    @Test
    void aSavedElevatorIsLoadedBackAsItWasSaved() {
        Elevator called = gateway.loadElevator()
                .registerCall(new Floor(4))
                .registerCall(new Floor(2));

        Elevator stored = gateway.saveElevator(called);

        assertThat(stored).isEqualTo(called);
        assertThat(gateway.loadElevator()).isEqualTo(called);
    }

    /*
        The page orders what it is told by the version, and relies on every save making it
        greater by exactly one.
     */
    @Test
    void savingReturnsTheElevatorAtAVersionGreaterByOne() {
        Elevator loaded = gateway.loadElevator();

        Elevator stored = gateway.saveElevator(loaded.registerCall(new Floor(4)));

        assertThat(stored.getVersion()).isEqualTo(loaded.getVersion() + 1);
        assertThat(gateway.loadElevator().getVersion()).isEqualTo(stored.getVersion());
    }

    @Test
    void savingAnElevatorLoadedBeforeAnotherSaveLosesAndChangesNothing() {
        Elevator loaded = gateway.loadElevator();
        Elevator stored = gateway.saveElevator(loaded.registerCall(new Floor(4)));

        assertThatThrownBy(() -> gateway.saveElevator(loaded.registerCall(new Floor(2))))
                .isInstanceOf(OptimisticLockingError.class);

        Elevator after = gateway.loadElevator();
        assertThat(after.getPendingCalls()).containsExactly(new Floor(4));
        assertThat(after.getVersion()).isEqualTo(stored.getVersion());
    }

}
