-- The car moves: the way it travels and the two instants of its situation join the row.
--
-- The situation has no column of its own: it is read from the instants.
--   both null              the car is stopped with its doors closed
--   doors_opened_at set    the car is stopped with its doors open since then
--   arrives_at set         the car is moving and arrives at the next floor then
-- A column naming the situation would say the same thing a second time, and could say
-- something else. What is left to forbid is both instants at once.
--
-- The elevator as it is stored becomes an elevator which is stopped with its doors closed
-- and whose direction is up: that is how it starts.
alter table elevator
    add column direction       text not null default 'UP' check (direction in ('UP', 'DOWN')),
    add column doors_opened_at timestamptz,
    add column arrives_at      timestamptz,
    add constraint elevator_one_situation check (num_nonnulls(doors_opened_at, arrives_at) <= 1);

-- The default was for the row which exists. From here on, whoever writes the row says
-- which way the car travels.
alter table elevator
    alter column direction drop default;
