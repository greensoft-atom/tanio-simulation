# Database (MySQL 8.0.28)

Status: **DESIGN v3.2 (draft)**. Implements D3 and D21; tables for D27–D65.

## 1. Principles

- One MySQL server, **one schema per bounded context**: `tanio_identity`, `tanio_player`,
  `tanio_ranking`, `tanio_social`. One DB user per service, with privileges **only on its own
  schema**. No cross-schema joins.
- InnoDB, `utf8mb4` / `utf8mb4_0900_ai_ci`, UTC, `BIGINT` ids, `DATETIME(3)` times.
- MySQL holds persistent game-world data only. Never sockets, positions, room state or presence.
- Currency is `BIGINT`. Every balance change writes a ledger row (`wallet_tx`).
- Idempotency is enforced by unique keys: `idempotency_key`, `life_id`, `match_id`, `event_id`, `ticket_id`.

## 2. Schema workflow without a migration tool (D21)

```
backend/<service>/db/
  schema.sql          ← the full current schema (CREATE TABLE …); the single source of truth; edit freely
  seed.sql            ← reference data (level table, catalog, phrases, emoticons, dev accounts)
  changes/
    2026-12-20_add_hat_to_loadout.sql   ← ALTER statements for databases that already have data
```

- **Dev**: `env/db.sh reset <service>` drops and recreates the schema from `schema.sql` + `seed.sql`.
  `env/db.sh apply <service> <change.sql>` applies one change script.
- **Changing a table**: edit `schema.sql`, write the matching `changes/<date>_<name>.sql` if
  production data must be kept, and update the Java side (entity → repository → DTO → service).
- **Safety net**: every service starts with Hibernate `ddl-auto=validate`. A missing table, a missing
  column or a wrong type fails startup with a clear message, so code and schema can't drift apart
  silently. `changes/` files are listed in each release note and applied by hand before deploy.

## 3. Tables per schema (outline)

### `tanio_identity`

| Table | Key columns |
|---|---|
| `account` | id, username (unique), password_hash, status (ACTIVE/LOCKED/BANNED/DELETED), roles, created_at, last_login_at |
| `auth_session` | id (sid), account_id, refresh_hash, family_id, expires_at, revoked_at, client_version, ip |
| `login_history` | id, account_id (nullable for an unknown username), username_tried, ip, result (OK/BAD_PASSWORD/LOCKED/BANNED), client_version, created_at; partitioned by month |
| `ban` | id, account_id, reason, expires_at, created_by |
| `outbox` | event_id, aggregate_id, type, payload JSON, created_at, published_at, attempts |

### `tanio_player`

| Area | Table | Key columns |
|---|---|---|
| Profile | `player` | account_id (PK), nickname, tag (unique together), level, exp, grade, feature_points, class_choices, vip_level, vip_points, birth_month, birth_day, created_at, version |
| Progression | `player_level_rule` | level (PK), exp_to_next, extra_condition JSON, reward JSON |
| | `feature_rule` | feature (0–7), level (1–10), required_grade, price_blue, price_red, bonus_pct |
| | `player_feature` | account_id, feature, level (PK account_id + feature) |
| | `tank_class_rule` | class_code (PK), parent_code, tier, unlock_mode (START/CHOICE), required_player_level |
| | `player_tank_class` | account_id, class_code, source (START/CHOICE/PURCHASE), unlocked_at |
| Economy | `wallet` | account_id, currency (BLUE/RED), balance, version (PK account_id + currency) |
| | `wallet_tx` | id, account_id, currency, delta, balance_after, reason, ref_type, ref_id, idempotency_key (unique per account), created_at; partitioned by month |
| | `item_def` | id, category (EXP_BOX, CANNON_SHAPE, AVATAR, EQUIPMENT, PACKAGE, TANK_CLASS, SKIN), code, name JSON, attributes JSON (exp amount, effect params, contents), stackable, required_level, enabled |
| | `shop_offer` | id, item_def_id, quantity, price_blue, price_red (nullable, ≥ 1 set), discount_pct, starts_at, ends_at, limit_per_account, required_level, sort, enabled |
| | `purchase` | id, account_id, offer_id, currency, price, idempotency_key, created_at |
| | `inventory` | account_id, item_def_id, quantity, acquired_at (PK account_id + item_def_id) |
| | `loadout` | account_id (PK), avatar_item_id, cannon_shape_item_id, slot1..slot4_item_id, skin_item_id |
| | `vip_rule` | vip_level, min_points, daily_reward_pct, stat_bonus_pct, extra_daily_quests |
| | `conversion_rule` | from RED to BLUE, rate, enabled |
| Payment | `payment_product` | id, gems, currency (BLUE/RED), real_amount, real_currency, enabled |
| | `payment_order` | id, account_id, product_id, amount, real_currency, status (CREATED/PAID/FAILED/EXPIRED/REVERSED), payment_tx_id (unique), created_at, paid_at |
| LiveOps | `quest_def` | id, kind (DAILY/OVERALL), objective, mode_filter, target, reward JSON, prev_quest_id, min_player_level, weight, enabled, sort |
| | `player_quest` | account_id, quest_id, period_key, progress, completed_at, claimed_at (PK account_id + quest_id + period_key) |
| | `daily_login_rule` | day (1–7), reward JSON |
| | `player_login_calendar` | account_id, cycle_day, last_claim_day |
| | `reward_campaign` | id, name JSON, starts_at, ends_at, reward JSON, min_level, enabled |
| | `reward_box` | id, account_id, source (DAILY_LOGIN/BIRTHDAY/HOLIDAY/CONTEST/ADMIN), source_ref, reward JSON, available_from, expires_at, claimed_at; unique (account_id, source, source_ref) |
| | `news` | id, category, title JSON, body JSON, image_url, pinned, status, publish_at, expire_at, author_type, created_by, created_at |
| Common | `admin_audit`, `processed_event` (inbox), `outbox` | |

### `tanio_ranking`

| Table | Key columns |
|---|---|
| `life_result` | life_id (PK), account_id, guild_id, mode, node, room_id, started_at, ended_at, score, level, kills, bot_kills, shapes, gems, items_used JSON, death_cause, killer_account_id; partitioned by month |
| `match_result` | match_id (PK), mode, guild_match_id (nullable), room_id, started_at, ended_at, winner_team, data JSON |
| `match_participant` | match_id, account_id, team, guild_id, won, score, kills |
| `player_stats` | account_id, mode, games, kills, deaths, best_score, wins, play_seconds |
| `leaderboard_entry` | board, mode, period_key (`2026-12-14`, `2026-W50`, `S1`, `all`), subject_id (account or guild), value, updated_at; index (board, mode, period_key, value DESC) |
| `display_name` | account_id, nickname, tag, avatar, guild_tag (cache filled by events) |
| `guild_name` | guild_id, name, tag, level (cache filled by `GuildChanged`) |
| `processed_event`, `outbox`, `ccu_history` | |

### `tanio_social`

| Table | Key columns |
|---|---|
| `social_profile` | account_id, nickname, tag, avatar, level, last_seen_at |
| `friendship` | account_low, account_high, created_at (PK both) |
| `friend_request` | id, from_account, to_account, status, created_at |
| `block` | account_id, blocked_account_id |
| `presence_session` | id, account_id, connected_at, disconnected_at, ip, client_version, disconnect_reason |
| `chat_phrase` | id, key, text JSON (per language), enabled, sort |
| `emoticon` | id, key, sprite, enabled, sort |
| `guild_command` | id, key, text JSON, needs_ping, enabled |
| `guild`, `guild_member`, `guild_join_request`, `guild_invite`, `guild_cooldown`, `guild_stats`, `guild_treasury_tx`, `guild_payout`, `guild_level_rule` | see `guild.md` §6 |
| `guild_match`, `guild_match_side`, `guild_match_player`, `guild_challenge`, `contest`, `contest_entry`, `contest_roster`, `contest_bracket`, `contest_member_score`, `contest_prize` | see `guild-battles.md` §9 |
| `outbox` | |
| `processed_event` | |

## 4. Result write path (ranking-service, one transaction per result)

```
INSERT life_result (life_id …)                  -- duplicate ⇒ already applied ⇒ return 200
UPSERT player_stats; UPSERT leaderboard_entry for daily/weekly/season/alltime (only if better)
INSERT outbox ResultRecorded{accountId, lifeId, exp, gems, …}
```

player-service consumes `ResultRecorded`: it inserts into `processed_event` (duplicate ⇒ skip),
credits blue gems + `wallet_tx` (daily pickup cap), adds player exp and checks `player_level_rule`
for level-ups (feature points, grade, class choices), advances quests, and debits used equipment,
all in one transaction. lobby-service (guild) consumes the same event for guild exp, stats and
treasury income.

## 5. Operations

- Backups: nightly `mysqldump --single-transaction --routines` per schema + binlog for point-in-time
  recovery (production), kept 14 days. Dump and binlog are copied to the app host, the binlog every 5 min, so
  a lost MySQL host costs at most 5 min of data. Restore test every month (D46).
- HikariCP pools: 10 per stateless service instance, 5 for lobby. `max_connections=300`.
- Slow query log at 200 ms (already enabled on the dev MySQL).
