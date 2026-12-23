-- Start data of tanio_player. Loaded after schema.sql by every "db reset". Change it freely: a running service sees
-- changed rules and prices after at most 60 seconds. This file contains Korean text: always save it as UTF-8.

INSERT INTO setting (name, value, updated_at) VALUES
  ('convert.red-to-blue',    '10',  NOW(3)),   -- 1 red gem = 10 blue gems. 0 = converting is switched off
  ('pickup.blue-per-gem',    '5',   NOW(3)),   -- value of one gem in the arena
  ('pickup.daily-cap-blue',  '300', NOW(3)),   -- highest income from arena gems per game day
  ('battle.score-per-exp',   '16',  NOW(3)),   -- player exp per life: exp of the battle / 16 ... (docs/backend/ranking.md 7)
  ('battle.exp-per-minute',  '5',   NOW(3)),   -- ... + 5 per active minute ...
  ('battle.exp-cap',         '600', NOW(3)),   -- ... at most 600 per life
  ('battle.win-bonus-exp',   '100', NOW(3)),   -- player exp for a qualified win of a match, beside the cap (ranking.md 7)
  ('bonus.cap-pct',          '25',  NOW(3)),   -- highest bonus per stat, features and VIP together
  ('cannon.levels-per-star', '16',  NOW(3)),   -- 0 = no stars
  ('exp-box.daily-limit',    '0',   NOW(3)),   -- 0 = no limit
  ('vip.points-per-red',     '10',  NOW(3)),   -- VIP points for one red gem that is spent. A blue gem always gives 1
  ('payment.enabled',        '1',   NOW(3)),   -- 0 = nobody can order gem packs. Payments that arrive are still booked
  ('nickname.change-days',   '30',  NOW(3)),   -- days between two nickname changes. The first one can be made at once
  ('battle.missing-alert',   '10',  NOW(3)),   -- the nightly check names a player who used so many items in a day without owning them
  ('reward.birthday-blue',   '300', NOW(3)),   -- the birthday gift (liveops.md 3). 0 = no birthday gifts
  ('quest.daily-count',      '5',   NOW(3));   -- daily quests per game day, 0 to 20, and the VIP extra on top (liveops.md 2.2)

-- A start for the nickname filter (D108). Add more with INSERT; they work after at most 60 seconds.
INSERT INTO blocked_word (word, whole_name, created_at) VALUES
  ('admin', FALSE, NOW(3)), ('administrator', FALSE, NOW(3)), ('moderator', FALSE, NOW(3)), ('gamemaster', FALSE, NOW(3)),
  ('system', FALSE, NOW(3)), ('tanio', FALSE, NOW(3)), ('gm', TRUE, NOW(3)), ('운영자', FALSE, NOW(3)), ('관리자', FALSE, NOW(3)),
  ('운영진', FALSE, NOW(3)),
  ('fuck', FALSE, NOW(3)), ('shit', FALSE, NOW(3)), ('bitch', FALSE, NOW(3)), ('cunt', FALSE, NOW(3)), ('asshole', FALSE, NOW(3)),
  ('nigger', FALSE, NOW(3)), ('faggot', FALSE, NOW(3)), ('whore', FALSE, NOW(3)), ('rape', FALSE, NOW(3)), ('hitler', FALSE, NOW(3)),
  ('nazi', FALSE, NOW(3)), ('ass', TRUE, NOW(3)), ('dick', TRUE, NOW(3)),
  ('시발', FALSE, NOW(3)), ('씨발', FALSE, NOW(3)), ('씨빨', FALSE, NOW(3)), ('병신', FALSE, NOW(3)), ('개새끼', FALSE, NOW(3)),
  ('좆', FALSE, NOW(3)), ('존나', FALSE, NOW(3)), ('지랄', FALSE, NOW(3)), ('니미', FALSE, NOW(3)), ('애미', FALSE, NOW(3));

-- 100 player levels (docs/backend/progression.md 3): a new grade every 5 levels with a gift of 50 x grade blue gems,
-- 1 feature point at every other level-up, 1 class choice at the levels 1, 15, 30, 45, 60, 75 and 90.
INSERT INTO player_level_rule (level, grade, exp_to_next, feature_points, class_choices, reward)
WITH RECURSIVE n (l) AS (SELECT 1 UNION ALL SELECT l + 1 FROM n WHERE l < 100)
SELECT l,
       1 + (l - 1) DIV 5,
       100 + 80 * (l - 1),
       IF(l = 1 OR (l - 1) % 5 = 0, 0, 1),
       IF(l IN (1, 15, 30, 45, 60, 75, 90), 1, 0),
       IF(l > 1 AND (l - 1) % 5 = 0, JSON_OBJECT('blue', 50 * (1 + (l - 1) DIV 5)), NULL)
FROM n;

-- 8 cannon features x 10 levels: required grade 2n - 1, price n x 100 blue or n x 10 red, bonus 2 % per level.
INSERT INTO feature_rule (feature, level, required_grade, price_blue, price_red, bonus_pct)
WITH RECURSIVE f (x) AS (SELECT 0 UNION ALL SELECT x + 1 FROM f WHERE x < 7),
               n (l) AS (SELECT 1 UNION ALL SELECT l + 1 FROM n WHERE l < 10)
SELECT x, l, 2 * l - 1, 100 * l, 10 * l, 2 * l FROM f JOIN n;

INSERT INTO vip_rule (vip_level, min_points, daily_reward_pct, stat_bonus_pct, extra_daily_quests, badge) VALUES
  (0,      0,  0, 0, 0, NULL),
  (1,   2000, 10, 1, 0, 'VIP_1'),
  (2,  10000, 20, 2, 1, 'VIP_2'),
  (3,  30000, 30, 3, 1, 'VIP_3'),
  (4,  80000, 50, 4, 2, 'VIP_4'),
  (5, 200000, 75, 5, 2, 'VIP_5');

INSERT INTO daily_login_rule (day, reward) VALUES
  (1, '{"blue": 100}'),
  (2, '{"blue": 50}'),
  (3, '{"blue": 50}'),
  (4, '{"blue": 100}'),
  (5, '{"blue": 50}'),
  (6, '{"blue": 100}'),
  (7, '{"blue": 200}');

-- Gem packs. amount_minor is in cents: 199 = 1.99 USD.
INSERT INTO payment_product (code, gems, currency, amount_minor, real_currency, sort) VALUES
  ('BLUE_1200', 1200, 'BLUE',  199, 'USD', 1),
  ('BLUE_3000', 3000, 'BLUE',  399, 'USD', 2),
  ('BLUE_8000', 8000, 'BLUE',  799, 'USD', 3),
  ('RED_100',    100, 'RED',   199, 'USD', 4),
  ('RED_300',    300, 'RED',   499, 'USD', 5),
  ('RED_1000',  1000, 'RED',  1499, 'USD', 6);

-- Everything the shop can sell (docs/backend/economy-and-shop.md 4). Rows are switched off with enabled, never deleted.

-- 10 cannon shapes: only the look of the cannon
INSERT INTO item_def (id, category, code, name, attributes, stackable, required_level) VALUES
  (1, 'CANNON_SHAPE', 'SHAPE_STANDARD', '{"en": "Standard"}', '{"style": "standard"}', FALSE, 1),
  (2, 'CANNON_SHAPE', 'SHAPE_BLUE', '{"en": "Ocean Blue"}', '{"style": "blue"}', FALSE, 5),
  (3, 'CANNON_SHAPE', 'SHAPE_GREEN', '{"en": "Forest Green"}', '{"style": "green"}', FALSE, 10),
  (4, 'CANNON_SHAPE', 'SHAPE_ORANGE', '{"en": "Sunset Orange"}', '{"style": "orange"}', FALSE, 15),
  (5, 'CANNON_SHAPE', 'SHAPE_STRIPES', '{"en": "Stripes"}', '{"style": "stripes"}', FALSE, 20),
  (6, 'CANNON_SHAPE', 'SHAPE_CAMO', '{"en": "Camouflage"}', '{"style": "camo"}', FALSE, 25),
  (7, 'CANNON_SHAPE', 'SHAPE_STEEL', '{"en": "Steel"}', '{"style": "steel"}', FALSE, 15),
  (8, 'CANNON_SHAPE', 'SHAPE_GOLD', '{"en": "Gold"}', '{"style": "gold"}', FALSE, 25),
  (9, 'CANNON_SHAPE', 'SHAPE_NEON', '{"en": "Neon Glow"}', '{"style": "neon"}', FALSE, 35),
  (10, 'CANNON_SHAPE', 'SHAPE_LAVA', '{"en": "Lava Glow"}', '{"style": "lava"}', FALSE, 45);

-- 50 avatars: the pictures of the 50 original skins
INSERT INTO item_def (id, category, code, name, attributes, stackable, required_level) VALUES
  (11, 'AVATAR', 'AVATAR_Default', '{"en": "Default"}', '{"sprite": "Default"}', FALSE, 1),
  (12, 'AVATAR', 'AVATAR_Blue', '{"en": "Blue"}', '{"sprite": "Blue"}', FALSE, 1),
  (13, 'AVATAR', 'AVATAR_Black', '{"en": "Black"}', '{"sprite": "Black"}', FALSE, 1),
  (14, 'AVATAR', 'AVATAR_BlueTexture', '{"en": "Blue Pattern"}', '{"sprite": "BlueTexture"}', FALSE, 1),
  (15, 'AVATAR', 'AVATAR_PurpleTexture', '{"en": "Purple Pattern"}', '{"sprite": "PurpleTexture"}', FALSE, 1),
  (16, 'AVATAR', 'AVATAR_Spiky', '{"en": "Spiky"}', '{"sprite": "Spiky"}', FALSE, 1),
  (17, 'AVATAR', 'AVATAR_Steam', '{"en": "Steam"}', '{"sprite": "Steam"}', FALSE, 1),
  (18, 'AVATAR', 'AVATAR_BlackSmoke', '{"en": "Black Smoke"}', '{"sprite": "BlackSmoke"}', FALSE, 1),
  (19, 'AVATAR', 'AVATAR_PurpleFireworks', '{"en": "Purple Fireworks"}', '{"sprite": "PurpleFireworks"}', FALSE, 1),
  (20, 'AVATAR', 'AVATAR_Fire', '{"en": "Fire"}', '{"sprite": "Fire"}', FALSE, 1),
  (21, 'AVATAR', 'AVATAR_Flames', '{"en": "Flames"}', '{"sprite": "Flames"}', FALSE, 1),
  (22, 'AVATAR', 'AVATAR_Exhaust', '{"en": "Exhaust"}', '{"sprite": "Exhaust"}', FALSE, 1),
  (23, 'AVATAR', 'AVATAR_Phoenix', '{"en": "Phoenix"}', '{"sprite": "Phoenix"}', FALSE, 1),
  (24, 'AVATAR', 'AVATAR_Lightning', '{"en": "Lightning"}', '{"sprite": "Lightning"}', FALSE, 1),
  (25, 'AVATAR', 'AVATAR_PurpleParticle', '{"en": "Purple Particles"}', '{"sprite": "PurpleParticle"}', FALSE, 1),
  (26, 'AVATAR', 'AVATAR_Acorn', '{"en": "Acorn"}', '{"sprite": "Acorn"}', FALSE, 10),
  (27, 'AVATAR', 'AVATAR_Lemon', '{"en": "Lemon"}', '{"sprite": "Lemon"}', FALSE, 10),
  (28, 'AVATAR', 'AVATAR_Garlic', '{"en": "Garlic"}', '{"sprite": "Garlic"}', FALSE, 10),
  (29, 'AVATAR', 'AVATAR_Apple', '{"en": "Apple"}', '{"sprite": "Apple"}', FALSE, 10),
  (30, 'AVATAR', 'AVATAR_Onion', '{"en": "Onion"}', '{"sprite": "Onion"}', FALSE, 10),
  (31, 'AVATAR', 'AVATAR_Orange', '{"en": "Orange"}', '{"sprite": "Orange"}', FALSE, 10),
  (32, 'AVATAR', 'AVATAR_Pumpkin', '{"en": "Pumpkin"}', '{"sprite": "Pumpkin"}', FALSE, 10),
  (33, 'AVATAR', 'AVATAR_Tomato', '{"en": "Tomato"}', '{"sprite": "Tomato"}', FALSE, 10),
  (34, 'AVATAR', 'AVATAR_Hambuger', '{"en": "Hamburger"}', '{"sprite": "Hambuger"}', FALSE, 10),
  (35, 'AVATAR', 'AVATAR_HamEgg', '{"en": "Ham and Egg"}', '{"sprite": "HamEgg"}', FALSE, 10),
  (36, 'AVATAR', 'AVATAR_IceCream', '{"en": "Ice Cream"}', '{"sprite": "IceCream"}', FALSE, 10),
  (37, 'AVATAR', 'AVATAR_Can', '{"en": "Can"}', '{"sprite": "Can"}', FALSE, 10),
  (38, 'AVATAR', 'AVATAR_Wheel', '{"en": "Wheel"}', '{"sprite": "Wheel"}', FALSE, 10),
  (39, 'AVATAR', 'AVATAR_Moon', '{"en": "Moon"}', '{"sprite": "Moon"}', FALSE, 10),
  (40, 'AVATAR', 'AVATAR_Ball', '{"en": "Ball"}', '{"sprite": "Ball"}', FALSE, 10),
  (41, 'AVATAR', 'AVATAR_Volleyball', '{"en": "Volleyball"}', '{"sprite": "Volleyball"}', FALSE, 10),
  (42, 'AVATAR', 'AVATAR_Football', '{"en": "Football"}', '{"sprite": "Football"}', FALSE, 10),
  (43, 'AVATAR', 'AVATAR_Top', '{"en": "Top"}', '{"sprite": "Top"}', FALSE, 10),
  (44, 'AVATAR', 'AVATAR_Drum', '{"en": "Drum"}', '{"sprite": "Drum"}', FALSE, 10),
  (45, 'AVATAR', 'AVATAR_Ufo', '{"en": "UFO"}', '{"sprite": "Ufo"}', FALSE, 10),
  (46, 'AVATAR', 'AVATAR_Hat_Army1', '{"en": "Army 1"}', '{"sprite": "Hat_Army1"}', FALSE, 20),
  (47, 'AVATAR', 'AVATAR_Hat_Modern1', '{"en": "Modern 1"}', '{"sprite": "Hat_Modern1"}', FALSE, 20),
  (48, 'AVATAR', 'AVATAR_Hat_Moden2', '{"en": "Modern 2"}', '{"sprite": "Hat_Moden2"}', FALSE, 20),
  (49, 'AVATAR', 'AVATAR_Hat_OldStyle', '{"en": "Old Style"}', '{"sprite": "Hat_OldStyle"}', FALSE, 20),
  (50, 'AVATAR', 'AVATAR_Hat_Cap', '{"en": "Cap"}', '{"sprite": "Hat_Cap"}', FALSE, 20),
  (51, 'AVATAR', 'AVATAR_Hat_Army2', '{"en": "Army 2"}', '{"sprite": "Hat_Army2"}', FALSE, 20),
  (52, 'AVATAR', 'AVATAR_Hat_Captain', '{"en": "Captain"}', '{"sprite": "Hat_Captain"}', FALSE, 20),
  (53, 'AVATAR', 'AVATAR_Hat_Style', '{"en": "Style"}', '{"sprite": "Hat_Style"}', FALSE, 20),
  (54, 'AVATAR', 'AVATAR_Hat_Old', '{"en": "Old"}', '{"sprite": "Hat_Old"}', FALSE, 20),
  (55, 'AVATAR', 'AVATAR_Hat_MafiaBrown', '{"en": "Mafia Brown"}', '{"sprite": "Hat_MafiaBrown"}', FALSE, 20),
  (56, 'AVATAR', 'AVATAR_Hat_MafiaGrey', '{"en": "Mafia Grey"}', '{"sprite": "Hat_MafiaGrey"}', FALSE, 20),
  (57, 'AVATAR', 'AVATAR_Hat_Cartoon', '{"en": "Cartoon"}', '{"sprite": "Hat_Cartoon"}', FALSE, 20),
  (58, 'AVATAR', 'AVATAR_Hat_HipHop', '{"en": "Hip Hop"}', '{"sprite": "Hat_HipHop"}', FALSE, 20),
  (59, 'AVATAR', 'AVATAR_Hat_Star', '{"en": "Star"}', '{"sprite": "Hat_Star"}', FALSE, 20),
  (60, 'AVATAR', 'AVATAR_Hat_Magic', '{"en": "Magic"}', '{"sprite": "Hat_Magic"}', FALSE, 20);

-- 50 skins: prices of the original game
INSERT INTO item_def (id, category, code, name, attributes, stackable, required_level) VALUES
  (61, 'SKIN', 'SKIN_Default', '{"en": "Default"}', '{"skin": "Default"}', FALSE, 1),
  (62, 'SKIN', 'SKIN_Blue', '{"en": "Blue"}', '{"skin": "Blue"}', FALSE, 1),
  (63, 'SKIN', 'SKIN_Black', '{"en": "Black"}', '{"skin": "Black"}', FALSE, 1),
  (64, 'SKIN', 'SKIN_BlueTexture', '{"en": "Blue Pattern"}', '{"skin": "BlueTexture"}', FALSE, 1),
  (65, 'SKIN', 'SKIN_PurpleTexture', '{"en": "Purple Pattern"}', '{"skin": "PurpleTexture"}', FALSE, 1),
  (66, 'SKIN', 'SKIN_Spiky', '{"en": "Spiky"}', '{"skin": "Spiky"}', FALSE, 1),
  (67, 'SKIN', 'SKIN_Steam', '{"en": "Steam"}', '{"skin": "Steam"}', FALSE, 1),
  (68, 'SKIN', 'SKIN_BlackSmoke', '{"en": "Black Smoke"}', '{"skin": "BlackSmoke"}', FALSE, 1),
  (69, 'SKIN', 'SKIN_PurpleFireworks', '{"en": "Purple Fireworks"}', '{"skin": "PurpleFireworks"}', FALSE, 1),
  (70, 'SKIN', 'SKIN_Fire', '{"en": "Fire"}', '{"skin": "Fire"}', FALSE, 1),
  (71, 'SKIN', 'SKIN_Flames', '{"en": "Flames"}', '{"skin": "Flames"}', FALSE, 1),
  (72, 'SKIN', 'SKIN_Exhaust', '{"en": "Exhaust"}', '{"skin": "Exhaust"}', FALSE, 1),
  (73, 'SKIN', 'SKIN_Phoenix', '{"en": "Phoenix"}', '{"skin": "Phoenix"}', FALSE, 1),
  (74, 'SKIN', 'SKIN_Lightning', '{"en": "Lightning"}', '{"skin": "Lightning"}', FALSE, 1),
  (75, 'SKIN', 'SKIN_PurpleParticle', '{"en": "Purple Particles"}', '{"skin": "PurpleParticle"}', FALSE, 1),
  (76, 'SKIN', 'SKIN_Acorn', '{"en": "Acorn"}', '{"skin": "Acorn"}', FALSE, 1),
  (77, 'SKIN', 'SKIN_Lemon', '{"en": "Lemon"}', '{"skin": "Lemon"}', FALSE, 1),
  (78, 'SKIN', 'SKIN_Garlic', '{"en": "Garlic"}', '{"skin": "Garlic"}', FALSE, 1),
  (79, 'SKIN', 'SKIN_Apple', '{"en": "Apple"}', '{"skin": "Apple"}', FALSE, 1),
  (80, 'SKIN', 'SKIN_Onion', '{"en": "Onion"}', '{"skin": "Onion"}', FALSE, 1),
  (81, 'SKIN', 'SKIN_Orange', '{"en": "Orange"}', '{"skin": "Orange"}', FALSE, 1),
  (82, 'SKIN', 'SKIN_Pumpkin', '{"en": "Pumpkin"}', '{"skin": "Pumpkin"}', FALSE, 1),
  (83, 'SKIN', 'SKIN_Tomato', '{"en": "Tomato"}', '{"skin": "Tomato"}', FALSE, 1),
  (84, 'SKIN', 'SKIN_Hambuger', '{"en": "Hamburger"}', '{"skin": "Hambuger"}', FALSE, 1),
  (85, 'SKIN', 'SKIN_HamEgg', '{"en": "Ham and Egg"}', '{"skin": "HamEgg"}', FALSE, 1),
  (86, 'SKIN', 'SKIN_IceCream', '{"en": "Ice Cream"}', '{"skin": "IceCream"}', FALSE, 1),
  (87, 'SKIN', 'SKIN_Can', '{"en": "Can"}', '{"skin": "Can"}', FALSE, 1),
  (88, 'SKIN', 'SKIN_Wheel', '{"en": "Wheel"}', '{"skin": "Wheel"}', FALSE, 1),
  (89, 'SKIN', 'SKIN_Moon', '{"en": "Moon"}', '{"skin": "Moon"}', FALSE, 1),
  (90, 'SKIN', 'SKIN_Ball', '{"en": "Ball"}', '{"skin": "Ball"}', FALSE, 1),
  (91, 'SKIN', 'SKIN_Volleyball', '{"en": "Volleyball"}', '{"skin": "Volleyball"}', FALSE, 1),
  (92, 'SKIN', 'SKIN_Football', '{"en": "Football"}', '{"skin": "Football"}', FALSE, 1),
  (93, 'SKIN', 'SKIN_Top', '{"en": "Top"}', '{"skin": "Top"}', FALSE, 1),
  (94, 'SKIN', 'SKIN_Drum', '{"en": "Drum"}', '{"skin": "Drum"}', FALSE, 1),
  (95, 'SKIN', 'SKIN_Ufo', '{"en": "UFO"}', '{"skin": "Ufo"}', FALSE, 1),
  (96, 'SKIN', 'SKIN_Hat_Army1', '{"en": "Army 1"}', '{"skin": "Hat_Army1"}', FALSE, 1),
  (97, 'SKIN', 'SKIN_Hat_Modern1', '{"en": "Modern 1"}', '{"skin": "Hat_Modern1"}', FALSE, 1),
  (98, 'SKIN', 'SKIN_Hat_Moden2', '{"en": "Modern 2"}', '{"skin": "Hat_Moden2"}', FALSE, 1),
  (99, 'SKIN', 'SKIN_Hat_OldStyle', '{"en": "Old Style"}', '{"skin": "Hat_OldStyle"}', FALSE, 1),
  (100, 'SKIN', 'SKIN_Hat_Cap', '{"en": "Cap"}', '{"skin": "Hat_Cap"}', FALSE, 1),
  (101, 'SKIN', 'SKIN_Hat_Army2', '{"en": "Army 2"}', '{"skin": "Hat_Army2"}', FALSE, 1),
  (102, 'SKIN', 'SKIN_Hat_Captain', '{"en": "Captain"}', '{"skin": "Hat_Captain"}', FALSE, 1),
  (103, 'SKIN', 'SKIN_Hat_Style', '{"en": "Style"}', '{"skin": "Hat_Style"}', FALSE, 1),
  (104, 'SKIN', 'SKIN_Hat_Old', '{"en": "Old"}', '{"skin": "Hat_Old"}', FALSE, 1),
  (105, 'SKIN', 'SKIN_Hat_MafiaBrown', '{"en": "Mafia Brown"}', '{"skin": "Hat_MafiaBrown"}', FALSE, 1),
  (106, 'SKIN', 'SKIN_Hat_MafiaGrey', '{"en": "Mafia Grey"}', '{"skin": "Hat_MafiaGrey"}', FALSE, 1),
  (107, 'SKIN', 'SKIN_Hat_Cartoon', '{"en": "Cartoon"}', '{"skin": "Hat_Cartoon"}', FALSE, 1),
  (108, 'SKIN', 'SKIN_Hat_HipHop', '{"en": "Hip Hop"}', '{"skin": "Hat_HipHop"}', FALSE, 1),
  (109, 'SKIN', 'SKIN_Hat_Star', '{"en": "Star"}', '{"skin": "Hat_Star"}', FALSE, 1),
  (110, 'SKIN', 'SKIN_Hat_Magic', '{"en": "Magic"}', '{"skin": "Hat_Magic"}', FALSE, 1);

-- 26 tank classes of tier 2 and 3
INSERT INTO item_def (id, category, code, name, attributes, stackable, required_level) VALUES
  (111, 'TANK_CLASS', 'CLASS_TripleCanon', '{"en": "Triple Gun"}', '{"class": "TripleCanon"}', FALSE, 10),
  (112, 'TANK_CLASS', 'CLASS_HexaBackCanon', '{"en": "Hexa Threat"}', '{"class": "HexaBackCanon"}', FALSE, 20),
  (113, 'TANK_CLASS', 'CLASS_PentaCanon', '{"en": "Penta Gun"}', '{"class": "PentaCanon"}', FALSE, 20),
  (114, 'TANK_CLASS', 'CLASS_Septa', '{"en": "Septa"}', '{"class": "Septa"}', FALSE, 20),
  (115, 'TANK_CLASS', 'CLASS_TripleStraightCanon', '{"en": "Attacker"}', '{"class": "TripleStraightCanon"}', FALSE, 10),
  (116, 'TANK_CLASS', 'CLASS_HexaBackStraightCanon', '{"en": "Defender"}', '{"class": "HexaBackStraightCanon"}', FALSE, 20),
  (117, 'TANK_CLASS', 'CLASS_QuadStraightCanon', '{"en": "Terminator"}', '{"class": "QuadStraightCanon"}', FALSE, 20),
  (118, 'TANK_CLASS', 'CLASS_DoubleFlankCanon', '{"en": "Double Guard"}', '{"class": "DoubleFlankCanon"}', FALSE, 10),
  (119, 'TANK_CLASS', 'CLASS_DoubleQuadFlankCanon', '{"en": "Ultra Guard"}', '{"class": "DoubleQuadFlankCanon"}', FALSE, 20),
  (120, 'TANK_CLASS', 'CLASS_HexaCanon', '{"en": "Hexa Guard"}', '{"class": "HexaCanon"}', FALSE, 20),
  (121, 'TANK_CLASS', 'CLASS_QuadCanon', '{"en": "Quad Guard"}', '{"class": "QuadCanon"}', FALSE, 10),
  (122, 'TANK_CLASS', 'CLASS_OctagonCanon', '{"en": "Octo Guard"}', '{"class": "OctagonCanon"}', FALSE, 20),
  (123, 'TANK_CLASS', 'CLASS_TripleBackCanon', '{"en": "Triple Guard"}', '{"class": "TripleBackCanon"}', FALSE, 10),
  (124, 'TANK_CLASS', 'CLASS_BigDefender', '{"en": "Big Defender"}', '{"class": "BigDefender"}', FALSE, 20),
  (125, 'TANK_CLASS', 'CLASS_PentaBackCanon', '{"en": "Penta Guard"}', '{"class": "PentaBackCanon"}', FALSE, 20),
  (126, 'TANK_CLASS', 'CLASS_DualMachineGun', '{"en": "Dual Terror"}', '{"class": "DualMachineGun"}', FALSE, 10),
  (127, 'TANK_CLASS', 'CLASS_QuadMachineGun', '{"en": "Quadra Terror"}', '{"class": "QuadMachineGun"}', FALSE, 20),
  (128, 'TANK_CLASS', 'CLASS_Hunter', '{"en": "Big Gun"}', '{"class": "Hunter"}', FALSE, 10),
  (129, 'TANK_CLASS', 'CLASS_DualHunter', '{"en": "Double Smash"}', '{"class": "DualHunter"}', FALSE, 20),
  (130, 'TANK_CLASS', 'CLASS_Triplet', '{"en": "Triplet"}', '{"class": "Triplet"}', FALSE, 10),
  (131, 'TANK_CLASS', 'CLASS_BackTrack', '{"en": "Back Track"}', '{"class": "BackTrack"}', FALSE, 20),
  (132, 'TANK_CLASS', 'CLASS_Tortoise', '{"en": "Tortoise"}', '{"class": "Tortoise"}', FALSE, 20),
  (133, 'TANK_CLASS', 'CLASS_Soultaker', '{"en": "Soultaker"}', '{"class": "Soultaker"}', FALSE, 10),
  (134, 'TANK_CLASS', 'CLASS_Berserker', '{"en": "Berserker"}', '{"class": "Berserker"}', FALSE, 20),
  (135, 'TANK_CLASS', 'CLASS_SuperSniper', '{"en": "Hard Scope"}', '{"class": "SuperSniper"}', FALSE, 10),
  (136, 'TANK_CLASS', 'CLASS_SuperbSniper', '{"en": "Elite Sniper"}', '{"class": "SuperbSniper"}', FALSE, 20);

-- 3 exp boxes
INSERT INTO item_def (id, category, code, name, attributes, stackable, required_level) VALUES
  (137, 'EXP_BOX', 'EXP_BOX_S', '{"en": "Small Exp Box", "ko": "소형 경험치 상자"}', '{"exp": 500}', FALSE, 1),
  (138, 'EXP_BOX', 'EXP_BOX_M', '{"en": "Medium Exp Box", "ko": "중형 경험치 상자"}', '{"exp": 2000}', FALSE, 1),
  (139, 'EXP_BOX', 'EXP_BOX_L', '{"en": "Large Exp Box", "ko": "대형 경험치 상자"}', '{"exp": 6000}', FALSE, 1);

-- 4 equipment for battle
INSERT INTO item_def (id, category, code, name, attributes, stackable, required_level) VALUES
  (140, 'EQUIPMENT', 'LEVEL_UP', '{"en": "Level Up", "ko": "레벨 업"}', NULL, TRUE, 1),
  (141, 'EQUIPMENT', 'MINE', '{"en": "Mine", "ko": "지뢰"}', NULL, TRUE, 1),
  (142, 'EQUIPMENT', 'CAMO_NET', '{"en": "Camouflage Net", "ko": "위장망"}', NULL, TRUE, 1),
  (143, 'EQUIPMENT', 'SCOPE', '{"en": "Detection Scope", "ko": "탐지 스코프"}', NULL, TRUE, 1);

-- Prices. The standard cannon shape, the Default avatar and the Default skin are free, so they have no offer.
-- Columns: item, price in blue, price in red (NULL = not for this currency), order in the list.
INSERT INTO shop_offer (item_def_id, price_blue, price_red, sort) VALUES
  (2, 300, NULL, 2),        -- SHAPE_BLUE
  (3, 400, NULL, 3),        -- SHAPE_GREEN
  (4, 600, NULL, 4),        -- SHAPE_ORANGE
  (5, 800, NULL, 5),        -- SHAPE_STRIPES
  (6, 1000, NULL, 6),       -- SHAPE_CAMO
  (7, NULL, 50, 7),         -- SHAPE_STEEL
  (8, NULL, 60, 8),         -- SHAPE_GOLD
  (9, NULL, 80, 9),         -- SHAPE_NEON
  (10, NULL, 100, 10),      -- SHAPE_LAVA
  (12, 100, NULL, 12),      -- AVATAR_Blue
  (13, 100, NULL, 13),      -- AVATAR_Black
  (14, 100, NULL, 14),      -- AVATAR_BlueTexture
  (15, 100, NULL, 15),      -- AVATAR_PurpleTexture
  (16, 100, NULL, 16),      -- AVATAR_Spiky
  (17, 100, NULL, 17),      -- AVATAR_Steam
  (18, 100, NULL, 18),      -- AVATAR_BlackSmoke
  (19, 100, NULL, 19),      -- AVATAR_PurpleFireworks
  (20, 100, NULL, 20),      -- AVATAR_Fire
  (21, 100, NULL, 21),      -- AVATAR_Flames
  (22, 100, NULL, 22),      -- AVATAR_Exhaust
  (23, 100, NULL, 23),      -- AVATAR_Phoenix
  (24, 100, NULL, 24),      -- AVATAR_Lightning
  (25, 100, NULL, 25),      -- AVATAR_PurpleParticle
  (26, 200, NULL, 26),      -- AVATAR_Acorn
  (27, 200, NULL, 27),      -- AVATAR_Lemon
  (28, 200, NULL, 28),      -- AVATAR_Garlic
  (29, 200, NULL, 29),      -- AVATAR_Apple
  (30, 200, NULL, 30),      -- AVATAR_Onion
  (31, 200, NULL, 31),      -- AVATAR_Orange
  (32, 200, NULL, 32),      -- AVATAR_Pumpkin
  (33, 200, NULL, 33),      -- AVATAR_Tomato
  (34, 200, NULL, 34),      -- AVATAR_Hambuger
  (35, 200, NULL, 35),      -- AVATAR_HamEgg
  (36, 200, NULL, 36),      -- AVATAR_IceCream
  (37, 200, NULL, 37),      -- AVATAR_Can
  (38, 200, NULL, 38),      -- AVATAR_Wheel
  (39, 200, NULL, 39),      -- AVATAR_Moon
  (40, 200, NULL, 40),      -- AVATAR_Ball
  (41, 200, NULL, 41),      -- AVATAR_Volleyball
  (42, 200, NULL, 42),      -- AVATAR_Football
  (43, 200, NULL, 43),      -- AVATAR_Top
  (44, 200, NULL, 44),      -- AVATAR_Drum
  (45, 200, NULL, 45),      -- AVATAR_Ufo
  (46, NULL, 30, 46),       -- AVATAR_Hat_Army1
  (47, NULL, 30, 47),       -- AVATAR_Hat_Modern1
  (48, NULL, 30, 48),       -- AVATAR_Hat_Moden2
  (49, NULL, 30, 49),       -- AVATAR_Hat_OldStyle
  (50, NULL, 30, 50),       -- AVATAR_Hat_Cap
  (51, NULL, 30, 51),       -- AVATAR_Hat_Army2
  (52, NULL, 30, 52),       -- AVATAR_Hat_Captain
  (53, NULL, 30, 53),       -- AVATAR_Hat_Style
  (54, NULL, 30, 54),       -- AVATAR_Hat_Old
  (55, NULL, 30, 55),       -- AVATAR_Hat_MafiaBrown
  (56, NULL, 30, 56),       -- AVATAR_Hat_MafiaGrey
  (57, NULL, 30, 57),       -- AVATAR_Hat_Cartoon
  (58, NULL, 30, 58),       -- AVATAR_Hat_HipHop
  (59, NULL, 30, 59),       -- AVATAR_Hat_Star
  (60, NULL, 30, 60),       -- AVATAR_Hat_Magic
  (62, 100, NULL, 62),      -- SKIN_Blue
  (63, 100, NULL, 63),      -- SKIN_Black
  (64, 200, NULL, 64),      -- SKIN_BlueTexture
  (65, 200, NULL, 65),      -- SKIN_PurpleTexture
  (66, 250, NULL, 66),      -- SKIN_Spiky
  (67, 250, NULL, 67),      -- SKIN_Steam
  (68, 250, NULL, 68),      -- SKIN_BlackSmoke
  (69, 250, NULL, 69),      -- SKIN_PurpleFireworks
  (70, 250, NULL, 70),      -- SKIN_Fire
  (71, 300, NULL, 71),      -- SKIN_Flames
  (72, 300, NULL, 72),      -- SKIN_Exhaust
  (73, 350, NULL, 73),      -- SKIN_Phoenix
  (74, 350, NULL, 74),      -- SKIN_Lightning
  (75, 350, NULL, 75),      -- SKIN_PurpleParticle
  (76, 150, NULL, 76),      -- SKIN_Acorn
  (77, 150, NULL, 77),      -- SKIN_Lemon
  (78, 200, NULL, 78),      -- SKIN_Garlic
  (79, 200, NULL, 79),      -- SKIN_Apple
  (80, 200, NULL, 80),      -- SKIN_Onion
  (81, 250, NULL, 81),      -- SKIN_Orange
  (82, 250, NULL, 82),      -- SKIN_Pumpkin
  (83, 250, NULL, 83),      -- SKIN_Tomato
  (84, 300, NULL, 84),      -- SKIN_Hambuger
  (85, 300, NULL, 85),      -- SKIN_HamEgg
  (86, 300, NULL, 86),      -- SKIN_IceCream
  (87, 300, NULL, 87),      -- SKIN_Can
  (88, 300, NULL, 88),      -- SKIN_Wheel
  (89, 350, NULL, 89),      -- SKIN_Moon
  (90, 350, NULL, 90),      -- SKIN_Ball
  (91, 350, NULL, 91),      -- SKIN_Volleyball
  (92, 350, NULL, 92),      -- SKIN_Football
  (93, 400, NULL, 93),      -- SKIN_Top
  (94, 400, NULL, 94),      -- SKIN_Drum
  (95, 400, NULL, 95),      -- SKIN_Ufo
  (96, 150, NULL, 96),      -- SKIN_Hat_Army1
  (97, 150, NULL, 97),      -- SKIN_Hat_Modern1
  (98, 150, NULL, 98),      -- SKIN_Hat_Moden2
  (99, 150, NULL, 99),      -- SKIN_Hat_OldStyle
  (100, 200, NULL, 100),    -- SKIN_Hat_Cap
  (101, 200, NULL, 101),    -- SKIN_Hat_Army2
  (102, 250, NULL, 102),    -- SKIN_Hat_Captain
  (103, 250, NULL, 103),    -- SKIN_Hat_Style
  (104, 300, NULL, 104),    -- SKIN_Hat_Old
  (105, 300, NULL, 105),    -- SKIN_Hat_MafiaBrown
  (106, 300, NULL, 106),    -- SKIN_Hat_MafiaGrey
  (107, 300, NULL, 107),    -- SKIN_Hat_Cartoon
  (108, 400, NULL, 108),    -- SKIN_Hat_HipHop
  (109, 400, NULL, 109),    -- SKIN_Hat_Star
  (110, 400, NULL, 110),    -- SKIN_Hat_Magic
  (111, 1500, 150, 111),    -- CLASS_TripleCanon
  (112, 3000, 300, 112),    -- CLASS_HexaBackCanon
  (113, 3000, 300, 113),    -- CLASS_PentaCanon
  (114, 3000, 300, 114),    -- CLASS_Septa
  (115, 1500, 150, 115),    -- CLASS_TripleStraightCanon
  (116, 3000, 300, 116),    -- CLASS_HexaBackStraightCanon
  (117, 3000, 300, 117),    -- CLASS_QuadStraightCanon
  (118, 1500, 150, 118),    -- CLASS_DoubleFlankCanon
  (119, 3000, 300, 119),    -- CLASS_DoubleQuadFlankCanon
  (120, 3000, 300, 120),    -- CLASS_HexaCanon
  (121, 1500, 150, 121),    -- CLASS_QuadCanon
  (122, 3000, 300, 122),    -- CLASS_OctagonCanon
  (123, 1500, 150, 123),    -- CLASS_TripleBackCanon
  (124, 3000, 300, 124),    -- CLASS_BigDefender
  (125, 3000, 300, 125),    -- CLASS_PentaBackCanon
  (126, 1500, 150, 126),    -- CLASS_DualMachineGun
  (127, 3000, 300, 127),    -- CLASS_QuadMachineGun
  (128, 1500, 150, 128),    -- CLASS_Hunter
  (129, 3000, 300, 129),    -- CLASS_DualHunter
  (130, 1500, 150, 130),    -- CLASS_Triplet
  (131, 3000, 300, 131),    -- CLASS_BackTrack
  (132, 3000, 300, 132),    -- CLASS_Tortoise
  (133, 1500, 150, 133),    -- CLASS_Soultaker
  (134, 3000, 300, 134),    -- CLASS_Berserker
  (135, 1500, 150, 135),    -- CLASS_SuperSniper
  (136, 3000, 300, 136),    -- CLASS_SuperbSniper
  (137, 150, 15, 137),      -- EXP_BOX_S
  (138, 500, 50, 138),      -- EXP_BOX_M
  (139, 1300, 130, 139),    -- EXP_BOX_L
  (140, 100, 10, 140),      -- LEVEL_UP
  (141, 20, 2, 141),        -- MINE
  (142, 40, 4, 142),        -- CAMO_NET
  (143, 30, 3, 143);        -- SCOPE

-- The start pool of quests (liveops.md 2, D160): 12 daily quests of 30 blue + 100 exp (D81), and 3 overall chains.
-- Kind, objective, mode, target, reward and predecessor are fixed once a quest exists; change the rest with the admin API.
INSERT INTO quest_def (code, kind, title, objective, mode_filter, target, reward, min_player_level, weight, sort) VALUES
  ('D_KILL_10', 'DAILY', '{"en": "Destroy 10 tanks", "ko": "탱크 10대 파괴"}', 'KILL_PLAYERS', NULL, 10, '{"blue": 30, "exp": 100}', 1, 10, 10),
  ('D_KILL_30', 'DAILY', '{"en": "Destroy 30 tanks", "ko": "탱크 30대 파괴"}', 'KILL_PLAYERS', NULL, 30, '{"blue": 30, "exp": 100}', 10, 6, 11),
  ('D_SHAPES_50', 'DAILY', '{"en": "Destroy 50 shapes", "ko": "도형 50개 파괴"}', 'DESTROY_SHAPES', NULL, 50, '{"blue": 30, "exp": 100}', 1, 10, 20),
  ('D_SHAPES_200', 'DAILY', '{"en": "Destroy 200 shapes", "ko": "도형 200개 파괴"}', 'DESTROY_SHAPES', NULL, 200, '{"blue": 30, "exp": 100}', 10, 6, 21),
  ('D_PLAY_15', 'DAILY', '{"en": "Play for 15 minutes", "ko": "15분 동안 플레이"}', 'PLAY_MINUTES', NULL, 15, '{"blue": 30, "exp": 100}', 1, 10, 30),
  ('D_PLAY_FFA_30', 'DAILY', '{"en": "Play FFA for 30 minutes", "ko": "FFA에서 30분 동안 플레이"}', 'PLAY_MINUTES', 'FFA', 30, '{"blue": 30, "exp": 100}', 5, 8, 31),
  ('D_PLAY_60', 'DAILY', '{"en": "Play for 60 minutes", "ko": "60분 동안 플레이"}', 'PLAY_MINUTES', NULL, 60, '{"blue": 30, "exp": 100}', 20, 4, 32),
  ('D_SCORE_10K', 'DAILY', '{"en": "Earn 10,000 points", "ko": "점수 10,000점 획득"}', 'EARN_SCORE', NULL, 10000, '{"blue": 30, "exp": 100}', 1, 10, 40),
  ('D_SCORE_30K', 'DAILY', '{"en": "Earn 30,000 points", "ko": "점수 30,000점 획득"}', 'EARN_SCORE', NULL, 30000, '{"blue": 30, "exp": 100}', 15, 5, 41),
  ('D_GEMS_20', 'DAILY', '{"en": "Collect 20 gems", "ko": "보석 20개 수집"}', 'COLLECT_GEMS', NULL, 20, '{"blue": 30, "exp": 100}', 1, 10, 50),
  ('D_GEMS_60', 'DAILY', '{"en": "Collect 60 gems", "ko": "보석 60개 수집"}', 'COLLECT_GEMS', NULL, 60, '{"blue": 30, "exp": 100}', 10, 6, 51),
  ('D_LEVEL_30', 'DAILY', '{"en": "Reach battle level 30", "ko": "전투 레벨 30 달성"}', 'REACH_BATTLE_LEVEL', NULL, 30, '{"blue": 30, "exp": 100}', 1, 8, 60);

-- Overall quests: each one opens when the one before it is completed.
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_LEVEL_10', 'OVERALL', '{"en": "Reach player level 10", "ko": "플레이어 레벨 10 달성"}', 'REACH_PLAYER_LEVEL', 10, '{"blue": 200}', NULL, 100
UNION ALL
  SELECT 'O_LOGIN_7', 'OVERALL', '{"en": "Play on 7 days", "ko": "7일 동안 접속"}', 'LOGIN_DAYS', 7, '{"blue": 200}', NULL, 110
UNION ALL
  SELECT 'O_KILL_100', 'OVERALL', '{"en": "Destroy 100 tanks", "ko": "탱크 100대 파괴"}', 'KILL_PLAYERS', 100, '{"blue": 200}', NULL, 120;
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_LEVEL_25', 'OVERALL', '{"en": "Reach player level 25", "ko": "플레이어 레벨 25 달성"}', 'REACH_PLAYER_LEVEL', 25, '{"blue": 500}', id, 101 FROM quest_def WHERE code = 'O_LEVEL_10';
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_LEVEL_50', 'OVERALL', '{"en": "Reach player level 50", "ko": "플레이어 레벨 50 달성"}', 'REACH_PLAYER_LEVEL', 50, '{"blue": 1000}', id, 102 FROM quest_def WHERE code = 'O_LEVEL_25';
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_LOGIN_30', 'OVERALL', '{"en": "Play on 30 days", "ko": "30일 동안 접속"}', 'LOGIN_DAYS', 30, '{"blue": 500}', id, 111 FROM quest_def WHERE code = 'O_LOGIN_7';
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_LOGIN_100', 'OVERALL', '{"en": "Play on 100 days", "ko": "100일 동안 접속"}', 'LOGIN_DAYS', 100, '{"blue": 1000}', id, 112 FROM quest_def WHERE code = 'O_LOGIN_30';
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_KILL_1000', 'OVERALL', '{"en": "Destroy 1,000 tanks", "ko": "탱크 1,000대 파괴"}', 'KILL_PLAYERS', 1000, '{"blue": 500}', id, 121 FROM quest_def WHERE code = 'O_KILL_100';
INSERT INTO quest_def (code, kind, title, objective, target, reward, prev_quest_id, sort)
  SELECT 'O_KILL_10000', 'OVERALL', '{"en": "Destroy 10,000 tanks", "ko": "탱크 10,000대 파괴"}', 'KILL_PLAYERS', 10000, '{"blue": 1000}', id, 122 FROM quest_def WHERE code = 'O_KILL_1000';
