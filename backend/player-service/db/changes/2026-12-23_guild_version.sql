-- Step 4f, the guild of a player on the profile card and the boards (guild.md §9, D173): lobby counts the joins and leaves
-- of an account, and an older GuildMembershipChanged is ignored. For a database from before this file; run it once (MySQL
-- 8.0.28 has no ADD COLUMN IF NOT EXISTS). schema.sql has it too.
ALTER TABLE player ADD COLUMN guild_version BIGINT NOT NULL DEFAULT 0; -- the last column: MySQL 8.0.28 adds it at once (INSTANT)
