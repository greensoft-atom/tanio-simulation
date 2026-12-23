-- Step 4f, the guild treasury (guild.md §3, D164, D172). For a database from before 2026-12-23; it can run twice.
CREATE TABLE IF NOT EXISTS guild_payout_daily (
  account_id BIGINT NOT NULL,
  game_day   DATE NOT NULL,
  blue       BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (account_id, game_day),
  KEY ix_game_day (game_day)
);

INSERT IGNORE INTO setting (name, value, updated_at) VALUES
  ('guild.treasury-blue-per-member', '20', NOW(3)),
  ('guild.treasury-blue-per-kill',   '1',  NOW(3)),
  ('guild.treasury-min-members',     '2',  NOW(3)),
  ('guild.treasury-daily-cap',       '1000', NOW(3)),
  ('guild.treasury-member-hours',    '24', NOW(3)),
  ('guild.payout-daily-cap',         '1000', NOW(3));
