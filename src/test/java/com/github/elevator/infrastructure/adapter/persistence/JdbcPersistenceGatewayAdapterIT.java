package com.github.elevator.infrastructure.adapter.persistence;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Direction;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.model.elevator.Situation;
import com.github.elevator.core.port.concurrency.OptimisticLockingError;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.persistence.PersistenceOperationsError;
import com.github.elevator.infrastructure.AbstractPostgresIT;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static com.github.elevator.core.model.elevator.Elevator.TRAVEL_TIME;
import static com.github.elevator.core.model.elevator.ElevatorFixtures.elevatorAtRest;
import static com.github.elevator.core.model.elevator.Situation.StoppedDoorsClosed.STOPPED_DOORS_CLOSED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The gateway against a real PostgreSQL. Each test runs in a transaction which is rolled
 * back, so no test sees what another saved.
 */
@SpringBootTest
@Transactional
class JdbcPersistenceGatewayAdapterIT extends AbstractPostgresIT {

    /*
        To the millisecond, as the clock of the application gives the time. The store
        keeps microseconds, so an instant comes back as it went in.
     */
    static final Instant THEN = Instant.parse("2026-01-01T12:00:00.123Z");

    @Autowired
    PersistenceGatewayOutputPort gateway;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void theElevatorIsThereAtFirstWithItsCarStoppedAtFloorOneItsDoorsClosedAndNothingPending() {
        Elevator elevator = gateway.loadElevator();

        assertThat(elevator.getCarFloor()).isEqualTo(new Floor(1));
        assertThat(elevator.getSituation()).isEqualTo(STOPPED_DOORS_CLOSED);
        assertThat(elevator.getDirection()).isEqualTo(Direction.UP);
        assertThat(elevator.getPendingCalls()).isEmpty();
    }

    @Test
    void aMovingCarIsLoadedBackWithTheInstantOfItsArrival() {
        Elevator started = gateway.loadElevator()
                .registerCall(new Floor(4))
                .startCar(THEN);

        Elevator stored = gateway.saveElevator(started);

        assertThat(stored).isEqualTo(started);
        Elevator loaded = gateway.loadElevator();
        assertThat(loaded).isEqualTo(started);
        assertThat(loaded.getSituation()).isEqualTo(new Situation.Moving(THEN.plus(TRAVEL_TIME)));
    }

    @Test
    void openDoorsAreLoadedBackWithTheInstantSinceWhichTheyAreOpen() {
        Elevator open = gateway.loadElevator()
                .registerCall(new Floor(1))
                .registerCall(new Floor(3))
                .openDoors(THEN);

        gateway.saveElevator(open);

        Elevator loaded = gateway.loadElevator();
        assertThat(loaded).isEqualTo(open);
        assertThat(loaded.getSituation()).isEqualTo(new Situation.StoppedDoorsOpen(THEN));
        assertThat(loaded.getPendingCalls()).containsExactly(new Floor(3));
    }

    /*
        An instant of one situation does not outlive it: once the doors are closed, the
        row says since when for neither.
     */
    @Test
    void doorsWhichHaveClosedAgainLeaveNoInstantBehind() {
        Elevator open = gateway.saveElevator(gateway.loadElevator()
                .registerCall(new Floor(1))
                .openDoors(THEN));

        gateway.saveElevator(open.closeDoors(THEN.plus(Elevator.DWELL_TIME)));

        assertThat(gateway.loadElevator().getSituation()).isEqualTo(STOPPED_DOORS_CLOSED);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from elevator where doors_opened_at is null and arrives_at is null",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void theDirectionOfTheCarIsLoadedBackAsItWasSaved() {
        Elevator headingDown = elevatorAtRest()
                .direction(Direction.DOWN)
                .version(gateway.loadElevator().getVersion())
                .build();

        gateway.saveElevator(headingDown);

        assertThat(gateway.loadElevator().getDirection()).isEqualTo(Direction.DOWN);
    }

    /*
        The table cannot know that a moving car needs something pending ahead of it. The
        model does, and refuses the row when it is read.
     */
    @Test
    void aRowWhichDoesNotMakeAValidElevatorCannotBeLoaded() {
        jdbcTemplate.update("update elevator set arrives_at = now()");

        assertThatThrownBy(() -> gateway.loadElevator())
                .isInstanceOf(PersistenceOperationsError.class)
                .hasCauseInstanceOf(InvalidDomainObjectError.class);
    }

    /*
        The model cannot even say "moving with its doors open". The table could, with its
        two columns, so it has a check of its own.
     */
    @Test
    void theTableRefusesACarWhichIsMovingWithItsDoorsOpen() {
        assertThatThrownBy(() -> jdbcTemplate.update(
                "update elevator set doors_opened_at = now(), arrives_at = now(), pending_calls = '{4}'"))
                .isInstanceOf(DataIntegrityViolationException.class);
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
