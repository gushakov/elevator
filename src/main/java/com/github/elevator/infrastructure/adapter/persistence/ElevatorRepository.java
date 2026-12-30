package com.github.elevator.infrastructure.adapter.persistence;

import org.springframework.data.repository.CrudRepository;

public interface ElevatorRepository extends CrudRepository<ElevatorDbEntity, Integer> {
}
