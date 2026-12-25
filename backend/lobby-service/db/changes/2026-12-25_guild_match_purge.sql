-- Step 6c (database.md §7, D192): the nightly guild purge finds the guild matches older than 400 days by this index instead of a
-- scan of every match. For a database from before this file; run it once (an index can't be added with ALGORITHM=INSTANT). Guild
-- matches can still be read and changed while it is built. schema.sql has it too.
ALTER TABLE guild_match ADD INDEX ix_created_at (created_at), ALGORITHM=INPLACE, LOCK=NONE;
