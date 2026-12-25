-- tanio_player: all tables of player-service. This file is the original: edit it freely, then
--   1. reset the dev database (Eclipse: "db reset player", dev server: env/db.sh reset player)
--   2. change the Java entity and start the service. It stops with a message if a column is missing or has another type.
-- For a database that must keep its data, also write the ALTER into changes/<date>_<what>.sql.
-- COLLATE ascii_bin = codes and keys: compared exactly, ABC is not abc. All other text ignores case and accents.
-- Columns are NOT NULL unless they say NULL. Times are UTC. Rules and reasons: docs/backend/database.md,
-- all tables on one page: docs/backend/database-schema.md.

-- ====================================================================================================
-- Profile and progression
-- ====================================================================================================

-- The main row of a player. Every transaction that changes something of a player locks this row first
-- (database.md section 5).
CREATE TABLE player (
  account_id          BIGINT NOT NULL,                                          -- from identity
  nickname            VARCHAR(32) NOT NULL,                                     -- 2-16 characters (D108). First value Tank + 5 random digits. After account deletion ~<id>
  tag                 INT NOT NULL,                                             -- 0-9999, shown with 4 digits: nickname#0042
  nickname_changed_at DATETIME(3) NULL,                                         -- for the waiting time between changes. Empty: the next change can be made at once
  status              VARCHAR(16) COLLATE ascii_bin NOT NULL DEFAULT 'ACTIVE',  -- copy from identity. A banned player can't change anything, even with a JWT that is still valid
  status_changed_at   DATETIME(3) NULL,                                         -- when identity changed it. An older event that arrives late is ignored
  level               INT NOT NULL DEFAULT 1,                                   -- 1-100
  exp                 BIGINT NOT NULL DEFAULT 0,                                -- exp inside the current level. So a later change of the level table never takes a level away
  total_exp           BIGINT NOT NULL DEFAULT 0,                                -- all exp ever earned, for the level board
  vip_points          BIGINT NOT NULL DEFAULT 0,
  vip_level           INT NOT NULL DEFAULT 0,                                   -- stored, so a later change of vip_rule never takes a VIP level away
  birth_month         INT NULL,                                                 -- set once
  birth_day           INT NULL,
  guild_id            BIGINT NULL,                                              -- copy from lobby (GuildMembershipChanged), for the cards
  profile_version     BIGINT NOT NULL DEFAULT 1,                                -- +1 for every change that others can see. Receivers ignore older versions
  created_at          DATETIME(3) NOT NULL,
  updated_at          DATETIME(3) NOT NULL,
  guild_version       BIGINT NOT NULL DEFAULT 0,                                -- lobby's count of joins and leaves. An older event is ignored
  PRIMARY KEY (account_id),
  UNIQUE KEY uq_nickname_tag (nickname, tag)
);

-- Words that a nickname must not contain (D108): bad words, and names like admin. Lower case, without _. A word with
-- whole_name = TRUE is refused only as the complete name, for short words: gm, but not Dogma. Changed with SQL, seen
-- after at most 60 seconds. Kept: forever.
CREATE TABLE blocked_word (
  word       VARCHAR(32) NOT NULL,
  whole_name BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (word)
);

-- Counters of one player and one game day. Kept: 60 days.
CREATE TABLE player_daily (
  account_id  BIGINT NOT NULL,
  game_day    DATE NOT NULL,           -- the day on which the life ended, not the day the result arrived
  pickup_blue INT NOT NULL DEFAULT 0,  -- blue gems from the arena, for the limit of 300 per day
  exp_boxes   INT NOT NULL DEFAULT 0,  -- exp boxes bought on this day, for exp-box.daily-limit (D77)
  PRIMARY KEY (account_id, game_day),
  KEY ix_game_day (game_day)
);

-- 100 rows, one per player level. The last row is the highest level. Numbers: progression.md section 3.
CREATE TABLE player_level_rule (
  level           INT NOT NULL,
  grade           INT NOT NULL,            -- 1-20, 1 + (level - 1) / 5
  exp_to_next     BIGINT NOT NULL,         -- 100 + 80 x (level - 1). Not used in the last row
  feature_points  INT NOT NULL DEFAULT 0,  -- given when the level is reached: 1, but 0 at level 1 and at a new grade. Sum 80
  class_choices   INT NOT NULL DEFAULT 0,  -- 1 at the levels 1 (start gift), 15, 30, 45, 60, 75 and 90. Sum 7
  extra_condition JSON NULL,               -- for example {"matchesPlayed": 20}
  reward          JSON NULL,               -- given once when the level is reached. At a new grade {"blue": 50 x grade}
  PRIMARY KEY (level)
);

-- 80 rows (8 features x 10 levels).
CREATE TABLE feature_rule (
  feature        INT NOT NULL,     -- 0-7, the stat
  level          INT NOT NULL,     -- 1-10
  required_grade INT NOT NULL,     -- 2 x level - 1: 1, 3, 5, ... 19
  price_blue     BIGINT NOT NULL,  -- 100 x level
  price_red      BIGINT NOT NULL,  -- 10 x level
  bonus_pct      INT NOT NULL,     -- total bonus at this level: 2 x level
  PRIMARY KEY (feature, level)
);

CREATE TABLE player_feature (
  account_id BIGINT NOT NULL,
  feature    INT NOT NULL,
  level      INT NOT NULL,     -- a missing row = level 0
  PRIMARY KEY (account_id, feature)
);

-- Only classes the player chose or bought. Simple and the 4 tier-1 classes are free for everybody, so they
-- aren't stored. The class tree (parents, tiers) comes from gamedata/classes.json in tanio-common, not from a table.
CREATE TABLE player_tank_class (
  account_id  BIGINT NOT NULL,
  class_code  VARCHAR(32) COLLATE ascii_bin NOT NULL,  -- id from classes.json
  source      VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- CHOICE, PURCHASE, ADMIN
  unlocked_at DATETIME(3) NOT NULL,
  PRIMARY KEY (account_id, class_code)
);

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

-- ====================================================================================================
-- Wallet, shop, inventory
-- ====================================================================================================

CREATE TABLE wallet (
  account_id BIGINT NOT NULL,
  currency   VARCHAR(4) COLLATE ascii_bin NOT NULL,  -- BLUE, RED
  balance    BIGINT NOT NULL DEFAULT 0,              -- can be negative only after a refund
  PRIMARY KEY (account_id, currency)
);

-- The ledger: one row per change of a balance. Rows are never updated. Kept: MATCH_PICKUP 35 days (most of the
-- rows), PAYMENT, PAYMENT_REVERSAL and ADMIN forever, all others 13 months. The unique key is the last safety net:
-- the same fact can't be booked twice, even if every other check fails.
CREATE TABLE wallet_tx (
  id            BIGINT NOT NULL AUTO_INCREMENT,
  account_id    BIGINT NOT NULL,
  currency      VARCHAR(4) COLLATE ascii_bin NOT NULL,
  delta         BIGINT NOT NULL,                         -- + or -
  balance_after BIGINT NOT NULL,
  reason        VARCHAR(24) COLLATE ascii_bin NOT NULL,  -- list in docs/backend/database-schema.md
  ref_id        VARCHAR(64) COLLATE ascii_bin NOT NULL,  -- the business reason, list in docs/backend/database-schema.md
  created_at    DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_account_id_reason_ref_id_currency (account_id, reason, ref_id, currency),
  KEY ix_account_id_id (account_id, id),
  KEY ix_reason_created_at (reason, created_at)
);

-- Everything the shop can sell or a reward can contain. Rows are switched off, never deleted.
CREATE TABLE item_def (
  id             BIGINT NOT NULL AUTO_INCREMENT,
  category       VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- EXP_BOX, CANNON_SHAPE, AVATAR, EQUIPMENT, PACKAGE, TANK_CLASS, SKIN
  code           VARCHAR(40) COLLATE ascii_bin NOT NULL,  -- stable name, used in rewards: MINE
  name           JSON NOT NULL,                           -- {"en": "Mine", "ko": "..."}
  attributes     JSON NULL,                               -- by category: exp amount, class code, sprite, contents of a package
  stackable      BOOLEAN NOT NULL,                        -- yes for equipment
  required_level INT NOT NULL DEFAULT 1,                  -- player level. The only place for this rule
  enabled        BOOLEAN NOT NULL DEFAULT TRUE,
  PRIMARY KEY (id),
  UNIQUE KEY uq_code (code)
);

CREATE TABLE shop_offer (
  id                BIGINT NOT NULL AUTO_INCREMENT,
  item_def_id       BIGINT NOT NULL,
  quantity          INT NOT NULL DEFAULT 1,
  price_blue        BIGINT NULL,                     -- the price that is really paid (discount already included)
  price_red         BIGINT NULL,
  discount_pct      INT NOT NULL DEFAULT 0,          -- only for the "-20 %" label
  starts_at         DATETIME(3) NULL,
  ends_at           DATETIME(3) NULL,
  limit_per_account INT NULL,
  sort              INT NOT NULL DEFAULT 0,
  enabled           BOOLEAN NOT NULL DEFAULT TRUE,
  PRIMARY KEY (id),
  CONSTRAINT fk_shop_offer_item_def_id FOREIGN KEY (item_def_id) REFERENCES item_def(id),
  CONSTRAINT ck_shop_offer CHECK (price_blue IS NOT NULL OR price_red IS NOT NULL)
);

-- Kept: forever (needed for limit_per_account).
CREATE TABLE purchase (
  id          BIGINT NOT NULL AUTO_INCREMENT,
  account_id  BIGINT NOT NULL,
  offer_id    BIGINT NOT NULL,
  item_def_id BIGINT NOT NULL,
  quantity    INT NOT NULL,
  currency    VARCHAR(4) COLLATE ascii_bin NOT NULL,
  price       BIGINT NOT NULL,
  created_at  DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  KEY ix_account_id_offer_id (account_id, offer_id)
);

CREATE TABLE inventory (
  account_id  BIGINT NOT NULL,
  item_def_id BIGINT NOT NULL,
  quantity    INT NOT NULL,          -- 1 for things that are owned forever
  acquired_at DATETIME(3) NOT NULL,
  PRIMARY KEY (account_id, item_def_id),
  CONSTRAINT fk_inventory_item_def_id FOREIGN KEY (item_def_id) REFERENCES item_def(id),
  CONSTRAINT ck_inventory CHECK (quantity >= 0)
);

-- What battles took out of the inventory (economy-and-shop.md 4.1, D143): one row per life and item, never changed.
-- Kept 60 days: longer than the 35 days in which ranking still takes a life, so the unique key stops a second take
-- even after the event inbox forgot the life.
CREATE TABLE inventory_tx (
  id             BIGINT NOT NULL AUTO_INCREMENT,
  account_id     BIGINT NOT NULL,
  item_def_id    BIGINT NOT NULL,
  delta          INT NOT NULL,                            -- minus what was taken
  missing        INT NOT NULL DEFAULT 0,                  -- used in the battle, but no longer owned (D143)
  quantity_after INT NOT NULL,
  reason         VARCHAR(24) COLLATE ascii_bin NOT NULL,  -- BATTLE_USE
  ref_id         VARCHAR(64) COLLATE ascii_bin NOT NULL,  -- BATTLE_USE: the life id
  created_at     DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_account_id_reason_ref_id_item_def_id (account_id, reason, ref_id, item_def_id),
  KEY ix_account_id_id (account_id, id),
  KEY ix_reason_created_at (reason, created_at)
);

-- What the player wears and takes into battle. Ids point to item_def; the service checks that the player owns
-- them.
CREATE TABLE loadout (
  account_id           BIGINT NOT NULL,
  avatar_item_id       BIGINT NULL,
  cannon_shape_item_id BIGINT NULL,
  skin_item_id         BIGINT NULL,
  slot1_item_id        BIGINT NULL,      -- equipment
  slot2_item_id        BIGINT NULL,
  slot3_item_id        BIGINT NULL,
  slot4_item_id        BIGINT NULL,
  PRIMARY KEY (account_id)
);

-- 6 rows.
CREATE TABLE vip_rule (
  vip_level          INT NOT NULL,                        -- 0-5
  min_points         BIGINT NOT NULL,
  daily_reward_pct   INT NOT NULL,
  stat_bonus_pct     INT NOT NULL,
  extra_daily_quests INT NOT NULL,
  badge              VARCHAR(40) COLLATE ascii_bin NULL,
  PRIMARY KEY (vip_level)
);

-- ====================================================================================================
-- Payment
-- ====================================================================================================

-- 6 rows: the gem packs.
CREATE TABLE payment_product (
  id            BIGINT NOT NULL AUTO_INCREMENT,
  code          VARCHAR(40) COLLATE ascii_bin NOT NULL,
  gems          BIGINT NOT NULL,
  currency      VARCHAR(4) COLLATE ascii_bin NOT NULL,   -- BLUE, RED
  amount_minor  BIGINT NOT NULL,                         -- price in the smallest unit: 1.99 USD = 199, 2,900 KRW = 2900. No rounding errors
  real_currency VARCHAR(3) COLLATE ascii_bin NOT NULL,   -- USD
  sort          INT NOT NULL DEFAULT 0,
  enabled       BOOLEAN NOT NULL DEFAULT TRUE,
  PRIMARY KEY (id),
  UNIQUE KEY uq_code (code)
);

-- Kept: forever.
CREATE TABLE payment_order (
  id            BIGINT NOT NULL AUTO_INCREMENT,
  account_id    BIGINT NOT NULL,
  product_id    BIGINT NOT NULL,
  gems          BIGINT NOT NULL,                         -- copied from the product, so a later price change doesn't touch open orders
  currency      VARCHAR(4) COLLATE ascii_bin NOT NULL,   -- copied
  amount_minor  BIGINT NOT NULL,                         -- copied
  real_currency VARCHAR(3) COLLATE ascii_bin NOT NULL,   -- copied
  status        VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- CREATED, PAID, FAILED, EXPIRED, REVERSED, REVIEW (wrong amount: nothing credited, an admin looks), REFUSED (no gems: an admin, or a refund before any gems)
  payment_tx_id VARCHAR(100) COLLATE ascii_bin NULL,     -- id from the payment API
  status_note   VARCHAR(255) NULL,
  created_at    DATETIME(3) NOT NULL,
  expires_at    DATETIME(3) NOT NULL,
  paid_at       DATETIME(3) NULL,
  reversed_at   DATETIME(3) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_payment_tx_id (payment_tx_id),
  KEY ix_account_id (account_id),
  KEY ix_status_created_at (status, created_at),
  CONSTRAINT fk_payment_order_product_id FOREIGN KEY (product_id) REFERENCES payment_product(id)
);

-- Every message from the payment API with a valid signature, as received. This is the proof in a dispute. Kept:
-- forever.
CREATE TABLE payment_event (
  id         BIGINT NOT NULL AUTO_INCREMENT,
  order_id   BIGINT NULL,                             -- empty if the order is unknown
  source     VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- CALLBACK, CONFIRM, JOB
  payload    JSON NOT NULL,
  outcome    VARCHAR(24) COLLATE ascii_bin NOT NULL,  -- list in the Java enum PaymentOutcome
  created_at DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  KEY ix_order_id (order_id)
);

-- ====================================================================================================
-- Quests, rewards, news
-- ====================================================================================================

CREATE TABLE quest_def (
  id               BIGINT NOT NULL AUTO_INCREMENT,
  code             VARCHAR(40) COLLATE ascii_bin NOT NULL,
  kind             VARCHAR(8) COLLATE ascii_bin NOT NULL,   -- DAILY, OVERALL
  title            JSON NOT NULL,                           -- text per language
  objective        VARCHAR(24) COLLATE ascii_bin NOT NULL,  -- list in liveops.md section 2.1
  mode_filter      VARCHAR(16) COLLATE ascii_bin NULL,      -- empty = every mode
  target           BIGINT NOT NULL,
  reward           JSON NOT NULL,
  prev_quest_id    BIGINT NULL,
  min_player_level INT NOT NULL DEFAULT 1,
  weight           INT NOT NULL DEFAULT 1,                  -- chance to be picked as a daily quest
  sort             INT NOT NULL DEFAULT 0,
  enabled          BOOLEAN NOT NULL DEFAULT TRUE,
  PRIMARY KEY (id),
  UNIQUE KEY uq_code (code),
  CONSTRAINT fk_quest_def_prev_quest_id FOREIGN KEY (prev_quest_id) REFERENCES quest_def(id)
);

-- All daily quests of a day are written together at the first contact of the day. So the list stays the same for
-- the whole day, even if an admin changes the quest pool. Kept: daily quests 14 days, overall quests forever.
CREATE TABLE player_quest (
  account_id   BIGINT NOT NULL,
  period_key   VARCHAR(10) COLLATE ascii_bin NOT NULL,  -- game day, or - for overall quests
  quest_id     BIGINT NOT NULL,
  progress     BIGINT NOT NULL DEFAULT 0,
  completed_at DATETIME(3) NULL,
  claimed_at   DATETIME(3) NULL,
  PRIMARY KEY (account_id, period_key, quest_id),
  KEY ix_period_key (period_key)
);

-- 7 rows.
CREATE TABLE daily_login_rule (
  day    INT NOT NULL,   -- 1-7
  reward JSON NOT NULL,
  PRIMARY KEY (day)
);

CREATE TABLE player_login_calendar (
  account_id     BIGINT NOT NULL,
  cycle_day      INT NOT NULL DEFAULT 0,  -- last claimed day of the 7-day cycle
  last_claim_day DATE NULL,
  login_days     INT NOT NULL DEFAULT 0,  -- for the quest objective LOGIN_DAYS
  last_login_day DATE NULL,
  PRIMARY KEY (account_id)
);

-- A reward for many players. Their boxes are created when they log in, so there's no job over all accounts. A
-- campaign lasts at most 60 days.
CREATE TABLE reward_campaign (
  id                BIGINT NOT NULL AUTO_INCREMENT,
  kind              VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- HOLIDAY, COMPENSATION
  name              JSON NOT NULL,
  starts_at         DATETIME(3) NOT NULL,
  ends_at           DATETIME(3) NOT NULL,
  reward            JSON NOT NULL,
  min_level         INT NOT NULL DEFAULT 1,
  registered_before DATETIME(3) NULL,                        -- compensation only for accounts that existed at the time of the problem
  enabled           BOOLEAN NOT NULL DEFAULT TRUE,
  PRIMARY KEY (id)
);

-- Kept: 90 days, but a box that can still be claimed is never deleted.
-- For a birthday, source_ref is the year of the birthday: 28 December, claimed on 2 January 2028 -> 2027.
CREATE TABLE reward_box (
  id             BIGINT NOT NULL AUTO_INCREMENT,
  account_id     BIGINT NOT NULL,
  source         VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- DAILY_LOGIN, BIRTHDAY, CAMPAIGN, CONTEST, ADMIN
  source_ref     VARCHAR(40) COLLATE ascii_bin NOT NULL,  -- game day, year of the birthday, campaign id, contest id, audit id
  reward         JSON NOT NULL,                           -- copied when the box is created
  available_from DATETIME(3) NOT NULL,
  expires_at     DATETIME(3) NULL,
  claimed_at     DATETIME(3) NULL,
  created_at     DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_account_id_source_source_ref (account_id, source, source_ref),
  KEY ix_source_source_ref (source, source_ref),  -- the boxes of one campaign, when an admin moves its end
  KEY ix_created_at (created_at)
);

CREATE TABLE news (
  id          BIGINT NOT NULL AUTO_INCREMENT,
  category    VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- NOTICE, EVENT, UPDATE, MAINTENANCE
  title       JSON NOT NULL,                           -- text per language
  body        JSON NOT NULL,
  image_url   VARCHAR(255) NULL,
  pinned      BOOLEAN NOT NULL DEFAULT FALSE,
  status      VARCHAR(16) COLLATE ascii_bin NOT NULL,  -- DRAFT, PUBLISHED
  publish_at  DATETIME(3) NOT NULL,
  expire_at   DATETIME(3) NULL,
  author_type VARCHAR(8) COLLATE ascii_bin NOT NULL,   -- ADMIN, SYSTEM
  source_key  VARCHAR(60) COLLATE ascii_bin NULL,      -- for system posts, for example season-S3. The same post can't appear twice
  created_by  BIGINT NULL,
  created_at  DATETIME(3) NOT NULL,
  updated_at  DATETIME(3) NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uq_source_key (source_key),
  KEY ix_status_publish_at (status, publish_at)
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
  name         VARCHAR(60) COLLATE ascii_bin NOT NULL,  -- for example outbox:lobby, payment-verify, purge, nightly-checks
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
