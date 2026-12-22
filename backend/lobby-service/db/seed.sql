-- Start data of tanio_social. Loaded after schema.sql by every "db reset". Change it freely.
-- Phrases, emoticons and guild commands (chat_phrase, emoticon, guild_command) follow with the lobby.

-- The switches of the game-servers (D116, D131): every node gets them within a second. A mode is 1 (players can start it) or 0
-- (closed; running rooms play on). A mode also needs its game data file and its code on the game-servers: only FFA has both now.
INSERT INTO setting (name, value, updated_at) VALUES
  ('mode.FFA.enabled',         '1',  NOW(3)),
  ('mode.TEAMS2.enabled',      '0',  NOW(3)),
  ('mode.TEAMS4.enabled',      '0',  NOW(3)),
  ('mode.TAG.enabled',         '0',  NOW(3)),
  ('mode.MAZE.enabled',        '0',  NOW(3)),
  ('mode.DOMINATION.enabled',  '0',  NOW(3)),
  ('mode.GUILD_WAR.enabled',   '0',  NOW(3)),
  ('mode.GUILD_CLASH.enabled', '0',  NOW(3)),
  ('bots.enabled',             '1',  NOW(3)),   -- 0: no new bots; the bots in the rooms leave at their next death
  ('bots.fill-to',             '8',  NOW(3)),   -- a room with humans is filled with bots up to this many tanks (0-20)
  ('guild-war.open-hours',     '[]', NOW(3));   -- empty list = always open

-- 20 guild levels: exp to the next level = 1000 x level, member limit 20 + 2 per level (at most 50),
-- treasury bonus 2 % per level.
INSERT INTO guild_level_rule (level, exp_to_next, member_cap, treasury_bonus_pct)
WITH RECURSIVE n (l) AS (SELECT 1 UNION ALL SELECT l + 1 FROM n WHERE l < 20)
SELECT l, 1000 * l, LEAST(50, 20 + 2 * (l - 1)), 2 * l FROM n;
