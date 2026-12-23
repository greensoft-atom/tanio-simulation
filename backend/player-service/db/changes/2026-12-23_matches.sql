-- Step 4e, matches (D171): the player exp of a qualified win (seed.sql has it too). For a database from before 2026-12-23.
INSERT IGNORE INTO setting (name, value, updated_at) VALUES ('battle.win-bonus-exp', '100', NOW(3));
