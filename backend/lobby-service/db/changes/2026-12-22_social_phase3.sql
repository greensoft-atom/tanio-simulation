-- Step 3a (D139). player_card is filled by ProfileChanged, which has no total exp. For a database from before 2026-12-22.
-- The table is still empty there, so the copy that MySQL 8.0.28 makes for DROP COLUMN takes no time.
ALTER TABLE player_card DROP COLUMN total_exp, ALGORITHM=INPLACE, LOCK=NONE;

-- A deleted account leaves the block lists of others (lobby.md §8).
ALTER TABLE block ADD KEY ix_blocked_account_id (blocked_account_id), ALGORITHM=INPLACE, LOCK=NONE;
