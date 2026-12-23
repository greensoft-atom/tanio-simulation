-- Step 5d, part 2 (guild-battles.md §5, D184): when players got to see a contest. A draft has none, also when it is cancelled, so
-- the players' lists never show a contest that an admin only planned. For a database from before this file; run it once (MySQL
-- 8.0.28 has no ADD COLUMN IF NOT EXISTS). schema.sql has it too.
ALTER TABLE contest ADD COLUMN published_at DATETIME(3) NULL, ALGORITHM=INSTANT; -- the last column: MySQL 8.0.28 adds it at once
UPDATE contest SET published_at = created_at WHERE type = 'SEASON';
