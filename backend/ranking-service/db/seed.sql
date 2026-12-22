-- tanio_ranking start data. Results, cards and boards come from the game-servers and from events.
INSERT INTO setting (name, value, updated_at) VALUES
  ('season.first-day', '"2026-12-21"', NOW(3));   -- a Monday; seasons of 28 days start here (D47). Set it before the launch, never change it after
