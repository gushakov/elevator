package com.github.elevator.infrastructure;

import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Base class of an integration test in which an interaction commits.
 *
 * <p>Such a test cannot run in a transaction of its own and have it rolled back: the
 * transaction block of an interaction refuses to join another transaction. So what the
 * test writes is committed, and the elevator is put back afterwards as the migration
 * left it. A subclass is therefore never {@code @Transactional}.
 */
public abstract class AbstractCommittingIT extends AbstractPostgresIT {

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @AfterEach
    void putTheElevatorBackAsTheMigrationLeftIt() {
        jdbcTemplate.update("""
                update elevator
                set version = 1, car_floor = 1, direction = 'UP', doors_opened_at = null, arrives_at = null,
                    pending_calls = '{}'
                """);
    }

}
