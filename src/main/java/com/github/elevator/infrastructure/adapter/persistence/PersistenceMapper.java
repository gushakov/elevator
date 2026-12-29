package com.github.elevator.infrastructure.adapter.persistence;

import com.github.elevator.core.model.Floor;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

/**
 * Turns rows into model objects. A row which does not make a valid object raises the
 * model's own error; the gateway wraps it.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface PersistenceMapper {

    @Mapping(target = "number", source = "floor")
    Floor toFloor(PendingCallDbEntity pendingCall);

}
