package com.github.elevator.infrastructure.adapter.persistence;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.port.concurrency.OptimisticLockingError;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.persistence.PersistenceOperationsError;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Component
@RequiredArgsConstructor
public class JdbcPersistenceGatewayAdapter implements PersistenceGatewayOutputPort {

    private final ElevatorRepository elevatorRepository;
    private final PersistenceMapper mapper;

    /*
        A row which cannot be read back as an elevator is a fault of the store, not an
        invalid parameter of the person: both failures leave as the port's own error. So
        does a missing row: the migration put it there.
     */
    @Override
    public Elevator loadElevator() {
        Optional<Elevator> elevator;
        try {
            elevator = elevatorRepository.findById(ElevatorDbEntity.THE_ELEVATOR).map(mapper::toElevator);
        } catch (DataAccessException | InvalidDomainObjectError e) {
            throw new PersistenceOperationsError("Cannot load the elevator", e);
        }
        return elevator.orElseThrow(() -> new PersistenceOperationsError("The elevator is not in the store"));
    }

    /*
        The framework's version failure is caught first and leaves as the conflict it is.
        It is a data access failure too: caught by the second clause, it would leave as a
        broken store, and no interaction could react to having lost.
     */
    @Override
    @Transactional
    public Elevator saveElevator(Elevator elevator) {
        try {
            return mapper.toElevator(elevatorRepository.save(mapper.toDbEntity(elevator)));
        } catch (OptimisticLockingFailureException e) {
            throw new OptimisticLockingError(
                    "The elevator is no longer at version %d".formatted(elevator.getVersion()), e);
        } catch (DataAccessException | InvalidDomainObjectError e) {
            throw new PersistenceOperationsError("Cannot save the elevator", e);
        }
    }

}
