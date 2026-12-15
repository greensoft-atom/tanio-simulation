-- Start data of tanio_social. Loaded after schema.sql by every "db reset". Change it freely.
-- Phrases, emoticons and guild commands (chat_phrase, emoticon, guild_command) follow with the lobby.

INSERT INTO setting (name, value, updated_at) VALUES
  ('modes.enabled',        '["FFA"]', NOW(3)),   -- the modes that players can choose
  ('bots.enabled',         'true',    NOW(3)),
  ('guild-war.open-hours', '[]',      NOW(3));   -- empty list = always open

-- 20 guild levels: exp to the next level = 1000 x level, member limit 20 + 2 per level (at most 50),
-- treasury bonus 2 % per level.
INSERT INTO guild_level_rule (level, exp_to_next, member_cap, treasury_bonus_pct)
WITH RECURSIVE n (l) AS (SELECT 1 UNION ALL SELECT l + 1 FROM n WHERE l < 20)
SELECT l, 1000 * l, LEAST(50, 20 + 2 * (l - 1)), 2 * l FROM n;
