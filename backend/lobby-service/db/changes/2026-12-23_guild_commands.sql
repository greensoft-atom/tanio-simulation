-- Step 4f, part 2: the guild battle commands (guild.md §4, D173). For a database from before 2026-12-23; it can run twice.
INSERT IGNORE INTO guild_command (id, code, text, needs_ping, sort) VALUES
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
