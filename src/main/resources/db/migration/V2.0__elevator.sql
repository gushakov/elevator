-- The elevator: one row under one version. Whoever changes anything of the elevator
-- writes this row, and the write succeeds only at the version which was read.
--
-- The pending calls move into the row as an array of floors, and `pending_call` goes.
-- The car starts at floor 1. The version starts at 1: the persistence adapter reads a
-- version of 0 as "not stored yet".
create table elevator
(
    id            integer primary key check (id = 1),
    version       bigint    not null,
    car_floor     integer   not null check (car_floor between 1 and 5),
    pending_calls integer[] not null check (pending_calls <@ array [1, 2, 3, 4, 5])
);

insert into elevator (id, version, car_floor, pending_calls)
select 1, 1, 1, coalesce(array_agg(floor order by floor), '{}')
from pending_call;

drop table pending_call;
