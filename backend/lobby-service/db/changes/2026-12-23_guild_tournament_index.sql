-- Step 5f, part 1 (D186): the end or the cancel of a tournament frees its guilds (UPDATE guild ... WHERE tournament_id = ?) by this
-- index instead of a scan of every guild. For a database from before this file; run it once, after 2026-12-23_tournaments.sql (an
-- index can't be added with ALGORITHM=INSTANT). Guilds can still be read and changed while it is built. schema.sql has it too.
ALTER TABLE guild ADD INDEX ix_tournament_id (tournament_id), ALGORITHM=INPLACE, LOCK=NONE;
