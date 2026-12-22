-- The settings of the player exp per life (seed.sql has them too, docs/backend/ranking.md 7). For a database from before
-- step 2e.
INSERT IGNORE INTO setting (name, value, updated_at) VALUES
  ('battle.score-per-exp',  '16',  NOW(3)),
  ('battle.exp-per-minute', '5',   NOW(3)),
  ('battle.exp-cap',        '600', NOW(3));
