-- Step 5f, part 1 (guild-battles.md §5.3, D186): a guild that checked in to a tournament can't queue, challenge or accept a
-- challenge until it is out or the tournament ends; tournament_until ends it at the latest, also if the lobby missed the end. For a
-- database from before this file; run it once (MySQL 8.0.28 has no ADD COLUMN IF NOT EXISTS). schema.sql has it too.
ALTER TABLE guild ADD COLUMN tournament_id BIGINT NULL, ADD COLUMN tournament_until DATETIME(3) NULL, ALGORITHM=INSTANT;
