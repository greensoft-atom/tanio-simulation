# Database Tables (column reference)

Status: **the SQL files exist**. `backend/<service>/db/schema.sql` was made from this file on 2026-12-15 and is now **the
original**. If the two differ, the SQL file is right. This file explains the tables, their keys and the reasons in more detail.

## 1. How to read this file

- Every column is `NOT NULL` unless it says `NULL`. `DEFAULT` is written only where one exists.
- `CODE(n)` = `VARCHAR(n) CHARACTER SET ascii COLLATE ascii_bin`: for codes, keys, hashes and IPs. It compares exactly
  (`abc` ≠ `ABC`). All other text is `utf8mb4_0900_ai_ci`, which ignores case and accents (`José` = `JOSE`).
- **Only these types are used**, because Hibernate maps them without any extra annotation (tested, `database-review.md` §4):

| MySQL type | Java type | Used for |
|---|---|---|
| `BIGINT` | `Long` | ids, gems, exp, score, big counters |
| `INT` | `Integer` | levels, percent, small counters. No `TINYINT`/`SMALLINT`: they save 2–3 bytes, but fail Hibernate's check without an annotation |
| `BOOLEAN` | `Boolean` | yes/no (MySQL stores `TINYINT(1)`) |
| `VARCHAR(n)`, `CODE(n)` | `String`, or an enum with `@Enumerated(STRING)` | text, codes. No MySQL `ENUM`: a new value would need an `ALTER` |
| `DATETIME(3)` | `Instant` | a moment, always UTC |
| `DATE` | `LocalDate` | a game day |
| `BINARY(16)` | `UUID` | ids made outside MySQL (events, lives, matches) |
| `JSON` | `String` + `@Column(columnDefinition = "json")` | rewards, texts per language, settings. The only type that needs an annotation |

- **Modes**: `FFA`, `TEAMS_2`, `TEAMS_4`, `TAG`, `MAZE`, `DOMINATION`, `GUILD_WAR`, `GUILD_CLASH`.
- **Period keys** (`CODE(10)`): `2026-12-15` (day), `2026-W51` (ISO week), `S3` (season), `all`, `-` (no period).
- **Kept** = how long rows stay. The purge job deletes older rows (`database.md` §7).

## 2. Common tables

The same table in several schemas. The library `tanio-common` works with them, so the columns must be identical everywhere.

#### `outbox`
In: identity, player, ranking, social. One event for one receiver. An event with two receivers = two rows. Kept: 3 days after sending.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | sending order |
| event_id | BINARY(16) | the receiver uses it to skip duplicates |
| destination | CODE(16) | `player`, `ranking`, `lobby` |
| type | CODE(40) | for example `ResultRecorded` |
| aggregate_id | BIGINT | account or guild. Events of the same aggregate are sent in order |
| payload | JSON | |
| status | CODE(8) DEFAULT 'PENDING' | `PENDING`, `WAITING` (refused, tried again later), `SENT`, `DEAD` (refused 20 times, needs a person) |
| attempts | INT DEFAULT 0 | refused by the receiver. "Receiver not reachable" isn't counted |
| next_attempt_at | DATETIME(3) NULL | only `WAITING`: the time of the next attempt |
| last_error | VARCHAR(255) NULL | |
| created_at | DATETIME(3) | |
| sent_at | DATETIME(3) NULL | |

Keys: PK `(id)` · INDEX `(destination, status, id)` · INDEX `(created_at)`

#### `processed_event`
In: player, ranking, social. The inbox: event ids that are already handled. Kept: 14 days.

| Column | Type | Meaning |
|---|---|---|
| event_id | BINARY(16) | written in the same transaction as the effect of the event |
| type | CODE(40) | |
| processed_at | DATETIME(3) | |

Keys: PK `(event_id)` · INDEX `(processed_at)`

#### `idempotent_request`
In: player, social. The answer to a client request with an `Idempotency-Key`, so a repeat returns the same answer. Kept: 2 days.

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| idem_key | CODE(64) | the header value |
| endpoint | CODE(80) | for example `POST /me/features/3/upgrade` |
| request_hash | CODE(64) | SHA-256 of endpoint and body. Same key with another body → error 409 |
| status_code | INT | only successful answers are stored |
| response | JSON NULL | |
| created_at | DATETIME(3) | |

Keys: PK `(account_id, idem_key)` · INDEX `(created_at)`

#### `admin_audit`
In: identity, player, ranking, social. Every admin action. Kept: forever.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| admin_account_id | BIGINT | |
| action | CODE(60) | for example `GEMS_CHANGE` |
| target_type | CODE(24) NULL | `ACCOUNT`, `GUILD`, `OFFER`, … |
| target_id | CODE(64) NULL | |
| reason | VARCHAR(200) NULL | |
| details | JSON NULL | old and new values |
| ip | CODE(45) | |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · INDEX `(target_type, target_id)`

#### `setting`
In: identity, player, social. Switches that an admin changes while the server runs. Everything else is in the YAML config.

| Column | Type | Meaning |
|---|---|---|
| name | CODE(60) | see the list below |
| value | JSON | |
| updated_by | BIGINT NULL | |
| updated_at | DATETIME(3) | |

Keys: PK `(name)`

| Schema | Settings |
|---|---|
| identity | `client.min-version`, `maintenance`, `gamedata.version` |
| player | `convert.red-to-blue` (10), `pickup.blue-per-gem` (5), `pickup.daily-cap-blue` (300), `bonus.cap-pct` (25), `cannon.levels-per-star` (16), `exp-box.daily-limit` (0 = no limit), `vip.points-per-red` (10) |
| social | `modes.enabled`, `bots.enabled`, `guild-war.open-hours` |

#### `job_lock`
In: identity, player, ranking, social. Makes sure that only one of the two instances runs a job.

| Column | Type | Meaning |
|---|---|---|
| name | CODE(60) | for example `outbox:lobby`, `payment-verify`, `purge` |
| owner | CODE(60) NULL | host + process |
| locked_until | DATETIME(3) | after this time another instance may take the job |
| last_run_at | DATETIME(3) NULL | |
| last_result | VARCHAR(255) NULL | |

Keys: PK `(name)`

#### `schema_change`
In: identity, player, ranking, social. A notebook of the change scripts that were applied to this database (`database.md` §3).

| Column | Type | Meaning |
|---|---|---|
| file_name | CODE(120) | for example `2026-12-20_add_hat.sql` |
| applied_at | DATETIME(3) DEFAULT CURRENT_TIMESTAMP(3) | |

Keys: PK `(file_name)`

## 3. `tanio_identity` (identity-service)

```
account 1 ─── n auth_session      one row per logged-in device
        1 ─── n login_history
        1 ─── n ban
+ outbox · admin_audit · setting · job_lock · schema_change
```

#### `account`
One login. Never deleted as a row.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | the **account id**, used in all four schemas |
| username | CODE(20) | lower case, private. After account deletion: `~<id>`, so the name is free again |
| password_hash | CODE(100) | BCrypt |
| role | CODE(16) DEFAULT 'PLAYER' | `PLAYER`, `ADMIN` |
| status | CODE(16) DEFAULT 'ACTIVE' | `ACTIVE`, `BANNED`, `DELETED` |
| failed_logins | INT DEFAULT 0 | wrong passwords since `failed_since` |
| failed_since | DATETIME(3) NULL | start of the 15 min window |
| locked_until | DATETIME(3) NULL | login lock after 10 failures |
| created_at | DATETIME(3) | |
| last_login_at | DATETIME(3) NULL | |
| deleted_at | DATETIME(3) NULL | |

Keys: PK `(id)` · UNIQUE `(username)`

#### `auth_session`
One logged-in device. The refresh token is `<session id>.<random>`; only its hash is stored. Kept: 30 days after the end.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | `sid` in the JWT |
| account_id | BIGINT | |
| token_hash | CODE(64) | SHA-256 of the current refresh token |
| prev_token_hash | CODE(64) NULL | the token before it. Accepted again for 60 s, because a phone can lose the answer |
| rotated_at | DATETIME(3) | |
| expires_at | DATETIME(3) | 30 days after the last use |
| revoked_at | DATETIME(3) NULL | |
| revoke_reason | CODE(24) NULL | `LOGOUT`, `PASSWORD`, `BAN`, `REUSE`, `ADMIN`, `USER` (ended from another device, later) |
| client_version | CODE(20) | |
| device | VARCHAR(100) NULL | |
| ip | CODE(45) | |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · INDEX `(account_id)` · INDEX `(expires_at)`

#### `login_history`
Every login attempt. Kept: 90 days.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| account_id | BIGINT NULL | empty if the username doesn't exist. The typed name is **not** stored: people sometimes type their password there |
| ip | CODE(45) | |
| result | CODE(16) | `OK`, `BAD_PASSWORD`, `UNKNOWN_USER`, `LOCKED`, `BANNED` |
| client_version | CODE(20) | |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · INDEX `(account_id, created_at)` · INDEX `(ip, created_at)` · INDEX `(created_at)`

#### `ban`
Kept: forever.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| account_id | BIGINT | |
| reason | VARCHAR(200) | |
| created_by | BIGINT | admin |
| created_at | DATETIME(3) | |
| expires_at | DATETIME(3) NULL | empty = for ever. A job ends expired bans every minute and publishes `AccountStatusChanged` |
| lifted_at | DATETIME(3) NULL | |
| lifted_by | BIGINT NULL | |

Keys: PK `(id)` · INDEX `(account_id)` · INDEX `(expires_at)`

## 4. `tanio_player` (player-service)

```
player 1 ─┬─ n player_feature · player_tank_class · player_daily        progression
          ├─ 2 wallet ─── n wallet_tx                                  wallet
          ├─ n inventory · purchase,  1 loadout                        shop
          ├─ n payment_order ─ n payment_event                         payment
          └─ n player_quest · reward_box,  1 player_login_calendar      liveops
rules:   player_level_rule · feature_rule · vip_rule · item_def ─ n shop_offer · payment_product
         quest_def · daily_login_rule · reward_campaign · news
+ guild_card · outbox · processed_event · idempotent_request · admin_audit · setting · job_lock · schema_change
```

### 4.1 Profile and progression

#### `player`
The main row of a player. **Every transaction that changes something of a player locks this row first** (`database.md` §5).

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | from identity |
| nickname | VARCHAR(32) | 2–16 characters. First value `Tank` + 5 random digits. After account deletion `~<id>` |
| tag | INT | 0–9999, shown with 4 digits: `nickname#0042` |
| nickname_changed_at | DATETIME(3) NULL | for the waiting time between changes. The first change is free |
| status | CODE(16) DEFAULT 'ACTIVE' | copy from identity. A banned player can't change anything, even with a JWT that is still valid |
| status_changed_at | DATETIME(3) NULL | when identity changed it. An older event that arrives late is ignored |
| level | INT DEFAULT 1 | 1–100 |
| exp | BIGINT DEFAULT 0 | exp **inside the current level**. So a later change of the level table never takes a level away |
| total_exp | BIGINT DEFAULT 0 | all exp ever earned, for the level board |
| vip_points | BIGINT DEFAULT 0 | |
| vip_level | INT DEFAULT 0 | stored, so a later change of `vip_rule` never takes a VIP level away |
| birth_month | INT NULL | set once |
| birth_day | INT NULL | |
| guild_id | BIGINT NULL | copy from lobby, for the profile card |
| profile_version | BIGINT DEFAULT 1 | +1 for every change that others can see. Receivers ignore older versions |
| created_at | DATETIME(3) | |
| updated_at | DATETIME(3) | |

Keys: PK `(account_id)` · UNIQUE `(nickname, tag)`

Not stored, because it's always calculated (D78). So a change of a rule table is right for old and new players at once:

| Value | Calculated as |
|---|---|
| grade | `player_level_rule.grade` of the current level |
| free feature points | sum of `player_level_rule.feature_points` for levels 1 to now − sum of `player_feature.level`. Below 0 counts as 0 |
| free class choices | sum of `player_level_rule.class_choices` for levels 1 to now − rows in `player_tank_class` with the source `CHOICE`. Below 0 counts as 0 |
| cannon level | sum of `player_feature.level` (0–80) |

The rule tables are in the cache of the service, so this reads only the few rows of this player. Upgrade and class choice check
it after the player row is locked.

#### `player_daily`
Counters of one player and one game day. Kept: 60 days.

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| game_day | DATE | the day on which the life **ended**, not the day the result arrived |
| pickup_blue | INT DEFAULT 0 | blue gems from the arena, for the limit of 300 per day |
| exp_boxes | INT DEFAULT 0 | exp boxes bought on this day, for `exp-box.daily-limit` (D77) |

Keys: PK `(account_id, game_day)` · INDEX `(game_day)`

#### `player_level_rule`
100 rows, one per player level. The last row is the highest level. Numbers: `progression.md` §3.

| Column | Type | Meaning |
|---|---|---|
| level | INT | |
| grade | INT | 1–20, `1 + (level − 1) / 5` |
| exp_to_next | BIGINT | `100 + 80 × (level − 1)`. Not used in the last row |
| feature_points | INT DEFAULT 0 | given when the level is reached: 1, but 0 at level 1 and at a new grade. Sum 80 |
| class_choices | INT DEFAULT 0 | 1 at the levels 1 (start gift), 15, 30, 45, 60, 75 and 90. Sum 7 |
| extra_condition | JSON NULL | for example `{"matchesPlayed": 20}` |
| reward | JSON NULL | given once when the level is reached. At a new grade `{"blue": 50 × grade}` |

Keys: PK `(level)`

#### `feature_rule`
80 rows (8 features × 10 levels).

| Column | Type | Meaning |
|---|---|---|
| feature | INT | 0–7, the stat |
| level | INT | 1–10 |
| required_grade | INT | `2 × level − 1`: 1, 3, 5, … 19 |
| price_blue | BIGINT | `100 × level` |
| price_red | BIGINT | `10 × level` |
| bonus_pct | INT | total bonus at this level: `2 × level` |

Keys: PK `(feature, level)`

#### `player_feature`

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| feature | INT | |
| level | INT | a missing row = level 0 |

Keys: PK `(account_id, feature)`

#### `player_tank_class`
Only classes the player chose or bought. Simple and the 4 tier-1 classes are free for everybody, so they aren't
stored. The class tree (parents, tiers) comes from `gamedata/classes.json`, not from a table.

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| class_code | CODE(32) | id from `classes.json` |
| source | CODE(16) | `CHOICE`, `PURCHASE`, `ADMIN` |
| unlocked_at | DATETIME(3) | |

Keys: PK `(account_id, class_code)`

#### `guild_card`
In: player, ranking. Copy of guild names, filled by `GuildChanged`.

| Column | Type | Meaning |
|---|---|---|
| guild_id | BIGINT | |
| name | VARCHAR(32) | |
| tag | VARCHAR(8) NULL | |
| level | INT | |
| version | BIGINT | older events are ignored |

Keys: PK `(guild_id)`

### 4.2 Wallet, shop, inventory

#### `wallet`

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| currency | CODE(4) | `BLUE`, `RED` |
| balance | BIGINT DEFAULT 0 | can be negative only after a refund |

Keys: PK `(account_id, currency)`

#### `wallet_tx`
The ledger: one row per change of a balance. Rows are never updated. Kept: `MATCH_PICKUP` 35 days (most of the rows),
`PAYMENT`, `PAYMENT_REVERSAL` and `ADMIN` forever, all others 13 months.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| account_id | BIGINT | |
| currency | CODE(4) | |
| delta | BIGINT | + or − |
| balance_after | BIGINT | |
| reason | CODE(24) | see the list below |
| ref_id | CODE(64) | the business reason, see the list below |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · UNIQUE `(account_id, reason, ref_id, currency)` · INDEX `(account_id, id)` · INDEX `(reason, created_at)`

The unique key is the last safety net: **the same fact can't be booked twice**, even if every other check fails.

| reason | ref_id | | reason | ref_id |
|---|---|---|---|---|
| `PAYMENT`, `PAYMENT_REVERSAL` | order id | | `QUEST` | `<quest id>:<period>` |
| `PURCHASE` | purchase id | | `REWARD` | reward box id |
| `CONVERT` | the Idempotency-Key | | `LEVEL_REWARD` | the level |
| `FEATURE_UPGRADE` | `<feature>:<level>` | | `GUILD_PAYOUT` | payout id |
| `MATCH_PICKUP` | life id | | `GUILD_CREATE` | guild id |
| `ADMIN` | id in `admin_audit` | | | |

#### `item_def`
Everything the shop can sell or a reward can contain. Rows are switched off, never deleted.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| category | CODE(16) | `EXP_BOX`, `CANNON_SHAPE`, `AVATAR`, `EQUIPMENT`, `PACKAGE`, `TANK_CLASS`, `SKIN` |
| code | CODE(40) | stable name, used in rewards: `MINE` |
| name | JSON | `{"en": "Mine", "ko": "지뢰"}` |
| attributes | JSON NULL | by category: exp amount, class code, sprite, contents of a package |
| stackable | BOOLEAN | yes for equipment |
| required_level | INT DEFAULT 1 | player level. The **only** place for this rule |
| enabled | BOOLEAN DEFAULT TRUE | |

Keys: PK `(id)` · UNIQUE `(code)`

#### `shop_offer`

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| item_def_id | BIGINT | |
| quantity | INT DEFAULT 1 | |
| price_blue | BIGINT NULL | the price that is **really paid** (discount already included) |
| price_red | BIGINT NULL | |
| discount_pct | INT DEFAULT 0 | only for the "−20 %" label |
| starts_at | DATETIME(3) NULL | |
| ends_at | DATETIME(3) NULL | |
| limit_per_account | INT NULL | |
| sort | INT DEFAULT 0 | |
| enabled | BOOLEAN DEFAULT TRUE | |

Keys: PK `(id)` · FK `item_def_id → item_def(id)` · CHECK `price_blue IS NOT NULL OR price_red IS NOT NULL`

#### `purchase`
Kept: forever (needed for `limit_per_account`).

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| account_id | BIGINT | |
| offer_id | BIGINT | |
| item_def_id | BIGINT | |
| quantity | INT | |
| currency | CODE(4) | |
| price | BIGINT | |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · INDEX `(account_id, offer_id)`

#### `inventory`

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| item_def_id | BIGINT | |
| quantity | INT | 1 for things that are owned forever |
| acquired_at | DATETIME(3) | |

Keys: PK `(account_id, item_def_id)` · FK `item_def_id → item_def(id)` · CHECK `quantity >= 0`

#### `loadout`
What the player wears and takes into battle. Ids point to `item_def`; the service checks that the player owns them.

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| avatar_item_id | BIGINT NULL | |
| cannon_shape_item_id | BIGINT NULL | |
| skin_item_id | BIGINT NULL | |
| slot1_item_id | BIGINT NULL | equipment |
| slot2_item_id | BIGINT NULL | |
| slot3_item_id | BIGINT NULL | |
| slot4_item_id | BIGINT NULL | |

Keys: PK `(account_id)`

#### `vip_rule`
6 rows.

| Column | Type | Meaning |
|---|---|---|
| vip_level | INT | 0–5 |
| min_points | BIGINT | |
| daily_reward_pct | INT | |
| stat_bonus_pct | INT | |
| extra_daily_quests | INT | |
| badge | CODE(40) NULL | |

Keys: PK `(vip_level)`

### 4.3 Payment

#### `payment_product`
6 rows: the gem packs.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| code | CODE(40) | |
| gems | BIGINT | |
| currency | CODE(4) | `BLUE`, `RED` |
| amount_minor | BIGINT | price in the smallest unit: 1.99 USD = 199, 2,900 KRW = 2900. No rounding errors |
| real_currency | CODE(3) | `USD` |
| sort | INT DEFAULT 0 | |
| enabled | BOOLEAN DEFAULT TRUE | |

Keys: PK `(id)` · UNIQUE `(code)`

#### `payment_order`
Kept: forever.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| account_id | BIGINT | |
| product_id | BIGINT | |
| gems | BIGINT | copied from the product, so a later price change doesn't touch open orders |
| currency | CODE(4) | copied |
| amount_minor | BIGINT | copied |
| real_currency | CODE(3) | copied |
| status | CODE(16) | `CREATED`, `PAID`, `FAILED`, `EXPIRED`, `REVERSED`, `REVIEW` (wrong amount: nothing credited, an admin looks) |
| payment_tx_id | CODE(100) NULL | id from the payment API |
| status_note | VARCHAR(255) NULL | |
| created_at | DATETIME(3) | |
| expires_at | DATETIME(3) | |
| paid_at | DATETIME(3) NULL | |
| reversed_at | DATETIME(3) NULL | |

Keys: PK `(id)` · UNIQUE `(payment_tx_id)` · INDEX `(account_id)` · INDEX `(status, created_at)` · FK `product_id → payment_product(id)`

#### `payment_event`
Every message from the payment API with a valid signature, as received. This is the proof in a dispute. Kept: forever.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| order_id | BIGINT NULL | empty if the order is unknown |
| source | CODE(16) | `CALLBACK`, `CONFIRM`, `JOB` |
| payload | JSON | |
| outcome | CODE(24) | `CREDITED`, `ALREADY_DONE`, `WRONG_AMOUNT`, … |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · INDEX `(order_id)`

### 4.4 Quests, rewards, news

#### `quest_def`

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| code | CODE(40) | |
| kind | CODE(8) | `DAILY`, `OVERALL` |
| title | JSON | text per language |
| objective | CODE(24) | list in `liveops.md` §2.1 |
| mode_filter | CODE(16) NULL | empty = every mode |
| target | BIGINT | |
| reward | JSON | |
| prev_quest_id | BIGINT NULL | |
| min_player_level | INT DEFAULT 1 | |
| weight | INT DEFAULT 1 | chance to be picked as a daily quest |
| sort | INT DEFAULT 0 | |
| enabled | BOOLEAN DEFAULT TRUE | |

Keys: PK `(id)` · UNIQUE `(code)` · FK `prev_quest_id → quest_def(id)`

#### `player_quest`
All daily quests of a day are written **together** at the first contact of the day. So the list stays the same for the
whole day, even if an admin changes the quest pool. Kept: daily quests 14 days, overall quests forever.

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| period_key | CODE(10) | game day, or `-` for overall quests |
| quest_id | BIGINT | |
| progress | BIGINT DEFAULT 0 | |
| completed_at | DATETIME(3) NULL | |
| claimed_at | DATETIME(3) NULL | |

Keys: PK `(account_id, period_key, quest_id)` · INDEX `(period_key)`

#### `daily_login_rule`
7 rows.

| Column | Type | Meaning |
|---|---|---|
| day | INT | 1–7 |
| reward | JSON | |

Keys: PK `(day)`

#### `player_login_calendar`

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| cycle_day | INT DEFAULT 0 | last claimed day of the 7-day cycle |
| last_claim_day | DATE NULL | |
| login_days | INT DEFAULT 0 | for the quest objective `LOGIN_DAYS` |
| last_login_day | DATE NULL | |

Keys: PK `(account_id)`

#### `reward_campaign`
A reward for many players. Their boxes are created when they log in, so there's no job over all accounts. A campaign
lasts at most 60 days.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| kind | CODE(16) | `HOLIDAY`, `COMPENSATION` |
| name | JSON | |
| starts_at | DATETIME(3) | |
| ends_at | DATETIME(3) | |
| reward | JSON | |
| min_level | INT DEFAULT 1 | |
| registered_before | DATETIME(3) NULL | compensation only for accounts that existed at the time of the problem |
| enabled | BOOLEAN DEFAULT TRUE | |

Keys: PK `(id)`

#### `reward_box`
Kept: 90 days, but a box that can still be claimed is never deleted.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| account_id | BIGINT | |
| source | CODE(16) | `DAILY_LOGIN`, `BIRTHDAY`, `CAMPAIGN`, `CONTEST`, `ADMIN` |
| source_ref | CODE(40) | game day, year of the birthday, campaign id, contest id, audit id |
| reward | JSON | copied when the box is created |
| available_from | DATETIME(3) | |
| expires_at | DATETIME(3) NULL | |
| claimed_at | DATETIME(3) NULL | |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · UNIQUE `(account_id, source, source_ref)` · INDEX `(created_at)`

For a birthday the year is the year **of the birthday**. Example: birthday 28 December, claimed on 2 January 2028 → `2027`.

#### `news`

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| category | CODE(16) | `NOTICE`, `EVENT`, `UPDATE`, `MAINTENANCE` |
| title | JSON | text per language |
| body | JSON | |
| image_url | VARCHAR(255) NULL | |
| pinned | BOOLEAN DEFAULT FALSE | |
| status | CODE(16) | `DRAFT`, `PUBLISHED` |
| publish_at | DATETIME(3) | |
| expire_at | DATETIME(3) NULL | |
| author_type | CODE(8) | `ADMIN`, `SYSTEM` |
| source_key | CODE(60) NULL | for system posts, for example `season-S3`. The same post can't appear twice |
| created_by | BIGINT NULL | |
| created_at | DATETIME(3) | |
| updated_at | DATETIME(3) | |

Keys: PK `(id)` · UNIQUE `(source_key)` · INDEX `(status, publish_at)`

## 5. `tanio_ranking` (ranking-service)

```
life_result  n ─── 0..1 match_result 1 ─── n match_participant
player_stats · leaderboard_entry        calculated from the results
player_card · guild_card                copies of names, filled by events
+ outbox · processed_event · admin_audit · job_lock · schema_change
```

#### `life_result`
One life of one player. The biggest table. Kept: **35 days** (one season + one week).

| Column | Type | Meaning |
|---|---|---|
| life_id | BINARY(16) | made by the game-server. A second delivery of the same life is ignored |
| account_id | BIGINT | |
| guild_id | BIGINT NULL | guild at the time of the match (from the ticket) |
| match_id | BINARY(16) NULL | only in match modes |
| mode | CODE(16) | |
| node | INT | game-server number |
| room_id | CODE(24) | |
| started_at | DATETIME(3) | |
| ended_at | DATETIME(3) | |
| score | BIGINT | |
| battle_level | INT | highest battle level |
| kills | INT | |
| bot_kills | INT | |
| shapes | INT | |
| gems | INT | number of gems collected, not their value in blue |
| items_used | JSON NULL | `{"MINE": 2}` |
| end_reason | CODE(16) | `KILLED`, `LEFT`, `DISCONNECTED`, `MATCH_END`, `DRAIN` |
| killer_account_id | BIGINT NULL | empty for bots and shapes |
| received_at | DATETIME(3) | later than `ended_at` if the result was waiting in the spool |

Keys: PK `(life_id)` · INDEX `(account_id, ended_at)` · INDEX `(ended_at)`

#### `match_result`
One match (Tag, Domination, Guild War, Guild Clash). Kept: 35 days.

| Column | Type | Meaning |
|---|---|---|
| match_id | BINARY(16) | |
| mode | CODE(16) | |
| guild_match_id | BIGINT NULL | id in `tanio_social.guild_match` |
| node | INT | |
| room_id | CODE(24) | |
| started_at | DATETIME(3) | |
| ended_at | DATETIME(3) | |
| winner_team | INT NULL | empty = draw |
| end_reason | CODE(16) | `GOAL`, `TIME`, `FORFEIT`, `DRAIN` |
| data | JSON NULL | team scores |

Keys: PK `(match_id)` · INDEX `(ended_at)`

#### `match_participant`

| Column | Type | Meaning |
|---|---|---|
| match_id | BINARY(16) | |
| account_id | BIGINT | |
| team | INT | |
| guild_id | BIGINT NULL | |
| won | BOOLEAN | |
| score | BIGINT | |
| kills | INT | |
| play_seconds | INT | |

Keys: PK `(match_id, account_id)` · INDEX `(account_id, match_id)` · FK `match_id → match_result(match_id)` CASCADE

#### `player_stats`

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| mode | CODE(16) | |
| games | BIGINT DEFAULT 0 | lives |
| wins | BIGINT DEFAULT 0 | |
| kills | BIGINT DEFAULT 0 | without bots |
| deaths | BIGINT DEFAULT 0 | |
| best_score | BIGINT DEFAULT 0 | |
| play_seconds | BIGINT DEFAULT 0 | |

Keys: PK `(account_id, mode)`

#### `leaderboard_entry`
Kept: daily 35 days, weekly 13 weeks, seasons and all-time forever.

| Column | Type | Meaning |
|---|---|---|
| board | CODE(16) | `score`, `kills`, `wins`, `guild`, `guild_rating` |
| mode | CODE(16) | `-` for guild boards |
| period_key | CODE(10) | |
| subject_id | BIGINT | account, or guild for the guild boards |
| value | BIGINT | `score` = best life; `kills` and `wins` = sum of the period; guild boards = last value sent by lobby |
| reached_at | DATETIME(3) | at equal values, who was first is higher |

Keys: PK `(board, mode, period_key, subject_id)` · INDEX `(board, mode, period_key, value DESC, reached_at)`

The board `level` isn't stored here. It's read directly from `player_card`.

#### `player_card`
In: ranking. Copy of the visible profile, filled by `ProfileChanged`, `GuildMembershipChanged` and `AccountStatusChanged`.

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| nickname | VARCHAR(32) | |
| tag | INT | |
| avatar | CODE(40) NULL | item code |
| level | INT DEFAULT 1 | |
| total_exp | BIGINT DEFAULT 0 | |
| vip_level | INT DEFAULT 0 | |
| guild_id | BIGINT NULL | |
| hidden | BOOLEAN DEFAULT FALSE | banned or deleted: not shown on boards |
| profile_version | BIGINT DEFAULT 0 | |

Keys: PK `(account_id)` · INDEX `(level DESC, total_exp DESC)`

## 6. `tanio_social` (lobby-service)

```
player_card ─── n friendship · friend_request · block · presence_session
guild 1 ─┬─ n guild_member · guild_join_request · guild_invite
         ├─ 1 guild_stats,  n guild_points · guild_daily
         └─ n guild_treasury_tx · guild_payout
guild_challenge ─ 0..1 guild_match 1 ─┬─ 2..4 guild_match_side
                                      └─ n guild_match_player
contest 1 ─── n contest_entry · contest_roster · contest_bracket · contest_member_score · contest_prize
rules:  chat_phrase · emoticon · guild_command · guild_level_rule
+ guild_cooldown · ccu_history · outbox · processed_event · idempotent_request · admin_audit · setting · job_lock · schema_change
```

### 6.1 Players, friends, presence

#### `player_card`
In: social. The same copy as in ranking, plus `last_seen_at`.

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| nickname | VARCHAR(32) | |
| tag | INT | |
| avatar | CODE(40) NULL | |
| level | INT DEFAULT 1 | |
| total_exp | BIGINT DEFAULT 0 | |
| vip_level | INT DEFAULT 0 | |
| guild_id | BIGINT NULL | |
| hidden | BOOLEAN DEFAULT FALSE | |
| profile_version | BIGINT DEFAULT 0 | |
| last_seen_at | DATETIME(3) NULL | written when the player goes offline |

Keys: PK `(account_id)` · INDEX `(nickname, tag)`

#### `friendship`
**Two rows per friendship** (A → B and B → A), written and deleted in one transaction. So "my friends" needs one
simple index. At most 200 friends.

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| friend_id | BIGINT | |
| created_at | DATETIME(3) | |

Keys: PK `(account_id, friend_id)`

#### `friend_request`
Only open requests. Accept and decline delete the row. Kept: 30 days.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| from_account_id | BIGINT | |
| to_account_id | BIGINT | |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · UNIQUE `(from_account_id, to_account_id)` · INDEX `(to_account_id)` · INDEX `(created_at)`

#### `block`

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| blocked_account_id | BIGINT | |
| created_at | DATETIME(3) | |

Keys: PK `(account_id, blocked_account_id)`

#### `presence_session`
One online period. Kept: 90 days.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| account_id | BIGINT | |
| connected_at | DATETIME(3) | |
| disconnected_at | DATETIME(3) NULL | empty = online. After a lobby restart, open rows are closed with `LOBBY_RESTART` |
| ip | CODE(45) | |
| client_version | CODE(20) | |
| disconnect_reason | CODE(24) NULL | |

Keys: PK `(id)` · INDEX `(account_id, connected_at)` · INDEX `(connected_at)` · INDEX `(disconnected_at)`

#### `ccu_history`
Players online, one row per node and minute, written by lobby from its status poll. Kept: 13 months.

| Column | Type | Meaning |
|---|---|---|
| at_minute | DATETIME(3) | |
| node | CODE(16) | `game-1`, `game-2`, `lobby` |
| players | INT | |
| rooms | INT | |

Keys: PK `(at_minute, node)`

#### `chat_phrase`

| Column | Type | Meaning |
|---|---|---|
| id | INT | sent over the network, so fixed by hand |
| code | CODE(40) | |
| text | JSON | per language |
| sort | INT DEFAULT 0 | |
| enabled | BOOLEAN DEFAULT TRUE | |

Keys: PK `(id)` · UNIQUE `(code)`

#### `emoticon`

| Column | Type | Meaning |
|---|---|---|
| id | INT | |
| code | CODE(40) | |
| sprite | CODE(60) | |
| sort | INT DEFAULT 0 | |
| enabled | BOOLEAN DEFAULT TRUE | |

Keys: PK `(id)` · UNIQUE `(code)`

#### `guild_command`

| Column | Type | Meaning |
|---|---|---|
| id | INT | |
| code | CODE(40) | |
| text | JSON | |
| needs_ping | BOOLEAN DEFAULT FALSE | |
| sort | INT DEFAULT 0 | |
| enabled | BOOLEAN DEFAULT TRUE | |

Keys: PK `(id)` · UNIQUE `(code)`

### 6.2 Guild

#### `guild`
**Every transaction that changes something of a guild locks this row first.** Never deleted as a row, because old
matches point to it.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| name | VARCHAR(32) | 3–16 characters. After disbanding `~<id>`, so the name is free again |
| tag | VARCHAR(8) NULL | 2–4 characters. Empty after disbanding |
| status | CODE(16) | `CREATING` (fee not paid yet), `ACTIVE`, `DISBANDED` |
| join_policy | CODE(16) DEFAULT 'REQUEST' | `OPEN`, `REQUEST`, `CLOSED` |
| min_level_to_join | INT DEFAULT 1 | |
| leader_id | BIGINT | |
| level | INT DEFAULT 1 | |
| exp | BIGINT DEFAULT 0 | inside the current level |
| treasury_blue | BIGINT DEFAULT 0 | |
| member_count | INT DEFAULT 1 | |
| version | BIGINT DEFAULT 1 | +1 for every change of name, tag or level |
| created_at | DATETIME(3) | |
| disbanded_at | DATETIME(3) NULL | |

Keys: PK `(id)` · UNIQUE `(name)` · UNIQUE `(tag)` · CHECK `treasury_blue >= 0`

#### `guild_member`

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | one guild per player |
| guild_id | BIGINT | |
| role | CODE(16) | `LEADER`, `VICE`, `MEMBER` |
| joined_at | DATETIME(3) | for the 24 h rules |

Keys: PK `(account_id)` · FK `guild_id → guild(id)`

#### `guild_join_request`
Only open requests. Kept: until `expires_at` (7 days).

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| guild_id | BIGINT | |
| account_id | BIGINT | |
| created_at | DATETIME(3) | |
| expires_at | DATETIME(3) | |

Keys: PK `(id)` · UNIQUE `(guild_id, account_id)` · INDEX `(account_id)` · INDEX `(expires_at)` · FK `guild_id → guild(id)`

#### `guild_invite`
Only open invites. Kept: until `expires_at` (7 days).

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| guild_id | BIGINT | |
| account_id | BIGINT | |
| invited_by | BIGINT | |
| created_at | DATETIME(3) | |
| expires_at | DATETIME(3) | |

Keys: PK `(id)` · UNIQUE `(guild_id, account_id)` · INDEX `(account_id)` · INDEX `(expires_at)` · FK `guild_id → guild(id)`

#### `guild_cooldown`

| Column | Type | Meaning |
|---|---|---|
| account_id | BIGINT | |
| until_at | DATETIME(3) | can't join another guild before this time |

Keys: PK `(account_id)`

#### `guild_level_rule`
20 rows.

| Column | Type | Meaning |
|---|---|---|
| level | INT | |
| exp_to_next | BIGINT | |
| member_cap | INT | |
| treasury_bonus_pct | INT | |

Keys: PK `(level)`

#### `guild_stats`

| Column | Type | Meaning |
|---|---|---|
| guild_id | BIGINT | |
| matches | BIGINT DEFAULT 0 | |
| wins | BIGINT DEFAULT 0 | |
| kills | BIGINT DEFAULT 0 | |
| play_seconds | BIGINT DEFAULT 0 | |
| rating | INT DEFAULT 1000 | |
| rating_season | INT | the season this rating belongs to. Moving halfway back to 1000 happens only once per season |

Keys: PK `(guild_id)` · INDEX `(rating DESC)` · FK `guild_id → guild(id)`

#### `guild_points`
Points per week and per season. A new period starts with a new row, so nothing has to be set to 0 on Monday. Kept:
weekly rows 13 weeks, seasons forever.

| Column | Type | Meaning |
|---|---|---|
| guild_id | BIGINT | |
| period_key | CODE(10) | `2026-W51` or `S3` |
| points | BIGINT DEFAULT 0 | |
| ranked_wars | INT DEFAULT 0 | 10 are needed for a place in the season |

Keys: PK `(guild_id, period_key)` · INDEX `(period_key)`

#### `guild_daily`
Counters of one guild and one game day, for the daily limits. Kept: 60 days.

| Column | Type | Meaning |
|---|---|---|
| guild_id | BIGINT | |
| game_day | DATE | |
| team_income_blue | BIGINT DEFAULT 0 | limit 2,000 |
| paid_matches | INT DEFAULT 0 | limit 10 |

Keys: PK `(guild_id, game_day)` · INDEX `(game_day)`

#### `guild_treasury_tx`
The ledger of the treasury, with the same rules as `wallet_tx`. Kept: 13 months.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| guild_id | BIGINT | |
| delta | BIGINT | |
| balance_after | BIGINT | |
| reason | CODE(16) | `MATCH`, `GUILD_MATCH`, `CONTEST`, `PAYOUT`, `ADMIN` |
| ref_id | CODE(64) | match id, guild match id, contest id, payout id, audit id |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · UNIQUE `(guild_id, reason, ref_id)` · INDEX `(guild_id, id)` · INDEX `(created_at)`

#### `guild_payout`
Gems from the treasury to one member. Kept: 13 months.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | payout id, also the ledger reference on both sides |
| guild_id | BIGINT | |
| account_id | BIGINT | |
| amount | BIGINT | |
| by_account_id | BIGINT | the leader |
| phrase_id | INT NULL | a predefined phrase instead of a free text note (D22: no free text between players) |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · INDEX `(guild_id)` · INDEX `(created_at)`

### 6.3 Guild matches and contests

#### `guild_match`
Kept: forever (a few hundred rows per day).

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | `guildMatchId` |
| kind | CODE(16) | `RANKED`, `CHALLENGE`, `CLASH`, `CONTEST` |
| players_per_side | INT | 5 or 10 |
| rule_set | CODE(16) | `KILLS`, `DOMINATION`, `CLASH` |
| stat_policy | CODE(16) DEFAULT 'NORMAL' | `NORMAL`, `EQUAL` |
| rated | BOOLEAN | decided at the start: the 4th war of the same two guilds on one day isn't rated |
| paid | BOOLEAN | decided at the start: over the daily limit there's no treasury income |
| contest_id | BIGINT NULL | |
| bracket_round | INT NULL | |
| bracket_slot | INT NULL | |
| game_no | INT NULL | 1–3 in a best-of-3 final, otherwise 1 |
| attempt | INT DEFAULT 1 | 2 = replayed after a VOID match |
| status | CODE(16) | `CREATED`, `RESERVED`, `PLAYING`, `FINISHED`, `VOID` |
| node | INT NULL | |
| room_id | CODE(24) NULL | |
| match_id | BINARY(16) NULL | the result in `tanio_ranking` |
| scheduled_at | DATETIME(3) NULL | |
| started_at | DATETIME(3) NULL | |
| ended_at | DATETIME(3) NULL | |
| deadline_at | DATETIME(3) NULL | |
| end_reason | CODE(16) NULL | |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · UNIQUE `(contest_id, bracket_round, bracket_slot, game_no, attempt)` · INDEX `(status, scheduled_at)` · FK `contest_id → contest(id)`

The unique key stops the scheduler from creating the same bracket match twice. For matches outside a contest these
columns are empty, and MySQL allows any number of empty keys.

#### `guild_match_side`

| Column | Type | Meaning |
|---|---|---|
| guild_match_id | BIGINT | |
| team | INT | 0–3 |
| guild_id | BIGINT | |
| score | INT DEFAULT 0 | |
| place | INT NULL | |
| rating_before | INT NULL | |
| rating_after | INT NULL | |
| treasury_reward | BIGINT DEFAULT 0 | |

Keys: PK `(guild_match_id, team)` · INDEX `(guild_id, guild_match_id)` · FK `guild_match_id → guild_match(id)`

#### `guild_match_player`

| Column | Type | Meaning |
|---|---|---|
| guild_match_id | BIGINT | |
| account_id | BIGINT | |
| team | INT | |
| played | BOOLEAN DEFAULT FALSE | |
| kills | INT DEFAULT 0 | |
| score | BIGINT DEFAULT 0 | |

Keys: PK `(guild_match_id, account_id)` · FK `guild_match_id → guild_match(id)`

#### `guild_challenge`
Kept: 90 days.

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| from_guild_id | BIGINT | |
| to_guild_id | BIGINT | |
| players_per_side | INT | |
| rule_set | CODE(16) | |
| starts_at | DATETIME(3) NULL | empty = now |
| status | CODE(16) | `OPEN`, `ACCEPTED`, `DECLINED`, `CANCELLED`, `EXPIRED`, `PLAYED` |
| created_by | BIGINT | |
| guild_match_id | BIGINT NULL | |
| created_at | DATETIME(3) | |
| expires_at | DATETIME(3) | |

Keys: PK `(id)` · INDEX `(from_guild_id, status)` · INDEX `(to_guild_id, status)` · INDEX `(status, expires_at)` · INDEX `(created_at)`

#### `contest`

| Column | Type | Meaning |
|---|---|---|
| id | BIGINT AUTO_INCREMENT | |
| type | CODE(16) | `SEASON`, `POINTS`, `TOURNAMENT` |
| season_key | CODE(10) NULL | `S3` for a season, so a season can't be created twice |
| name | JSON | |
| rules | JSON | modes, points per kill, players per side, rule set |
| prizes | JSON | |
| stat_policy | CODE(16) | |
| min_guild_level | INT DEFAULT 1 | |
| max_guilds | INT NULL | |
| registration_opens_at | DATETIME(3) NULL | |
| registration_closes_at | DATETIME(3) NULL | |
| starts_at | DATETIME(3) | |
| ends_at | DATETIME(3) | |
| status | CODE(16) | `DRAFT`, `REGISTRATION`, `RUNNING`, `FINISHED`, `CANCELLED` |
| created_by | BIGINT NULL | |
| created_at | DATETIME(3) | |

Keys: PK `(id)` · UNIQUE `(season_key)` · INDEX `(status, starts_at)`

#### `contest_entry`

| Column | Type | Meaning |
|---|---|---|
| contest_id | BIGINT | |
| guild_id | BIGINT | |
| status | CODE(16) | `REGISTERED`, `WAITING`, `CHECKED_IN`, `ACTIVE`, `OUT` |
| seed | INT NULL | |
| points | BIGINT DEFAULT 0 | |
| final_place | INT NULL | |
| registered_at | DATETIME(3) | |

Keys: PK `(contest_id, guild_id)` · INDEX `(guild_id)` · FK `contest_id → contest(id)`

#### `contest_roster`

| Column | Type | Meaning |
|---|---|---|
| contest_id | BIGINT | |
| account_id | BIGINT | one roster per player and contest |
| guild_id | BIGINT | |
| substitute | BOOLEAN DEFAULT FALSE | |

Keys: PK `(contest_id, account_id)` · INDEX `(contest_id, guild_id)` · FK `contest_id → contest(id)`

#### `contest_bracket`

| Column | Type | Meaning |
|---|---|---|
| contest_id | BIGINT | |
| round | INT | |
| slot | INT | |
| guild_a | BIGINT NULL | |
| guild_b | BIGINT NULL | |
| wins_a | INT DEFAULT 0 | for the best-of-3 final |
| wins_b | INT DEFAULT 0 | |
| winner_guild_id | BIGINT NULL | |
| starts_at | DATETIME(3) | |

Keys: PK `(contest_id, round, slot)` · FK `contest_id → contest(id)`

#### `contest_member_score`

| Column | Type | Meaning |
|---|---|---|
| contest_id | BIGINT | |
| account_id | BIGINT | |
| guild_id | BIGINT | |
| points | BIGINT DEFAULT 0 | |

Keys: PK `(contest_id, account_id)` · INDEX `(contest_id, guild_id, points DESC)` · FK `contest_id → contest(id)`

#### `contest_prize`

| Column | Type | Meaning |
|---|---|---|
| contest_id | BIGINT | |
| guild_id | BIGINT | |
| place | INT NULL | |
| treasury_blue | BIGINT DEFAULT 0 | |
| box_reward | JSON NULL | personal reward box for each player who took part |
| paid_at | DATETIME(3) NULL | |

Keys: PK `(contest_id, guild_id)` · FK `contest_id → contest(id)`

## 7. Seed data (`seed.sql`)

| Table | Rows | Source |
|---|---|---|
| `player_level_rule` | 100 | `progression.md` §3.1, §3.2 |
| `feature_rule` | 80 | `progression.md` §3.3, §4.1 |
| `vip_rule` | 6 | `economy-and-shop.md` §7 |
| `item_def` + `shop_offer` | 143 + 140 | start catalog, `economy-and-shop.md` §4. The free cannon shape, avatar and skin have no offer |
| `payment_product` | 6 | `economy-and-shop.md` §3 |
| `quest_def` | about 30 | not yet, to be written in Phase 4 |
| `daily_login_rule` | 7 | `liveops.md` §3 |
| `guild_level_rule` | 20 | `guild.md` §1–3. Exp to the next level: 1,000 × level |
| `chat_phrase`, `emoticon`, `guild_command` | about 20, 12, 8 | not yet, to be written in Phase 3 |
| `setting` | 13 | §2 |
