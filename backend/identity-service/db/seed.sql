-- Start data of tanio_identity. Loaded after schema.sql by every "db reset". Change it freely.

INSERT INTO setting (name, value, updated_at) VALUES
  ('client.min-version', '"1.0.0"', NOW(3)),   -- older clients must update (D106)
  ('maintenance',        '0',       NOW(3)),   -- 1 = only admins can log in
  ('gamedata.version',   '1',       NOW(3));
