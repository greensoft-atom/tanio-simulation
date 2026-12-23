-- Step 4b, quests (D160, D168): the number of daily quests and the start pool (seed.sql has them too). For a database
-- from before 2026-12-23. A quest whose code is there already stays as it is, so the file can run twice.
INSERT IGNORE INTO setting (name, value, updated_at) VALUES ('quest.daily-count', '5', NOW(3));

INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_KILL_10', 'DAILY', '{"en": "Destroy 10 tanks", "ko": "탱크 10대 파괴"}', 'KILL_PLAYERS', NULL, 10, '{"blue": 30, "exp": 100}', 1, 10, 10
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_KILL_10');
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_KILL_30', 'DAILY', '{"en": "Destroy 30 tanks", "ko": "탱크 30대 파괴"}', 'KILL_PLAYERS', NULL, 30, '{"blue": 30, "exp": 100}', 10, 6, 11
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_KILL_30');
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_SHAPES_50', 'DAILY', '{"en": "Destroy 50 shapes", "ko": "도형 50개 파괴"}', 'DESTROY_SHAPES', NULL, 50, '{"blue": 30, "exp": 100}', 1, 10, 20
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_SHAPES_50');
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_SHAPES_200', 'DAILY', '{"en": "Destroy 200 shapes", "ko": "도형 200개 파괴"}', 'DESTROY_SHAPES', NULL, 200, '{"blue": 30, "exp": 100}', 10, 6, 21
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_SHAPES_200');
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_PLAY_15', 'DAILY', '{"en": "Play for 15 minutes", "ko": "15분 동안 플레이"}', 'PLAY_MINUTES', NULL, 15, '{"blue": 30, "exp": 100}', 1, 10, 30
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_PLAY_15');
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_PLAY_FFA_30', 'DAILY', '{"en": "Play FFA for 30 minutes", "ko": "FFA에서 30분 동안 플레이"}', 'PLAY_MINUTES', 'FFA', 30, '{"blue": 30, "exp": 100}', 5, 8, 31
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_PLAY_FFA_30');
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_PLAY_60', 'DAILY', '{"en": "Play for 60 minutes", "ko": "60분 동안 플레이"}', 'PLAY_MINUTES', NULL, 60, '{"blue": 30, "exp": 100}', 20, 4, 32
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_PLAY_60');
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_SCORE_10K', 'DAILY', '{"en": "Earn 10,000 points", "ko": "점수 10,000점 획득"}', 'EARN_SCORE', NULL, 10000, '{"blue": 30, "exp": 100}', 1, 10, 40
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_SCORE_10K');
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_SCORE_30K', 'DAILY', '{"en": "Earn 30,000 points", "ko": "점수 30,000점 획득"}', 'EARN_SCORE', NULL, 30000, '{"blue": 30, "exp": 100}', 15, 5, 41
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_SCORE_30K');
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_GEMS_20', 'DAILY', '{"en": "Collect 20 gems", "ko": "보석 20개 수집"}', 'COLLECT_GEMS', NULL, 20, '{"blue": 30, "exp": 100}', 1, 10, 50
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_GEMS_20');
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_GEMS_60', 'DAILY', '{"en": "Collect 60 gems", "ko": "보석 60개 수집"}', 'COLLECT_GEMS', NULL, 60, '{"blue": 30, "exp": 100}', 10, 6, 51
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_GEMS_60');
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort)
  SELECT 'D_LEVEL_30', 'DAILY', '{"en": "Reach battle level 30", "ko": "전투 레벨 30 달성"}', 'REACH_BATTLE_LEVEL', NULL, 30, '{"blue": 30, "exp": 100}', 1, 8, 60
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'D_LEVEL_30');

-- Overall quests: each one opens when the one before it is completed.
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_LEVEL_10', 'OVERALL', '{"en": "Reach player level 10", "ko": "플레이어 레벨 10 달성"}', 'REACH_PLAYER_LEVEL', 10, '{"blue": 200}', NULL, 100
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'O_LEVEL_10');
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_LOGIN_7', 'OVERALL', '{"en": "Play on 7 days", "ko": "7일 동안 접속"}', 'LOGIN_DAYS', 7, '{"blue": 200}', NULL, 110
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'O_LOGIN_7');
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_KILL_100', 'OVERALL', '{"en": "Destroy 100 tanks", "ko": "탱크 100대 파괴"}', 'KILL_PLAYERS', 100, '{"blue": 200}', NULL, 120
  FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'O_KILL_100');
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_LEVEL_25', 'OVERALL', '{"en": "Reach player level 25", "ko": "플레이어 레벨 25 달성"}', 'REACH_PLAYER_LEVEL', 25, '{"blue": 500}', p.id, 101
  FROM quest_def p WHERE p.code = 'O_LEVEL_10' AND NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'O_LEVEL_25');
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_LEVEL_50', 'OVERALL', '{"en": "Reach player level 50", "ko": "플레이어 레벨 50 달성"}', 'REACH_PLAYER_LEVEL', 50, '{"blue": 1000}', p.id, 102
  FROM quest_def p WHERE p.code = 'O_LEVEL_25' AND NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'O_LEVEL_50');
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_LOGIN_30', 'OVERALL', '{"en": "Play on 30 days", "ko": "30일 동안 접속"}', 'LOGIN_DAYS', 30, '{"blue": 500}', p.id, 111
  FROM quest_def p WHERE p.code = 'O_LOGIN_7' AND NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'O_LOGIN_30');
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_LOGIN_100', 'OVERALL', '{"en": "Play on 100 days", "ko": "100일 동안 접속"}', 'LOGIN_DAYS', 100, '{"blue": 1000}', p.id, 112
  FROM quest_def p WHERE p.code = 'O_LOGIN_30' AND NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'O_LOGIN_100');
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_KILL_1000', 'OVERALL', '{"en": "Destroy 1,000 tanks", "ko": "탱크 1,000대 파괴"}', 'KILL_PLAYERS', 1000, '{"blue": 500}', p.id, 121
  FROM quest_def p WHERE p.code = 'O_KILL_100' AND NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'O_KILL_1000');
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_KILL_10000', 'OVERALL', '{"en": "Destroy 10,000 tanks", "ko": "탱크 10,000대 파괴"}', 'KILL_PLAYERS', 10000, '{"blue": 1000}', p.id, 122
  FROM quest_def p WHERE p.code = 'O_KILL_1000' AND NOT EXISTS (SELECT 1 FROM quest_def WHERE code = 'O_KILL_10000');
