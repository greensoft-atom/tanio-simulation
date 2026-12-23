-- Step 5c, challenges at a time (guild-battles.md §4, D183): the stat policy of a challenge (NORMAL or EQUAL; the rule set and
-- starts_at were there already), and when both guilds were reminded of an agreed one. The new status AGREED needs no change. For a
-- database from before this file; run it once (MySQL 8.0.28 has no ADD COLUMN IF NOT EXISTS). schema.sql has it too.
ALTER TABLE guild_challenge
  ADD COLUMN stat_policy VARCHAR(16) COLLATE ascii_bin NOT NULL DEFAULT 'NORMAL',
  ADD COLUMN reminded_at DATETIME(3) NULL,
  ALGORITHM=INSTANT; -- the last columns: MySQL 8.0.28 adds them at once
