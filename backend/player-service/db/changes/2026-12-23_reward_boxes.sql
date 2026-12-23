-- Step 4a, reward boxes (D159): the birthday gift (seed.sql has it too). For a database from before 2026-12-23.
INSERT IGNORE INTO setting (name, value, updated_at) VALUES ('reward.birthday-blue', '300', NOW(3));
-- The boxes of one campaign, when an admin moves its end.
ALTER TABLE reward_box ADD KEY ix_source_source_ref (source, source_ref);
