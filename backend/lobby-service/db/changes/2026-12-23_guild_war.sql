-- Step 4g, part 2, Guild War in the lobby (guild-battles.md §3-§7, D165, D175): the ranked wars of a guild for the rating board,
-- the indexes of the timeout job, of "my guild match" and of a match's challenge, and two numbers of the admin. For a database
-- from before this file; run it once (MySQL 8.0.28 has no ADD COLUMN IF NOT EXISTS). schema.sql and seed.sql have it too.
ALTER TABLE guild_stats ADD COLUMN ranked_wars INT NOT NULL DEFAULT 0; -- the last column: MySQL 8.0.28 adds it at once (INSTANT)
ALTER TABLE guild_match ADD KEY ix_status_deadline_at (status, deadline_at);
ALTER TABLE guild_match_player ADD KEY ix_account_id (account_id),
  RENAME COLUMN score TO seconds; -- active seconds in the match, as MatchRecorded has them; the table had no rows yet
ALTER TABLE guild_challenge ADD KEY ix_guild_match_id (guild_match_id);
INSERT IGNORE INTO setting (name, value, updated_at) VALUES
  ('guild-war.rated-per-pair', '3',  NOW(3)),
  ('guild-war.paid-matches',   '10', NOW(3));
