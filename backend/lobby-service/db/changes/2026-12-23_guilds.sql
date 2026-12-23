-- Step 3e, guilds (guild.md §7, D154). seed.sql and schema.sql have the same. For a database from before 2026-12-23.
-- The job guild-fees looks for guilds still CREATING after 2 minutes.
ALTER TABLE guild ADD KEY ix_status_created_at (status, created_at);
INSERT IGNORE INTO setting (name, value, updated_at) VALUES
  ('guild.create-blue',  '500', NOW(3)),
  ('guild.create-level', '10',  NOW(3)),
  ('guild.exp-per-kill', '1',   NOW(3));
