-- tanio_ranking: all tables of ranking-service. This file is the original: edit it freely, then
--   1. reset the dev database (Eclipse: "db reset ranking", dev server: env/db.sh reset ranking)
--   2. change the Java entity and start the service. It stops with a message if a column is missing or has another type.
-- For a database that must keep its data, also write the ALTER into changes/<date>_<what>.sql.
-- COLLATE ascii_bin = codes and keys: compared exactly, ABC is not abc. All other text ignores case and accents.
-- Columns are NOT NULL unless they say NULL. Times are UTC. Rules and reasons: docs/backend/database.md,
-- all tables on one page: docs/backend/database-schema.md.

-- ====================================================================================================
-- Results, statistics and boards
-- ====================================================================================================

-- Copy of name, tag and level of the guilds, filled only by GuildChanged of lobby (D173). A disbanded guild keeps its row
-- without a tag. Kept: forever (one short row per guild).
CREATE TABLE guild_card (
  guild_id BIGINT NOT NULL,
  name     VARCHAR(32) NOT NULL,
  tag      VARCHAR(8) NULL,
  level    INT NOT NULL,
  version  BIGINT NOT NULL,       -- older events are ignored
  PRIMARY KEY (guild_id)
);

-- One life of one player. The biggest table. Kept: 35 days (one season + one week).
CREATE TABLE life_result (
  life_id           BINARY(16) NOT NULL,                     -- made by the game-server. A second delivery of the same life is ignored
  account_id        BIGINT NOT NULL,
  guild_id          BIGINT NULL,                             -- guild at the time of the match (from the ticket)
  match_id          BINARY(16) NULL,                         -- the final life of a match (MATCH_END) only
  mode              VARCHAR(16) COLLATE ascii_bin NOT NULL,
  node              INT NOT NULL,                            -- game-server number
  room_id           VARCHAR(24) COLLATE ascii_bin NOT NULL,
  started_at        DATETIME(3) NOT NULL,
  ended_at          DATETIME(3) NOT NULL,
  score             BIGINT NOT NULL,                         -- battle exp at the end: boards and statistics
  earned            BIGINT NOT NULL,                         -- exp gained in this life (score minus the exp at the start): rewards
  battle_level      INT NOT NULL,                            -- highest battle level
  kills             INT NOT NULL,
  bot_kills         INT NOT NULL,
  shapes            INT NOT NULL,
  gems              INT NOT NULL,                            -- number of gems collected, not their value in blue
  active_seconds    INT NOT NULL,                            -- alive and not idle
  items_used        JSON NULL,                               -- {"MINE": 2}
  end_reason        VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- KILLED, LEFT, DISCONNECTED, KICKED, DRAIN, ROOM_ERROR, MATCH_END, MATCH_START
  killer_account_id BIGINT NULL,                             -- empty for bots and shapes
  received_at       DATETIME(3) NOT NULL,                    -- later than ended_at if the result was waiting in the spool
  PRIMARY KEY (life_id),
  KEY ix_account_id_ended_at (account_id, ended_at),
  KEY ix_ended_at (ended_at)
);

-- One match (Domination; later Tag, Guild War, Guild Clash), from the match part of the final lives (D163, D171). Kept: 35 days.
CREATE TABLE match_result (
  match_id       BINARY(16) NOT NULL,                     -- made by the game-server
  mode           VARCHAR(16) COLLATE ascii_bin NOT NULL,
  guild_match_id BIGINT NULL,                             -- id in tanio_social.guild_match: a Guild War room (step 4g)
  node           INT NOT NULL,
  room_id        VARCHAR(24) COLLATE ascii_bin NOT NULL,
  started_at     DATETIME(3) NOT NULL,
  ended_at       DATETIME(3) NOT NULL,
  winner_team    INT NULL,                                -- empty = a draw, or no winner (DRAIN)
  end_reason     VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- GOAL, TIME, FORFEIT, DRAIN, VOID (a guild match)
  counted        BOOLEAN NOT NULL,                        -- every team had enough humans for half of it; never after a drain
  players        INT NULL,                                -- how many final lives it has (step 4f); empty from an older game-server
  data           JSON NULL,                               -- team scores (not filled yet)
  received_at    DATETIME(3) NOT NULL,                    -- the first final life that arrived
  PRIMARY KEY (match_id),
  KEY ix_ended_at (ended_at)
);

-- One player in the room at the end of a match: from its final life (endReason MATCH_END).
CREATE TABLE match_participant (
  match_id     BINARY(16) NOT NULL,
  account_id   BIGINT NOT NULL,
  team         INT NOT NULL,
  guild_id     BIGINT NULL,
  won          BOOLEAN NULL,                            -- empty = a draw, or no winner
  qualified    BOOLEAN NOT NULL,                        -- a counted match, active long enough: wins, rewards and quests count
  score        BIGINT NOT NULL,                         -- exp earned in the match, all its lives
  kills        INT NOT NULL,                            -- all its lives
  play_seconds INT NOT NULL,                            -- active seconds in the match
  ended_at     DATETIME(3) NOT NULL,                    -- of the match
  place        INT NULL,                                -- Guild Clash: the place of its side (1-4, shared when alike)
  team_score   INT NULL,                                -- Guild Clash: the points of its side
  PRIMARY KEY (match_id, account_id),
  KEY ix_account_id_ended_at (account_id, ended_at),
  CONSTRAINT fk_match_participant_match_id FOREIGN KEY (match_id) REFERENCES match_result(match_id) ON DELETE CASCADE
);

CREATE TABLE player_stats (
  account_id   BIGINT NOT NULL,
  mode         VARCHAR(16) COLLATE ascii_bin NOT NULL,
  games        BIGINT NOT NULL DEFAULT 0,               -- lives
  wins         BIGINT NOT NULL DEFAULT 0,
  kills        BIGINT NOT NULL DEFAULT 0,               -- without bots
  deaths       BIGINT NOT NULL DEFAULT 0,
  best_score   BIGINT NOT NULL DEFAULT 0,
  play_seconds BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (account_id, mode)
);

-- Kept: daily 35 days, weekly 13 weeks, seasons and all-time forever. The board "level" isn't stored here, it's read
-- directly from player_card.
CREATE TABLE leaderboard_entry (
  board      VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- score, kills, wins, guild, guild_rating
  mode       VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- - for guild boards
  period_key VARCHAR(10) COLLATE ascii_bin NOT NULL,
  subject_id BIGINT NOT NULL,                         -- account, or guild for the guild boards
  value      BIGINT NOT NULL,                         -- score = best life; kills and wins = sum of the period; guild boards = last value sent by lobby
  reached_at DATETIME(3) NOT NULL,                    -- at equal values, who was first is higher
  PRIMARY KEY (board, mode, period_key, subject_id),
  KEY ix_board_mode_period_key_value_reached_at (board, mode, period_key, value DESC, reached_at)
);

-- Copy of the visible profile, filled by ProfileChanged, hidden included. The guild comes with it (D173).
CREATE TABLE player_card (
  account_id       BIGINT NOT NULL,
  nickname         VARCHAR(32) NOT NULL,
  tag              INT NOT NULL,
  avatar           VARCHAR(40) COLLATE ascii_bin NULL,  -- item code
  level            INT NOT NULL DEFAULT 1,
  level_reached_at DATETIME(3) NULL,                    -- the level board: at the same level, who reached it first is higher
  vip_level        INT NOT NULL DEFAULT 0,
  guild_id         BIGINT NULL,
  hidden           BOOLEAN NOT NULL DEFAULT FALSE,      -- banned or deleted: not shown on boards
  deleted          BOOLEAN NOT NULL DEFAULT FALSE,      -- the account is deleted: its statistics answer 404
  profile_version  BIGINT NOT NULL DEFAULT 0,           -- an older ProfileChanged is ignored
  PRIMARY KEY (account_id),
  KEY ix_hidden_level_level_reached_at (hidden, level DESC, level_reached_at),  -- the level board and its ranks, from the index alone
  KEY ix_deleted_hidden (deleted, hidden)                                     -- the banned players, subtracted from the ranks of the boards
);

-- ====================================================================================================
-- Common tables: the same in several schemas, used by tanio-common
-- ====================================================================================================

-- One event for one receiver. An event with two receivers = two rows. Kept: 3 days after sending.
CREATE TABLE outbox (
  id              BIGINT NOT NULL AUTO_INCREMENT,                           -- sending order
  event_id        BINARY(16) NOT NULL,                                      -- the receiver uses it to skip duplicates
  destination     VARCHAR(16) COLLATE ascii_bin NOT NULL,                   -- player, ranking, lobby
  type            VARCHAR(40) COLLATE ascii_bin NOT NULL,                   -- for example ResultRecorded
  aggregate_id    BIGINT NOT NULL,                                          -- account or guild. Events of the same aggregate are sent in order
  payload         JSON NOT NULL,
  status          VARCHAR(8) COLLATE ascii_bin NOT NULL DEFAULT 'PENDING',  -- PENDING, WAITING (refused, tried again later), SENT, DEAD (refused 20 times, needs a person)
  attempts        INT NOT NULL DEFAULT 0,                                   -- refused by the receiver. "Receiver not reachable" isn't counted
  next_attempt_at DATETIME(3) NULL,                                         -- only WAITING: the time of the next attempt
  last_error      VARCHAR(255) NULL,
  created_at      DATETIME(3) NOT NULL,
  sent_at         DATETIME(3) NULL,
  PRIMARY KEY (id),
  KEY ix_destination_status_id (destination, status, id),
  KEY ix_created_at (created_at)
);

-- The inbox: event ids that are already handled. Kept: 14 days.
CREATE TABLE processed_event (
  event_id     BINARY(16) NOT NULL,                     -- written in the same transaction as the effect of the event
  type         VARCHAR(40) COLLATE ascii_bin NOT NULL,
  processed_at DATETIME(3) NOT NULL,
  PRIMARY KEY (event_id),
  KEY ix_processed_at (processed_at)
);

-- Switches that an admin changes while the server runs. Everything else is in the YAML config.
CREATE TABLE setting (
  name       VARCHAR(60) COLLATE ascii_bin NOT NULL,  -- list in docs/backend/database-schema.md
  value      JSON NOT NULL,
  updated_by BIGINT NULL,
  updated_at DATETIME(3) NOT NULL,
  PRIMARY KEY (name)
);

-- Every admin action. Kept: forever.
CREATE TABLE admin_audit (
  id               BIGINT NOT NULL AUTO_INCREMENT,
  admin_account_id BIGINT NOT NULL,
  action           VARCHAR(60) COLLATE ascii_bin NOT NULL,  -- for example GEMS_CHANGE
  target_type      VARCHAR(24) COLLATE ascii_bin NULL,      -- ACCOUNT, GUILD, OFFER, ...
  target_id        VARCHAR(64) COLLATE ascii_bin NULL,
  reason           VARCHAR(200) NULL,
  details          JSON NULL,                               -- old and new values
  ip               VARCHAR(45) COLLATE ascii_bin NOT NULL,
  created_at       DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  KEY ix_target_type_target_id (target_type, target_id)
);

-- Makes sure that only one of the two instances runs a job.
CREATE TABLE job_lock (
  name         VARCHAR(60) COLLATE ascii_bin NOT NULL,  -- for example outbox:lobby, payment-verify, purge
  owner        VARCHAR(60) COLLATE ascii_bin NULL,      -- host + process
  locked_until DATETIME(3) NOT NULL,                    -- after this time another instance may take the job
  last_run_at  DATETIME(3) NULL,
  last_result  VARCHAR(255) NULL,
  PRIMARY KEY (name)
);

-- A notebook of the change scripts that were applied to this database (database.md section 3).
CREATE TABLE schema_change (
  file_name  VARCHAR(120) COLLATE ascii_bin NOT NULL,            -- for example 2026-12-20_add_hat.sql
  applied_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (file_name)
);
