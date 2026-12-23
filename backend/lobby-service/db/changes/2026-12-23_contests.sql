-- Step 5d, the contest engine and the season contest (guild-battles.md §5, §5.1, D184): the index of the standings of a points
-- event, the state of a bracket slot, and the three settings of the contests (off at the start). The new contest status CLOSING
-- needs no change. For a database from before this file; run it once (MySQL 8.0.28 has no ADD COLUMN IF NOT EXISTS). schema.sql
-- and seed.sql have it too.
ALTER TABLE contest_entry ADD KEY ix_contest_id_points (contest_id, points);
ALTER TABLE contest_bracket
  ADD COLUMN status VARCHAR(16) COLLATE ascii_bin NOT NULL DEFAULT 'WAITING',
  ADD COLUMN decided_at DATETIME(3) NULL,
  ALGORITHM=INSTANT; -- the last columns: MySQL 8.0.28 adds them at once
INSERT IGNORE INTO setting (name, value, updated_at) VALUES
  ('contest.enabled',             '0',  NOW(3)),
  ('contest.close-after-minutes', '30', NOW(3)),
  ('contest.season-min-wars',     '10', NOW(3));
