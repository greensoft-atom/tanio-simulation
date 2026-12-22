-- The switches of the game-servers are numbers now (D116, D131): one per mode, bots on or off, bots per room. seed.sql has them
-- too. For a database from before 2026-12-22.
INSERT IGNORE INTO setting (name, value, updated_at) VALUES
  ('mode.FFA.enabled',         '1',  NOW(3)),
  ('mode.TEAMS2.enabled',      '0',  NOW(3)),
  ('mode.TEAMS4.enabled',      '0',  NOW(3)),
  ('mode.TAG.enabled',         '0',  NOW(3)),
  ('mode.MAZE.enabled',        '0',  NOW(3)),
  ('mode.DOMINATION.enabled',  '0',  NOW(3)),
  ('mode.GUILD_WAR.enabled',   '0',  NOW(3)),
  ('mode.GUILD_CLASH.enabled', '0',  NOW(3)),
  ('bots.fill-to',             '8',  NOW(3));
UPDATE setting SET value = CAST('1' AS JSON) WHERE name = 'bots.enabled' AND value = CAST('true' AS JSON);
UPDATE setting SET value = CAST('0' AS JSON) WHERE name = 'bots.enabled' AND value = CAST('false' AS JSON);
DELETE FROM setting WHERE name = 'modes.enabled';
