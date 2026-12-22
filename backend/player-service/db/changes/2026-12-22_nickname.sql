-- Nickname changes (D108): the waiting time and the filter. For a database from before 2026-12-22.
INSERT IGNORE INTO setting (name, value, updated_at) VALUES ('nickname.change-days', '30', NOW(3));

CREATE TABLE blocked_word (
  word       VARCHAR(32) NOT NULL,
  whole_name BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (word)
);

-- The same start list as in seed.sql.
INSERT INTO blocked_word (word, whole_name, created_at) VALUES
  ('admin', FALSE, NOW(3)), ('administrator', FALSE, NOW(3)), ('moderator', FALSE, NOW(3)), ('gamemaster', FALSE, NOW(3)),
  ('system', FALSE, NOW(3)), ('tanio', FALSE, NOW(3)), ('gm', TRUE, NOW(3)), ('운영자', FALSE, NOW(3)), ('관리자', FALSE, NOW(3)),
  ('운영진', FALSE, NOW(3)),
  ('fuck', FALSE, NOW(3)), ('shit', FALSE, NOW(3)), ('bitch', FALSE, NOW(3)), ('cunt', FALSE, NOW(3)), ('asshole', FALSE, NOW(3)),
  ('nigger', FALSE, NOW(3)), ('faggot', FALSE, NOW(3)), ('whore', FALSE, NOW(3)), ('rape', FALSE, NOW(3)), ('hitler', FALSE, NOW(3)),
  ('nazi', FALSE, NOW(3)), ('ass', TRUE, NOW(3)), ('dick', TRUE, NOW(3)),
  ('시발', FALSE, NOW(3)), ('씨발', FALSE, NOW(3)), ('씨빨', FALSE, NOW(3)), ('병신', FALSE, NOW(3)), ('개새끼', FALSE, NOW(3)),
  ('좆', FALSE, NOW(3)), ('존나', FALSE, NOW(3)), ('지랄', FALSE, NOW(3)), ('니미', FALSE, NOW(3)), ('애미', FALSE, NOW(3));
