-- tanio_social: all tables of lobby-service. This file is the original: edit it freely, then
--   1. reset the dev database (Eclipse: "db reset lobby", dev server: env/db.sh reset lobby)
--   2. change the Java entity and start the service. It stops with a message if a column is missing or has another type.
-- For a database that must keep its data, also write the ALTER into changes/<date>_<what>.sql.
-- COLLATE ascii_bin = codes and keys: compared exactly, ABC is not abc. All other text ignores case and accents.
-- Columns are NOT NULL unless they say NULL. Times are UTC. Rules and reasons: docs/backend/database.md,
-- all tables on one page: docs/backend/database-schema.md.

-- ====================================================================================================
-- Players, friends, presence
-- ====================================================================================================

-- The copy of the public card, filled by ProfileChanged (lobby.md §8). Like the one in ranking, plus last_seen_at and guild_version.
CREATE TABLE player_card (
  account_id      BIGINT NOT NULL,
  nickname        VARCHAR(32) NOT NULL,
  tag             INT NOT NULL,
  avatar          VARCHAR(40) COLLATE ascii_bin NULL,  -- item code
  level           INT NOT NULL DEFAULT 1,
  vip_level       INT NOT NULL DEFAULT 0,
  guild_id        BIGINT NULL,
  hidden          BOOLEAN NOT NULL DEFAULT FALSE,      -- banned or deleted: never shown to others
  profile_version BIGINT NOT NULL DEFAULT 0,           -- an older ProfileChanged is ignored
  last_seen_at    DATETIME(3) NULL,                    -- written when the player goes offline
  guild_version   BIGINT NOT NULL DEFAULT 0,           -- +1 for every join and leave: GuildMembershipChanged carries it (D173)
  PRIMARY KEY (account_id),
  KEY ix_nickname_tag (nickname, tag)                  -- search: Name#0042 exactly, or a name prefix
);

-- Two rows per friendship (A -> B and B -> A), written and deleted in one transaction. So "my friends" needs one
-- simple index. At most 200 friends.
CREATE TABLE friendship (
  account_id BIGINT NOT NULL,
  friend_id  BIGINT NOT NULL,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (account_id, friend_id)
);

-- Only open requests. Accept and decline delete the row. Kept: 30 days.
CREATE TABLE friend_request (
  id              BIGINT NOT NULL AUTO_INCREMENT,
  from_account_id BIGINT NOT NULL,
  to_account_id   BIGINT NOT NULL,
  created_at      DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_from_account_id_to_account_id (from_account_id, to_account_id),
  KEY ix_to_account_id (to_account_id),
  KEY ix_created_at (created_at)
);

-- At most 500 per account.
CREATE TABLE block (
  account_id         BIGINT NOT NULL,
  blocked_account_id BIGINT NOT NULL,
  created_at         DATETIME(3) NOT NULL,
  PRIMARY KEY (account_id, blocked_account_id),
  KEY ix_blocked_account_id (blocked_account_id)   -- a deleted account leaves the lists of others; admins see who blocked a player
);

-- One online period. Kept: 90 days.
CREATE TABLE presence_session (
  id                BIGINT NOT NULL AUTO_INCREMENT,
  account_id        BIGINT NOT NULL,
  connected_at      DATETIME(3) NOT NULL,
  disconnected_at   DATETIME(3) NULL,                        -- empty = online. After a lobby restart, open rows are closed with LOBBY_RESTART
  ip                VARCHAR(45) COLLATE ascii_bin NOT NULL,
  client_version    VARCHAR(20) COLLATE ascii_bin NOT NULL,
  disconnect_reason VARCHAR(24) COLLATE ascii_bin NULL,       -- CLIENT, LOST, LOBBY_RESTART, or a close of the lobby: BAD_MESSAGE, TOKEN_EXPIRED, BANNED, SILENT, REPLACED, ADMIN, TOO_MANY_MESSAGES, SLOW, LOBBY_STOP
  PRIMARY KEY (id),
  KEY ix_account_id_connected_at (account_id, connected_at),
  KEY ix_connected_at (connected_at),
  KEY ix_disconnected_at (disconnected_at)
);

-- Players online, one row per node and minute, written by lobby from its status poll. Kept: 13 months.
CREATE TABLE ccu_history (
  at_minute DATETIME(3) NOT NULL,
  node      VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- game-1, game-2, lobby
  players   INT NOT NULL,
  rooms     INT NOT NULL,
  PRIMARY KEY (at_minute, node)
);

CREATE TABLE chat_phrase (
  id      INT NOT NULL,                            -- sent over the network, so fixed by hand
  code    VARCHAR(40) COLLATE ascii_bin NOT NULL,
  text    JSON NOT NULL,                           -- per language
  sort    INT NOT NULL DEFAULT 0,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  PRIMARY KEY (id),
  UNIQUE KEY uq_code (code)
);

CREATE TABLE emoticon (
  id      INT NOT NULL,
  code    VARCHAR(40) COLLATE ascii_bin NOT NULL,
  sprite  VARCHAR(60) COLLATE ascii_bin NOT NULL,
  sort    INT NOT NULL DEFAULT 0,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  PRIMARY KEY (id),
  UNIQUE KEY uq_code (code)
);

CREATE TABLE guild_command (
  id         INT NOT NULL,
  code       VARCHAR(40) COLLATE ascii_bin NOT NULL,
  text       JSON NOT NULL,
  needs_ping BOOLEAN NOT NULL DEFAULT FALSE,
  sort       INT NOT NULL DEFAULT 0,
  enabled    BOOLEAN NOT NULL DEFAULT TRUE,
  PRIMARY KEY (id),
  UNIQUE KEY uq_code (code)
);

-- ====================================================================================================
-- Guild
-- ====================================================================================================

-- Every transaction that changes something of a guild locks this row first. Never deleted as a row, because old
-- matches point to it; only a guild whose fee was refused (still CREATING) is deleted (database.md §5).
CREATE TABLE guild (
  id                BIGINT NOT NULL AUTO_INCREMENT,
  name              VARCHAR(32) NOT NULL,                                      -- 3-16 characters. After disbanding ~<id>, so the name is free again
  tag               VARCHAR(8) NULL,                                           -- 2-4 characters. Empty after disbanding
  status            VARCHAR(16) COLLATE ascii_bin NOT NULL,                    -- CREATING (fee not paid yet), ACTIVE, DISBANDED
  join_policy       VARCHAR(16) COLLATE ascii_bin NOT NULL DEFAULT 'REQUEST',  -- OPEN, REQUEST, CLOSED
  min_level_to_join INT NOT NULL DEFAULT 1,
  leader_id         BIGINT NOT NULL,
  level             INT NOT NULL DEFAULT 1,
  exp               BIGINT NOT NULL DEFAULT 0,                                 -- inside the current level
  treasury_blue     BIGINT NOT NULL DEFAULT 0,
  member_count      INT NOT NULL DEFAULT 1,
  version           BIGINT NOT NULL DEFAULT 1,                                 -- +1 for every change of name, tag or level
  created_at        DATETIME(3) NOT NULL,
  disbanded_at      DATETIME(3) NULL,
  tournament_id     BIGINT NULL,                                               -- checked in to this tournament (D186): no queue, no challenge
  tournament_until  DATETIME(3) NULL,                                          -- until then at the latest, also if the lobby forgot to end it
  PRIMARY KEY (id),
  UNIQUE KEY uq_name (name),
  UNIQUE KEY uq_tag (tag),
  KEY ix_status_created_at (status, created_at),                               -- the job guild-fees: CREATING after 2 minutes
  KEY ix_tournament_id (tournament_id),                                        -- the end or cancel of a tournament frees its guilds
  CONSTRAINT ck_guild CHECK (treasury_blue >= 0)
);

CREATE TABLE guild_member (
  account_id BIGINT NOT NULL,                         -- one guild per player
  guild_id   BIGINT NOT NULL,
  role       VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- LEADER, VICE, MEMBER
  joined_at  DATETIME(3) NOT NULL,                    -- for the 24 h rules
  PRIMARY KEY (account_id),
  CONSTRAINT fk_guild_member_guild_id FOREIGN KEY (guild_id) REFERENCES guild(id)
);

-- Join requests: open 7 days; reject and cancel close them (expires_at = now), so a repeat within an hour notifies
-- nobody again (D156). Kept: 1 day after expires_at.
CREATE TABLE guild_join_request (
  id         BIGINT NOT NULL AUTO_INCREMENT,
  guild_id   BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  created_at DATETIME(3) NOT NULL,
  expires_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_guild_id_account_id (guild_id, account_id),
  KEY ix_account_id (account_id),
  KEY ix_expires_at (expires_at),
  CONSTRAINT fk_guild_join_request_guild_id FOREIGN KEY (guild_id) REFERENCES guild(id)
);

-- Invites: open 7 days; decline and cancel close them (expires_at = now). Kept: 1 day after expires_at.
CREATE TABLE guild_invite (
  id         BIGINT NOT NULL AUTO_INCREMENT,
  guild_id   BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  invited_by BIGINT NOT NULL,
  created_at DATETIME(3) NOT NULL,
  expires_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_guild_id_account_id (guild_id, account_id),
  KEY ix_account_id (account_id),
  KEY ix_expires_at (expires_at),
  CONSTRAINT fk_guild_invite_guild_id FOREIGN KEY (guild_id) REFERENCES guild(id)
);

-- The newest wait of a player who left a guild or was kicked (24 h). One row per player, so it isn't purged.
CREATE TABLE guild_cooldown (
  account_id BIGINT NOT NULL,
  until_at   DATETIME(3) NOT NULL,  -- can't join another guild before this time
  PRIMARY KEY (account_id)
);

-- 20 rows.
CREATE TABLE guild_level_rule (
  level              INT NOT NULL,
  exp_to_next        BIGINT NOT NULL,
  member_cap         INT NOT NULL,
  treasury_bonus_pct INT NOT NULL,
  PRIMARY KEY (level)
);

CREATE TABLE guild_stats (
  guild_id      BIGINT NOT NULL,
  matches       BIGINT NOT NULL DEFAULT 0,
  wins          BIGINT NOT NULL DEFAULT 0,
  kills         BIGINT NOT NULL DEFAULT 0,
  play_seconds  BIGINT NOT NULL DEFAULT 0,
  rating        INT NOT NULL DEFAULT 1000,
  rating_season INT NOT NULL,               -- the season of the last rated war (0, none yet, counts as 1); per season passed halfway back to 1000 (D182)
  ranked_wars   INT NOT NULL DEFAULT 0,     -- rated Guild Wars played; the rating board shows guilds with one or more
  PRIMARY KEY (guild_id),
  KEY ix_rating (rating DESC),
  CONSTRAINT fk_guild_stats_guild_id FOREIGN KEY (guild_id) REFERENCES guild(id)
);

-- Points per week and per season. A new period starts with a new row, so nothing has to be set to 0 on Monday.
-- Kept: weekly rows 13 weeks (the nightly guild purge), seasons forever.
CREATE TABLE guild_points (
  guild_id    BIGINT NOT NULL,
  period_key  VARCHAR(10) COLLATE ascii_bin NOT NULL,  -- 2026-W51 or S3
  points      BIGINT NOT NULL DEFAULT 0,
  ranked_wars INT NOT NULL DEFAULT 0,                  -- not by forfeit; 10 are needed for a place in the season
  rating      INT NULL,                                -- a season row: the rating after the last rated war of the season (D182)
  PRIMARY KEY (guild_id, period_key),
  KEY ix_period_key (period_key)
);

-- Counters of one guild and one game day, for the daily limits. Kept: 35 days.
CREATE TABLE guild_daily (
  guild_id         BIGINT NOT NULL,
  game_day         DATE NOT NULL,
  team_income_blue BIGINT NOT NULL DEFAULT 0,  -- income from matches of this game day, at most guild.treasury-daily-cap
  paid_matches     INT NOT NULL DEFAULT 0,     -- matches that paid
  PRIMARY KEY (guild_id, game_day),
  KEY ix_game_day (game_day)
);

-- The ledger of the treasury, with the same rules as wallet_tx. Kept: 13 months, the corrections of admins (ADMIN) for ever.
CREATE TABLE guild_treasury_tx (
  id            BIGINT NOT NULL AUTO_INCREMENT,
  guild_id      BIGINT NOT NULL,
  delta         BIGINT NOT NULL,
  balance_after BIGINT NOT NULL,
  reason        VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- MATCH, GUILD_MATCH, CONTEST, PAYOUT, ADMIN, DISBAND
  ref_id        VARCHAR(64) COLLATE ascii_bin NOT NULL,  -- match id, guild match id, contest id, payout id, audit id; DISBAND: -
  created_at    DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_guild_id_reason_ref_id (guild_id, reason, ref_id),
  KEY ix_guild_id_id (guild_id, id),
  KEY ix_created_at (created_at)
);

-- Gems from the treasury to one member. Kept: 13 months.
CREATE TABLE guild_payout (
  id            BIGINT NOT NULL AUTO_INCREMENT,  -- payout id, also the ledger reference on both sides
  guild_id      BIGINT NOT NULL,
  account_id    BIGINT NOT NULL,
  amount        BIGINT NOT NULL,
  by_account_id BIGINT NOT NULL,                 -- the leader
  phrase_id     INT NULL,                        -- a predefined phrase instead of a free text note (D22: no free text between players)
  created_at    DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  KEY ix_guild_id (guild_id),
  KEY ix_created_at (created_at)
);

-- Blue gems that an account got from guild payouts on a game day, from all guilds: at most guild.payout-daily-cap (guild.md §3).
CREATE TABLE guild_payout_daily (
  account_id BIGINT NOT NULL,
  game_day   DATE NOT NULL,
  blue       BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (account_id, game_day),
  KEY ix_game_day (game_day)
);

-- ====================================================================================================
-- Guild matches and contests
-- ====================================================================================================

-- Kept: 90 days.
CREATE TABLE guild_challenge (
  id               BIGINT NOT NULL AUTO_INCREMENT,
  from_guild_id    BIGINT NOT NULL,
  to_guild_id      BIGINT NOT NULL,
  players_per_side INT NOT NULL,
  rule_set         VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- KILLS, DOMINATION
  starts_at        DATETIME(3) NULL,                        -- empty = now
  status           VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- OPEN, AGREED (at a time), ACCEPTED, DECLINED, CANCELLED, EXPIRED
  created_by       BIGINT NOT NULL,
  guild_match_id   BIGINT NULL,
  created_at       DATETIME(3) NOT NULL,
  expires_at       DATETIME(3) NOT NULL,                    -- OPEN: answer by then; AGREED: start by then
  stat_policy      VARCHAR(16) COLLATE ascii_bin NOT NULL DEFAULT 'NORMAL',  -- NORMAL, EQUAL
  reminded_at      DATETIME(3) NULL,                        -- notify GUILD_CHALLENGE_SOON sent, 5 min before starts_at
  PRIMARY KEY (id),
  KEY ix_from_guild_id_status (from_guild_id, status),
  KEY ix_to_guild_id_status (to_guild_id, status),
  KEY ix_status_expires_at (status, expires_at),
  KEY ix_created_at (created_at),
  KEY ix_guild_match_id (guild_match_id)
);

CREATE TABLE contest (
  id                     BIGINT NOT NULL AUTO_INCREMENT,
  type                   VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- SEASON, POINTS, TOURNAMENT
  season_key             VARCHAR(10) COLLATE ascii_bin NULL,      -- S3 for a season, so a season can't be created twice
  name                   JSON NOT NULL,
  rules                  JSON NOT NULL,                           -- modes, points per kill, players per side, rule set
  prizes                 JSON NOT NULL,
  stat_policy            VARCHAR(16) COLLATE ascii_bin NOT NULL,
  min_guild_level        INT NOT NULL DEFAULT 1,
  max_guilds             INT NULL,
  registration_opens_at  DATETIME(3) NULL,
  registration_closes_at DATETIME(3) NULL,
  starts_at              DATETIME(3) NOT NULL,
  ends_at                DATETIME(3) NOT NULL,
  status                 VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- DRAFT, REGISTRATION, RUNNING, CLOSING, FINISHED, CANCELLED
  created_by             BIGINT NULL,
  created_at             DATETIME(3) NOT NULL,
  published_at           DATETIME(3) NULL,                        -- players see it from then on; a season contest at once
  PRIMARY KEY (id),
  UNIQUE KEY uq_season_key (season_key),
  KEY ix_status_starts_at (status, starts_at)
);

CREATE TABLE contest_entry (
  contest_id    BIGINT NOT NULL,
  guild_id      BIGINT NOT NULL,
  status        VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- REGISTERED (beyond max_guilds it waits), CHECKED_IN, ACTIVE, OUT
  seed          INT NULL,
  points        BIGINT NOT NULL DEFAULT 0,
  final_place   INT NULL,
  registered_at DATETIME(3) NOT NULL,
  PRIMARY KEY (contest_id, guild_id),
  KEY ix_guild_id (guild_id),
  KEY ix_contest_id_points (contest_id, points DESC, guild_id),  -- the standings of a points event, in their order
  CONSTRAINT fk_contest_entry_contest_id FOREIGN KEY (contest_id) REFERENCES contest(id)
);

CREATE TABLE contest_roster (
  contest_id BIGINT NOT NULL,
  account_id BIGINT NOT NULL,                 -- one roster per player and contest
  guild_id   BIGINT NOT NULL,
  substitute BOOLEAN NOT NULL DEFAULT FALSE,
  PRIMARY KEY (contest_id, account_id),
  KEY ix_contest_id_guild_id (contest_id, guild_id),
  CONSTRAINT fk_contest_roster_contest_id FOREIGN KEY (contest_id) REFERENCES contest(id)
);

CREATE TABLE contest_bracket (
  contest_id      BIGINT NOT NULL,
  round           INT NOT NULL,
  slot            INT NOT NULL,
  guild_a         BIGINT NULL,
  guild_b         BIGINT NULL,
  wins_a          INT NOT NULL DEFAULT 0,  -- for the best-of-3 final
  wins_b          INT NOT NULL DEFAULT 0,
  winner_guild_id BIGINT NULL,
  starts_at       DATETIME(3) NOT NULL,
  status          VARCHAR(16) COLLATE ascii_bin NOT NULL DEFAULT 'WAITING',  -- WAITING, DUE, PLAYING, DECIDED
  decided_at      DATETIME(3) NULL,                                          -- decided without a winner: both are out
  PRIMARY KEY (contest_id, round, slot),
  CONSTRAINT fk_contest_bracket_contest_id FOREIGN KEY (contest_id) REFERENCES contest(id)
);

CREATE TABLE contest_member_score (
  contest_id BIGINT NOT NULL,
  account_id BIGINT NOT NULL,
  guild_id   BIGINT NOT NULL,
  points     BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (contest_id, account_id),
  KEY ix_contest_id_guild_id_points (contest_id, guild_id, points DESC),
  CONSTRAINT fk_contest_member_score_contest_id FOREIGN KEY (contest_id) REFERENCES contest(id)
);

CREATE TABLE contest_prize (
  contest_id    BIGINT NOT NULL,
  guild_id      BIGINT NOT NULL,
  place         INT NULL,
  treasury_blue BIGINT NOT NULL DEFAULT 0,
  box_reward    JSON NULL,                  -- personal reward box for each player who took part
  paid_at       DATETIME(3) NULL,
  PRIMARY KEY (contest_id, guild_id),
  CONSTRAINT fk_contest_prize_contest_id FOREIGN KEY (contest_id) REFERENCES contest(id)
);

-- A few hundred rows per day. Kept: ended matches 400 days (the nightly guild purge, with their sides and players), the
-- matches of contests forever. The unique key stops the scheduler from creating the same bracket match twice. Outside a contest
-- its columns are empty, and MySQL allows any number of empty keys.
CREATE TABLE guild_match (
  id               BIGINT NOT NULL AUTO_INCREMENT,                           -- guildMatchId
  kind             VARCHAR(16) COLLATE ascii_bin NOT NULL,                   -- RANKED, CHALLENGE, CLASH, CONTEST
  players_per_side INT NOT NULL,                                             -- 5 or 10
  rule_set         VARCHAR(16) COLLATE ascii_bin NOT NULL,                   -- KILLS, DOMINATION, CLASH
  stat_policy      VARCHAR(16) COLLATE ascii_bin NOT NULL DEFAULT 'NORMAL',  -- NORMAL, EQUAL
  rated            BOOLEAN NOT NULL,                                         -- decided at the start: the 4th war of the same two guilds on one day isn't rated
  paid             BOOLEAN NOT NULL,                                         -- a rated war or a Guild Clash pays; guild-war.paid-matches a day is checked at the result
  contest_id       BIGINT NULL,
  bracket_round    INT NULL,
  bracket_slot     INT NULL,
  game_no          INT NULL,                                                 -- 1-3 in a best-of-3 final, otherwise 1
  attempt          INT NOT NULL DEFAULT 1,                                   -- 2 = replayed after a VOID match
  status           VARCHAR(16) COLLATE ascii_bin NOT NULL,                   -- CREATED, RESERVED (the room is open), FINISHED, VOID
  node             INT NULL,
  room_id          VARCHAR(24) COLLATE ascii_bin NULL,
  match_id         BINARY(16) NULL,                                          -- the result in tanio_ranking
  scheduled_at     DATETIME(3) NULL,
  started_at       DATETIME(3) NULL,
  ended_at         DATETIME(3) NULL,
  deadline_at      DATETIME(3) NULL,
  end_reason       VARCHAR(16) COLLATE ascii_bin NULL,                       -- GOAL, TIME, FORFEIT; VOID, DRAIN, NO_ROOM, START_FAILED, TIMEOUT, ADMIN
  created_at       DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_contest_id_bracket_round_bracket_slot_game_no_attempt (contest_id, bracket_round, bracket_slot, game_no, attempt),
  KEY ix_status_scheduled_at (status, scheduled_at),
  KEY ix_status_deadline_at (status, deadline_at),
  KEY ix_created_at (created_at),
  CONSTRAINT fk_guild_match_contest_id FOREIGN KEY (contest_id) REFERENCES contest(id)
);

CREATE TABLE guild_match_side (
  guild_match_id  BIGINT NOT NULL,
  team            INT NOT NULL,               -- 1 Blue, 2 Red, 3 Green, 4 Purple
  guild_id        BIGINT NOT NULL,
  score           INT NOT NULL DEFAULT 0,     -- kills in a war, the side's points in a Guild Clash
  place           INT NULL,                   -- 1 the winner (both after a draw), 2 the loser; 1-4 in a Guild Clash
  rating_before   INT NULL,
  rating_after    INT NULL,
  treasury_reward BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (guild_match_id, team),
  KEY ix_guild_id_guild_match_id (guild_id, guild_match_id),
  CONSTRAINT fk_guild_match_side_guild_match_id FOREIGN KEY (guild_match_id) REFERENCES guild_match(id)
);

CREATE TABLE guild_match_player (
  guild_match_id BIGINT NOT NULL,
  account_id     BIGINT NOT NULL,
  team           INT NOT NULL,
  played         BOOLEAN NOT NULL DEFAULT FALSE,
  kills          INT NOT NULL DEFAULT 0,
  seconds        BIGINT NOT NULL DEFAULT 0,  -- active seconds in the match
  PRIMARY KEY (guild_match_id, account_id),
  KEY ix_account_id (account_id),
  CONSTRAINT fk_guild_match_player_guild_match_id FOREIGN KEY (guild_match_id) REFERENCES guild_match(id)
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

-- The answer to a client request with an Idempotency-Key, so a repeat returns the same answer. Kept: 2 days.
CREATE TABLE idempotent_request (
  account_id   BIGINT NOT NULL,
  idem_key     VARCHAR(64) COLLATE ascii_bin NOT NULL,  -- the header value
  endpoint     VARCHAR(80) COLLATE ascii_bin NOT NULL,  -- for example POST /me/features/3/upgrade
  request_hash VARCHAR(64) COLLATE ascii_bin NOT NULL,  -- SHA-256 of endpoint and body. Same key with another body -> error 409
  status_code  INT NOT NULL,                            -- only successful answers are stored
  response     JSON NULL,
  created_at   DATETIME(3) NOT NULL,
  PRIMARY KEY (account_id, idem_key),
  KEY ix_created_at (created_at)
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

-- Switches that an admin changes while the server runs. Everything else is in the YAML config.
CREATE TABLE setting (
  name       VARCHAR(60) COLLATE ascii_bin NOT NULL,  -- list in docs/backend/database-schema.md
  value      JSON NOT NULL,
  updated_by BIGINT NULL,
  updated_at DATETIME(3) NOT NULL,
  PRIMARY KEY (name)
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
