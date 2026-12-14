# Database (MySQL 8.0.28)

Status: **DESIGN v3 (draft)**. Implements D3 and D21.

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

| Table | Key columns |
|---|---|
| `player` | account_id (PK), nickname, tag, avatar_item_id, level, exp, created_at, version |
| `level_rule` | level (PK), exp_required, extra_condition JSON (e.g. `{"gamesPlayed":20}`), reward JSON |
| `item_def` | id, type (CANNON, AVATAR, CANNON_SHAPE, HAT, EXP_BOX, …), code, rarity, stackable, attributes JSON, required_level, enabled |
| `cannon_feature_rule` | cannon_item_id, feature (DAMAGE, RELOAD, BULLET_SPEED, PENETRATION, …), level, bonus_value, required_player_level, cost_gems |
| `player_cannon` | account_id, cannon_item_id, feature levels (one column per feature, or a child table `player_cannon_feature`) |
| `shop_offer` | id, item_id / bundle JSON, price_currency, price, starts_at, ends_at, limit_per_account, enabled |
| `inventory` | account_id, item_id, quantity, acquired_at (PK account_id + item_id) |
| `loadout` | account_id, cannon_item_id, avatar_item_id, cannon_shape_item_id, hat_item_id |
| `boost_arm` | account_id, item_id, armed_at, consumed_ticket_id (unique), consumed_at |
| `wallet` | account_id, currency, balance, version |
| `wallet_tx` | id, account_id, currency, delta, balance_after, reason, ref_id, idempotency_key (unique per account), created_at |
| `purchase` | id, account_id, offer_id, price, idempotency_key, created_at |
| `processed_event` (inbox), `outbox` | |

### `tanio_ranking`

| Table | Key columns |
|---|---|
| `life_result` | life_id (PK), account_id, mode, node, room_id, started_at, ended_at, score, level, kills, shapes, gems, death_cause, killer_account_id; partitioned by month |
| `match_result` | match_id (PK), mode, room_id, started_at, ended_at, winner_team, data JSON |
| `match_participant` | match_id, account_id, team, won, score, kills |
| `player_stats` | account_id, mode, games, kills, deaths, best_score, wins, play_seconds |
| `leaderboard_entry` | board, mode, period_key (`2026-12-14`, `2026-W50`, `S1`, `all`), account_id, value, updated_at; index (board, mode, period_key, value DESC) |
| `display_name` | account_id, nickname, tag (cache filled by events) |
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
| `processed_event` | |

## 4. Result write path (ranking-service, one transaction per result)

```
INSERT life_result (life_id …)                  -- duplicate ⇒ already applied ⇒ return 200
UPSERT player_stats; UPSERT leaderboard_entry for daily/weekly/season/alltime (only if better)
INSERT outbox ResultRecorded{accountId, lifeId, exp, gems, …}
```

player-service consumes `ResultRecorded`: it inserts into `processed_event` (duplicate ⇒ skip),
credits the wallet + `wallet_tx`, adds exp, and checks `level_rule` for level-ups, all in one
transaction.

## 5. Operations

- Backups: nightly `mysqldump --single-transaction --routines` per schema + binlog for point-in-time
  recovery (production), 14-day retention, monthly test restore **[Q5]**.
- HikariCP pools: 10 per stateless service instance, 5 for lobby. `max_connections=300`.
- Slow query log at 200 ms (already enabled on the dev MySQL).
