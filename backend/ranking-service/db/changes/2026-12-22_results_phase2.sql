-- Results, statistics and boards of Phase 2 (ranking.md §9, D133). For a database made before 2026-12-22. schema.sql has it too.
ALTER TABLE life_result
  ADD COLUMN earned BIGINT NOT NULL AFTER score,
  ADD COLUMN active_seconds INT NOT NULL AFTER gems;

ALTER TABLE player_card
  DROP INDEX ix_level_total_exp,
  DROP COLUMN total_exp,
  ADD COLUMN level_reached_at DATETIME(3) NULL AFTER level,
  ADD COLUMN deleted BOOLEAN NOT NULL DEFAULT FALSE AFTER hidden,
  ADD KEY ix_hidden_level_level_reached_at (hidden, level DESC, level_reached_at),
  ADD KEY ix_deleted_hidden (deleted, hidden);

CREATE TABLE setting (
  name       VARCHAR(60) COLLATE ascii_bin NOT NULL,
  value      JSON NOT NULL,
  updated_by BIGINT NULL,
  updated_at DATETIME(3) NOT NULL,
  PRIMARY KEY (name)
);

INSERT INTO setting (name, value, updated_at) VALUES ('season.first-day', '"2026-12-21"', NOW(3));
