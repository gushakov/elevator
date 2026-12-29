-- The floors with a pending call. A call is a floor, so the floor is the whole row, and
-- the primary key is what keeps a call from being registered twice.
--
-- Provisional: "time passes" reads the whole state of the elevator and will decide what
-- is written under one version.
create table pending_call
(
    floor integer primary key check (floor between 1 and 5)
);
