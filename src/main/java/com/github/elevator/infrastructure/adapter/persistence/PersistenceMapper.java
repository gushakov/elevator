package com.github.elevator.infrastructure.adapter.persistence;

import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

import java.util.List;
import java.util.Set;

/**
 * Turns rows into model objects and back. A row which does not make a valid object raises
 * the model's own error; the gateway wraps it.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface PersistenceMapper {

    Elevator toElevator(ElevatorDbEntity elevator);

    /*
        The wither of the version looks like a setter to the mapping generator, which
        would report it as a property nobody maps. The version goes in through the
        constructor.
     */
    @Mapping(target = "id", constant = "" + ElevatorDbEntity.THE_ELEVATOR)
    @Mapping(target = "withVersion", ignore = true)
    ElevatorDbEntity toDbEntity(Elevator elevator);

    default Floor toFloor(Integer number) {
        return new Floor(number);
    }

    default Integer toNumber(Floor floor) {
        return floor.getNumber();
    }

    /*
        The floors are stored in ascending order, so that two equal sets make equal rows.
     */
    default List<Integer> toNumbers(Set<Floor> floors) {
        return floors.stream()
                .map(Floor::getNumber)
                .sorted()
                .toList();
    }

}
