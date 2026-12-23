-- Step 4e, match results (ranking.md §11, D171). For a database made before 2026-12-23: the match tables were never written
-- before, so the new NOT NULL columns need no values. schema.sql has it too.
ALTER TABLE match_result
  ADD COLUMN counted BOOLEAN NOT NULL AFTER end_reason,
  ADD COLUMN received_at DATETIME(3) NOT NULL AFTER data;

ALTER TABLE match_participant
  MODIFY COLUMN won BOOLEAN NULL,
  ADD COLUMN qualified BOOLEAN NOT NULL AFTER won,
  ADD COLUMN ended_at DATETIME(3) NOT NULL AFTER play_seconds,
  DROP INDEX ix_account_id_match_id,
  ADD KEY ix_account_id_ended_at (account_id, ended_at);
