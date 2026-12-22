-- The switch for new payment orders (seed.sql has it too). For a database from before 2026-12-22.
INSERT IGNORE INTO setting (name, value, updated_at) VALUES ('payment.enabled', '1', NOW(3));
