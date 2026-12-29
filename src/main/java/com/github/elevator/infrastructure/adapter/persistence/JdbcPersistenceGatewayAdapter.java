package com.github.elevator.infrastructure.adapter.persistence;

import com.github.elevator.core.model.Floor;
import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.port.persistence.PersistenceGatewayOutputPort;
import com.github.elevator.core.port.persistence.PersistenceOperationsError;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class JdbcPersistenceGatewayAdapter implements PersistenceGatewayOutputPort {

    private final PendingCallRepository pendingCallRepository;
    private final PersistenceMapper mapper;

    /*
        A row which cannot be read back as a floor is a fault of the store, not an invalid
        parameter of the person: both failures leave as the port's own error.
     */
    @Override
    public Set<Floor> loadPendingCalls() {
        try {
            return pendingCallRepository.findAll().stream()
                    .map(mapper::toFloor)
                    .collect(Collectors.toUnmodifiableSet());
        } catch (DataAccessException | InvalidDomainObjectError e) {
            throw new PersistenceOperationsError("Cannot load the pending calls", e);
        }
    }

    @Override
    @Transactional
    public void registerPendingCall(Floor floor) {
        try {
            pendingCallRepository.insertIfAbsent(floor.getNumber());
        } catch (DataAccessException e) {
            throw new PersistenceOperationsError(
                    "Cannot register the pending call of floor %d".formatted(floor.getNumber()), e);
        }
    }

}
