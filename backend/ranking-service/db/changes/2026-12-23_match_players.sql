-- Step 4f, the number of final lives of a match (ranking.md §11, D172): MatchRecorded to the lobby and the nightly check
-- "matches". For a database from before this file; run it once (MySQL 8.0.28 has no ADD COLUMN IF NOT EXISTS).
-- schema.sql has it too.
ALTER TABLE match_result ADD COLUMN players INT NULL AFTER counted;
