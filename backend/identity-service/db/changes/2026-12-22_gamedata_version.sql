-- GET /config takes the game data version from the files of tanio-game now (D112), so it changes with a release and can't
-- differ from what the game-servers have. The setting isn't used any more.
DELETE FROM setting WHERE name = 'gamedata.version';
