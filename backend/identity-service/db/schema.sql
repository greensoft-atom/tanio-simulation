-- tanio_identity: all tables of identity-service. This file is the original: edit it freely, then
--   1. reset the dev database (Eclipse: "db reset identity", dev server: env/db.sh reset identity)
--   2. change the Java entity and start the service. It stops with a message if a column is missing or has another type.
-- For a database that must keep its data, also write the ALTER into changes/<date>_<what>.sql.
-- COLLATE ascii_bin = codes and keys: compared exactly, ABC is not abc. All other text ignores case and accents.
-- Columns are NOT NULL unless they say NULL. Times are UTC. Rules and reasons: docs/backend/database.md,
-- all tables on one page: docs/backend/database-schema.md.

-- One login. Never deleted as a row.
CREATE TABLE account (
  id            BIGINT NOT NULL AUTO_INCREMENT,                           -- the account id, used in all four schemas
  username      VARCHAR(20) COLLATE ascii_bin NOT NULL,                   -- lower case, private. After account deletion: ~<id>, so the name is free again
  password_hash VARCHAR(100) COLLATE ascii_bin NOT NULL,                  -- BCrypt
  role          VARCHAR(16) COLLATE ascii_bin NOT NULL DEFAULT 'PLAYER',  -- PLAYER, ADMIN
  status        VARCHAR(16) COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',  -- ACTIVE, BANNED, DELETED
  failed_logins INT NOT NULL DEFAULT 0,                                   -- wrong passwords since failed_since
  failed_since  DATETIME(3) NULL,                                         -- start of the 15 min window
  locked_until  DATETIME(3) NULL,                                         -- login lock after 10 failures
  created_at    DATETIME(3) NOT NULL,
  last_login_at DATETIME(3) NULL,
  deleted_at    DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_username (username)
);

-- One logged-in device. The refresh token is <session id>.<random>; only its hash is stored. Kept: 30 days after
-- the end. Deleted at once when the player deletes the account.
CREATE TABLE auth_session (
  id              BIGINT NOT NULL AUTO_INCREMENT,          -- sid in the JWT
  account_id      BIGINT NOT NULL,
  token_hash      VARCHAR(64) COLLATE ascii_bin NOT NULL,  -- SHA-256 of the current refresh token
  prev_token_hash VARCHAR(64) COLLATE ascii_bin NULL,      -- the token before it. Accepted again for 60 s, because a phone can lose the answer
  rotated_at      DATETIME(3) NOT NULL,
  expires_at      DATETIME(3) NOT NULL,                    -- 30 days after the last use
  revoked_at      DATETIME(3) NULL,
  revoke_reason   VARCHAR(24) COLLATE ascii_bin NULL,      -- LOGOUT, PASSWORD, BAN, REUSE, ADMIN, USER (ended in the list of devices), TOO_MANY
  client_version  VARCHAR(20) COLLATE ascii_bin NOT NULL,
  device          VARCHAR(100) NULL,
  ip              VARCHAR(45) COLLATE ascii_bin NOT NULL,
  created_at      DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  KEY ix_account_id (account_id),
  KEY ix_expires_at (expires_at)
);

-- Every login attempt. Kept: 90 days. Deleted at once when the player deletes the account.
CREATE TABLE login_history (
  id             BIGINT NOT NULL AUTO_INCREMENT,
  account_id     BIGINT NULL,                             -- empty if the username doesn't exist. The typed name is not stored: people sometimes type their password there
  ip             VARCHAR(45) COLLATE ascii_bin NOT NULL,
  result         VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- OK, BAD_PASSWORD, UNKNOWN_USER, LOCKED, BANNED, MAINTENANCE
  client_version VARCHAR(20) COLLATE ascii_bin NOT NULL,
  created_at     DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  KEY ix_account_id_created_at (account_id, created_at),
  KEY ix_ip_created_at (ip, created_at),
  KEY ix_created_at (created_at)
);

-- Kept: forever.
CREATE TABLE ban (
  id         BIGINT NOT NULL AUTO_INCREMENT,
  account_id BIGINT NOT NULL,
  reason     VARCHAR(200) NOT NULL,
  created_by BIGINT NOT NULL,                 -- admin
  created_at DATETIME(3) NOT NULL,
  expires_at DATETIME(3) NULL,                -- empty = for ever. A job ends expired bans every minute and publishes AccountStatusChanged
  lifted_at  DATETIME(3) NULL,
  lifted_by  BIGINT NULL,
  PRIMARY KEY (id),
  KEY ix_account_id (account_id),
  KEY ix_expires_at (expires_at)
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
