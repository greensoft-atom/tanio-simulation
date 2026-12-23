-- Step 4e, matches (D171): the guild exp of a member's qualified win (seed.sql has it too). For a database from before 2026-12-23.
INSERT IGNORE INTO setting (name, value, updated_at) VALUES ('guild.exp-per-win', '10', NOW(3));
