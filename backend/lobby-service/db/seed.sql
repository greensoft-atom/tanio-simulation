-- Start data of tanio_social. Loaded after schema.sql by every "db reset". Change it freely.

-- The switches of the game-servers (D116, D131): every node gets them within a second. A mode is 1 (players can start it) or 0
-- (closed; running rooms play on). A mode also needs its game data file and its code on the game-servers: FFA, 2 Teams and 4 Teams have both now.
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
  ('guild-war.open-hours',     '[]', NOW(3)),   -- the ranked queue: ["18:00-23:00", ...] in UTC; empty list = always open
  ('guild-war.rated-per-pair', '3',  NOW(3)),   -- rated wars of the same two guilds per game day; later ones count for nothing
  ('guild-war.paid-matches',   '10', NOW(3)),   -- guild matches per guild and game day that pay the treasury
  ('guild.create-blue',        '500', NOW(3)),  -- the fee of a new guild (guild.md §1)
  ('guild.create-level',       '10', NOW(3)),   -- the player level needed to create one
  ('guild.exp-per-kill',       '1',  NOW(3)),   -- guild exp per kill of a member in a team mode (guild.md §2)
  ('guild.exp-per-win',        '10', NOW(3)),   -- guild exp per qualified match win of a member (guild.md §2)
  ('guild.treasury-blue-per-member', '20', NOW(3)),  -- treasury income per winning member of a match (guild.md §3)
  ('guild.treasury-blue-per-kill',   '1',  NOW(3)),  -- and per kill of those members
  ('guild.treasury-min-members',     '2',  NOW(3)),  -- winning members needed for an income
  ('guild.treasury-daily-cap',       '1000', NOW(3)),  -- income from matches per guild and game day
  ('guild.treasury-member-hours',    '24', NOW(3)),  -- a member that long earns for the treasury and may get payouts
  ('guild.payout-daily-cap',         '1000', NOW(3)),  -- blue gems an account may get from payouts per game day, all guilds
  ('contest.enabled',                '0',  NOW(3)),  -- 1: the lobby makes the season contest; running contests go on either way (D184)
  ('contest.close-after-minutes',    '30', NOW(3)),  -- a season closes at the latest so long after its end, open guild matches or not
  ('contest.season-min-wars',        '10', NOW(3)),  -- ranked wars in the season that a guild needs to be placed
  ('contest.room-reserve-minutes',   '10', NOW(3)),  -- rooms are kept free for the tournament games due so far ahead; 0: none (D188)
  ('season.first-day', '"2026-12-21"', NOW(3));  -- a Monday, the value of ranking-service (D182): the admin page sets both

-- 20 guild levels: exp to the next level = 1000 x level, member limit 20 + 2 per level (at most 50),
-- treasury bonus 2 % per level.
INSERT INTO guild_level_rule (level, exp_to_next, member_cap, treasury_bonus_pct)
WITH RECURSIVE n (l) AS (SELECT 1 UNION ALL SELECT l + 1 FROM n WHERE l < 20)
SELECT l, 1000 * l, LEAST(50, 20 + 2 * (l - 1)), 2 * l FROM n;

-- Quick chat and emotes (lobby.md §9, D140): ids are fixed by hand and never used again; sort orders the lists of the client.
-- A new text: a new id. An admin switches entries on and off (PUT /api/v1/admin/lobby/catalog/...).
INSERT INTO chat_phrase (id, code, text, sort) VALUES
  (1, 'HELLO', '{"en": "Hello!", "ko": "안녕하세요!"}', 10),
  (2, 'GOOD_LUCK', '{"en": "Good luck!", "ko": "행운을 빌어요!"}', 20),
  (3, 'LETS_PLAY', '{"en": "Let''s play!", "ko": "같이 해요!"}', 30),
  (4, 'READY', '{"en": "I''m ready!", "ko": "준비됐어요!"}', 40),
  (5, 'WAIT', '{"en": "Wait for me!", "ko": "잠깐만 기다려요!"}', 50),
  (6, 'ONE_MORE', '{"en": "One more game?", "ko": "한 판 더?"}', 60),
  (7, 'FOLLOW_ME', '{"en": "Follow me!", "ko": "따라와요!"}', 70),
  (8, 'HELP', '{"en": "Help!", "ko": "도와줘요!"}', 80),
  (9, 'ATTACK', '{"en": "Attack!", "ko": "공격!"}', 90),
  (10, 'DEFEND', '{"en": "Defend!", "ko": "방어!"}', 100),
  (11, 'RETREAT', '{"en": "Retreat!", "ko": "후퇴!"}', 110),
  (12, 'NICE_SHOT', '{"en": "Nice shot!", "ko": "나이스 샷!"}', 120),
  (13, 'WELL_PLAYED', '{"en": "Well played!", "ko": "잘했어요!"}', 130),
  (14, 'GOOD_GAME', '{"en": "Good game!", "ko": "좋은 게임이었어요!"}', 140),
  (15, 'THANKS', '{"en": "Thanks!", "ko": "고마워요!"}', 150),
  (16, 'SORRY', '{"en": "Sorry!", "ko": "미안해요!"}', 160),
  (17, 'YES', '{"en": "Yes", "ko": "네"}', 170),
  (18, 'NO', '{"en": "No", "ko": "아니요"}', 180),
  (19, 'BRB', '{"en": "Be right back", "ko": "금방 올게요"}', 190),
  (20, 'BYE', '{"en": "Bye!", "ko": "잘 가요!"}', 200);

INSERT INTO emoticon (id, code, sprite, sort) VALUES
  (1, 'SMILE', 'emote_smile', 10),
  (2, 'LAUGH', 'emote_laugh', 20),
  (3, 'WINK', 'emote_wink', 30),
  (4, 'COOL', 'emote_cool', 40),
  (5, 'SURPRISED', 'emote_surprised', 50),
  (6, 'CRY', 'emote_cry', 60),
  (7, 'ANGRY', 'emote_angry', 70),
  (8, 'THUMBS_UP', 'emote_thumbs_up', 80),
  (9, 'HEART', 'emote_heart', 90),
  (10, 'FIRE', 'emote_fire', 100),
  (11, 'SKULL', 'emote_skull', 110),
  (12, 'GG', 'emote_gg', 120);

-- Guild battle commands of leaders and vices in team rooms (guild.md §4, step 4f, D173). The ids are one byte in the game protocol.
INSERT INTO guild_command (id, code, text, needs_ping, sort) VALUES
  (1, 'ATTACK', '{"en": "Attack here!", "ko": "여기를 공격!"}', TRUE, 10),
  (2, 'DEFEND', '{"en": "Defend here!", "ko": "여기를 지켜!"}', TRUE, 20),
  (3, 'LOOK', '{"en": "Look here!", "ko": "여기를 봐!"}', TRUE, 30),
  (4, 'FOLLOW_ME', '{"en": "Follow me!", "ko": "나를 따라와!"}', FALSE, 40),
  (5, 'REGROUP', '{"en": "Regroup!", "ko": "다시 모여!"}', FALSE, 50),
  (6, 'RETREAT', '{"en": "Retreat!", "ko": "후퇴!"}', FALSE, 60),
  (7, 'CAPTURE_A', '{"en": "Take dominator A!", "ko": "점령지 A를 점령!"}', FALSE, 70),
  (8, 'CAPTURE_B', '{"en": "Take dominator B!", "ko": "점령지 B를 점령!"}', FALSE, 80),
  (9, 'CAPTURE_C', '{"en": "Take dominator C!", "ko": "점령지 C를 점령!"}', FALSE, 90),
  (10, 'CAPTURE_D', '{"en": "Take dominator D!", "ko": "점령지 D를 점령!"}', FALSE, 100);
