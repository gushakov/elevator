package com.github.elevator.infrastructure.adapter.persistence;

import com.github.elevator.core.model.Floor;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.infrastructure.AbstractPostgresIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The gateway against a real PostgreSQL. Each test runs in a transaction which is rolled
 * back, so no test sees the calls of another.
 */
@SpringBootTest
@Transactional
class JdbcPersistenceGatewayAdapterIT extends AbstractPostgresIT {

    @Autowired
    PersistenceGatewayOutputPort gateway;

    @Test
    void noCallIsPendingAtFirst() {
        assertThat(gateway.loadPendingCalls()).isEmpty();
    }

    @Test
    void aRegisteredCallIsPending() {
        gateway.registerPendingCall(new Floor(4));
        gateway.registerPendingCall(new Floor(2));

        assertThat(gateway.loadPendingCalls()).containsExactlyInAnyOrder(new Floor(2), new Floor(4));
    }

    @Test
    void registeringACallTwiceChangesNothing() {
        gateway.registerPendingCall(new Floor(4));
        gateway.registerPendingCall(new Floor(4));

        assertThat(gateway.loadPendingCalls()).containsExactly(new Floor(4));
    }

}
