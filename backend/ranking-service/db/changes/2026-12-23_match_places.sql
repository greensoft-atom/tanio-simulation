-- Step 4h, part 4, the places of Guild Clash (ranking.md §11, D178, D179): passed on to the lobby in MatchRecorded. For a
-- database from before this file; run it once (MySQL 8.0.28 has no ADD COLUMN IF NOT EXISTS). Both are the last columns, so
-- MySQL adds them at once (INSTANT). schema.sql has them too.
ALTER TABLE match_participant ADD COLUMN place INT NULL, ADD COLUMN team_score INT NULL, ALGORITHM=INSTANT;
