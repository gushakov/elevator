package com.github.elevator.infrastructure;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Base class of every integration test ({@code *IT}): a test which starts the application
 * context, and so needs a database.
 *
 * <p>It owns one throwaway PostgreSQL container for the whole test run. The container is
 * started once, in a static initializer, and shared by all subclasses; it is removed when
 * the JVM exits. Every run therefore starts from an empty database, and the tests never
 * touch the database of {@code docker-compose.yaml}.
 *
 * <p>{@code @ServiceConnection} makes Spring Boot take the datasource from the running
 * container instead of {@code spring.datasource.*}. The image is the one of
 * {@code docker-compose.yaml}.
 *
 * <p>The clock stands still: no scheduled thread calls "clock ticks" under a test, which
 * would change the elevator between two of its statements. A test which wants a tick
 * calls the interaction itself.
 */
@TestPropertySource(properties = "elevator.clock.ticking=false")
public abstract class AbstractPostgresIT {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15.12");

    static {
        POSTGRES.start();
    }

}
