package com.github.elevator.infrastructure.adapter.scheduling;

import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.model.elevator.Situation;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.infrastructure.AbstractCommittingIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * The one integration test under which the clock ticks by itself: the scheduled thread,
 * the real time, the real store. Everything else about a tick is tested with a clock which
 * stands still; this is what shows that the thread is there at all, and calls.
 *
 * <p>The application context is closed after this class. Left in the cache of the test
 * run, it would go on ticking under the other integration tests.
 */
@SpringBootTest
@TestPropertySource(properties = "elevator.clock.ticking=true")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class TickingClockIT extends AbstractCommittingIT {

    @Autowired
    PersistenceGatewayOutputPort gateway;

    /*
        Nobody calls "clock ticks" here. A call is registered, and within a few ticks the
        car is under way.
     */
    @Test
    void theClockTicksByItselfAndTheCarStartsTowardsACall() {
        Elevator called = gateway.saveElevator(gateway.loadElevator().registerCall(new Floor(4)));

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> {
            Elevator elevator = gateway.loadElevator();
            assertThat(elevator.getSituation()).isInstanceOf(Situation.Moving.class);
            assertThat(elevator.getVersion()).isGreaterThan(called.getVersion());
        });
    }

}
