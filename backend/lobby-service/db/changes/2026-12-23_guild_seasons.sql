-- Step 5b, seasons in the guild data (guild-battles.md §5.1, D182): the guild's rating after its last rated war of a season on the
-- season row of guild_points, and the lobby's own season.first-day with ranking's value (the admin page sets both). For a database
-- from before this file; run it once (MySQL 8.0.28 has no ADD COLUMN IF NOT EXISTS). schema.sql and seed.sql have it too.
ALTER TABLE guild_points ADD COLUMN rating INT NULL, ALGORITHM=INSTANT; -- the last column: MySQL 8.0.28 adds it at once
-- The value of ranking-service, on the same MySQL server (database.md §1); the seed's day only if ranking has no row.
INSERT IGNORE INTO setting (name, value, updated_at)
  SELECT name, value, NOW(3) FROM tanio_ranking.setting WHERE name = 'season.first-day';
INSERT IGNORE INTO setting (name, value, updated_at) VALUES ('season.first-day', '"2026-12-21"', NOW(3));
