-- Step 4f, the guild tags on the boards and the profile card (guild.md §9, D173): the count of the joins and leaves of a
-- player, which GuildMembershipChanged carries. For a database from before this file; run it once (MySQL 8.0.28 has no
-- ADD COLUMN IF NOT EXISTS). schema.sql has it too. Then, after the deploy: POST /admin/lobby/guilds/send-cards once.
ALTER TABLE player_card ADD COLUMN guild_version BIGINT NOT NULL DEFAULT 0; -- the last column: MySQL 8.0.28 adds it at once (INSTANT)
