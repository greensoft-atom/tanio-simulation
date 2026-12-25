-- Step 6a, the room reserve for tournaments (guild-battles.md §5.3, D188): the setting of how far ahead the lobby keeps rooms free
-- for tournament games (0: no reserve). For a database from before this file; run it once. seed.sql has it too.
INSERT IGNORE INTO setting (name, value, updated_at) VALUES
  ('contest.room-reserve-minutes', '10', NOW(3));
