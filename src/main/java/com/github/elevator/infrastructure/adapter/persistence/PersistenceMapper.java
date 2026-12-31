package com.github.elevator.infrastructure.adapter.persistence;

import com.github.elevator.core.model.InvalidDomainObjectError;
import com.github.elevator.core.model.elevator.Elevator;
import com.github.elevator.core.model.elevator.Floor;
import com.github.elevator.core.model.elevator.Situation;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.Named;

import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Turns rows into model objects and back. A row which does not make a valid object raises
 * the model's own error; the gateway wraps it.
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface PersistenceMapper {

    @Mapping(target = "situation", source = ".")
    Elevator toElevator(ElevatorDbEntity elevator);

    /*
        The wither of the version looks like a setter to the mapping generator, which
        would report it as a property nobody maps. The version goes in through the
        constructor.
     */
    @Mapping(target = "id", constant = "" + ElevatorDbEntity.THE_ELEVATOR)
    @Mapping(target = "withVersion", ignore = true)
    @Mapping(target = "doorsOpenedAt", source = "situation", qualifiedByName = "doorsOpenedAt")
    @Mapping(target = "arrivesAt", source = "situation", qualifiedByName = "arrivesAt")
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

    /*
        The row names no situation: it is the instant which is set, or neither. Both at
        once is what the table forbids, and no situation of the model.
     */
    default Situation toSituation(ElevatorDbEntity elevator) {
        Instant doorsOpenedAt = elevator.getDoorsOpenedAt();
        Instant arrivesAt = elevator.getArrivesAt();
        if (doorsOpenedAt != null && arrivesAt != null) {
            throw new InvalidDomainObjectError("The car cannot be moving with its doors open");
        }
        if (arrivesAt != null) {
            return new Situation.Moving(arrivesAt);
        }
        if (doorsOpenedAt != null) {
            return new Situation.StoppedDoorsOpen(doorsOpenedAt);
        }
        return Situation.StoppedDoorsClosed.STOPPED_DOORS_CLOSED;
    }

    @Named("doorsOpenedAt")
    default Instant toDoorsOpenedAt(Situation situation) {
        return situation instanceof Situation.StoppedDoorsOpen open ? open.getSince() : null;
    }

    @Named("arrivesAt")
    default Instant toArrivesAt(Situation situation) {
        return situation instanceof Situation.Moving moving ? moving.getArrival() : null;
    }

}
