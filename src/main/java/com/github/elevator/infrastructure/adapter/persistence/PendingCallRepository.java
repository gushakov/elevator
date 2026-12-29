package com.github.elevator.infrastructure.adapter.persistence;

import org.springframework.data.jdbc.repository.query.Modifying;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.ListCrudRepository;
import org.springframework.data.repository.query.Param;

public interface PendingCallRepository extends ListCrudRepository<PendingCallDbEntity, Integer> {

    /*
        Not save(): the floor is the key and is always set, so save() would take the row
        for an existing one and issue an update. The primary key makes the insert safe to
        repeat, from one thread or from two at once.
     */
    @Modifying
    @Query("insert into pending_call (floor) values (:floor) on conflict (floor) do nothing")
    void insertIfAbsent(@Param("floor") int floor);

}
