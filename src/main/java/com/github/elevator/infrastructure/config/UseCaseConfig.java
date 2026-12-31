package com.github.elevator.infrastructure.config;

import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.time.TimeOperationsOutputPort;
import com.github.elevator.core.port.transaction.TransactionOperationsOutputPort;
import com.github.elevator.core.usecase.ride.PersonTakesElevatorRideInputPort;
import com.github.elevator.core.usecase.ride.PersonTakesElevatorRidePresenterOutputPort;
import com.github.elevator.core.usecase.ride.PersonTakesElevatorRideUseCase;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Scope;

/**
 * Builds the use cases. A use case is a subroutine of one request, or of one tick of the
 * clock, and holds no state between two: each lookup gets a new instance, typed as its
 * input port.
 */
@Configuration
public class UseCaseConfig {

    @Bean
    @Scope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)
    public PersonTakesElevatorRideInputPort personTakesElevatorRideUseCase(
            PersonTakesElevatorRidePresenterOutputPort presenter,
            PersistenceGatewayOutputPort gatewayOps,
            TransactionOperationsOutputPort txOps,
            TimeOperationsOutputPort timeOps) {
        return new PersonTakesElevatorRideUseCase(presenter, gatewayOps, txOps, timeOps);
    }

}
