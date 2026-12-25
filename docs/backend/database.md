# Database (MySQL 8.0.28)

Status: **v4.7** (2026-12-25, R43: checked against the code). Built in Phases 1–6; v4.6 added the treasury and the guild copies
(step 4f). Implements D3, D21, D66–D73, D92, D95, D96 and D105.
Reviewed and tested on MySQL 8.0.28 (`database-review.md`).

| Doc | Content |
|---|---|
| this file | rules: schemas, changing tables, transactions, events, sizes, settings, backup |
| `backend/<service>/db/schema.sql` | all columns, keys and indexes, each with a short comment |
| `database-schema.md` | all tables on one page, how they belong together, types, rules bigger than one column |
| `database-review.md` | what was wrong in the earlier design, and the test results |

## 1. Overview

One MySQL server with four schemas. Each schema belongs to one service, and only this service reads and writes it.

```
 identity-service ×2     player-service ×2        ranking-service ×2      lobby-service ×1       game-server ×2
        │                      │                        │                      │                 (no database)
        ▼                      ▼                        ▼                      ▼
 ┌─────────────────┐  ┌───────────────────┐   ┌──────────────────┐   ┌────────────────────┐
 │ tanio_identity  │  │ tanio_player      │   │ tanio_ranking    │   │ tanio_social       │
 │ login, sessions │  │ profile, gems,    │   │ results, stats,  │   │ friends, guilds,   │
 │ bans            │  │ shop, quests, news│   │ leaderboards     │   │ guild wars,contests│
 │ 9 tables        │  │ 34 tables         │   │ 13 tables        │   │ 38 tables          │
 └─────────────────┘  └───────────────────┘   └──────────────────┘   └────────────────────┘

 events (outbox → HTTP → inbox):
   identity ──▶ player, lobby               account created (only to player), banned, deleted
   player   ──▶ ranking, lobby              nickname, avatar, level, VIP changed
   ranking  ──▶ player, lobby               result of a life, result of a match
   lobby    ──▶ player, ranking             guild changed (both), member joined or left, payout, contest prize, system news
```

Rules:

1. **No table is shared** and no SQL joins two schemas. A service that needs another service's data keeps a small
   copy, filled by events (`player_card`, `guild_card`).
2. **Only lasting data.** Positions, rooms, queues, parties and live presence stay in memory (D3).
3. **Each kind of data has one owner:**

| Data | Owner | Copies |
|---|---|---|
| Login name, password, ban | identity | `status` in player, `hidden` in ranking and social |
| Nickname, avatar, level, VIP | player | `player_card` in ranking and social |
| Gems | player | none. The guild treasury is separate and belongs to lobby |
| Results, boards | ranking | none |
| Guild, members, rating | lobby | `guild_card` and `guild_id` in player and ranking |
| Tank classes, battle rules | `gamedata` (JSON files in `tanio-common`) | none. No table for the class tree |

## 2. Names and types

- Names: lower case with underscore, singular (`guild_member`). Never use a MySQL reserved word such as `key`, `rank`
  or `groups`.
- Types: only the eight of `database-schema.md` §1. Text `utf8mb4_0900_ai_ci`; codes, keys and hashes `ascii_bin`.
- **Ids made by MySQL**: `BIGINT AUTO_INCREMENT` (accounts, guilds, orders, boxes).
- **Ids made outside MySQL**: `BINARY(16)` UUID that starts with the time (version 7), for events, lives and matches.
  New rows then land at the end of the table, not at random places. No server number has to be configured. Read it in
  SQL with `BIN_TO_UUID(life_id)`.
- Time is always UTC, written by Java. All JVMs run with `-Duser.timezone=UTC`. Both hosts use `chronyd`.
- Real money is stored in the smallest unit (199 = 1.99 USD). Gems are `BIGINT`.
- **Foreign keys** only where a wrong delete would hurt: to definitions (`item_def`, `payment_product`) and inside one
  group (`guild` → members, `contest` → entries). Big and fast tables have none. No foreign key to `player`: the code
  guarantees it.

## 3. Changing the schema by hand (D21)

```
backend/<service>/db/
  schema.sql          ← the full current schema; the single source of truth; edit freely
  seed.sql            ← reference data (level table, catalog, phrases, dev accounts)
  changes/
    2026-12-20_add_hat_to_loadout.sql   ← ALTER statements for databases that already have data
    order.txt                           ← the order in which tanio deploy applies them; a new file goes at the end
```

**Steps**: edit `schema.sql` → write the change file if a database with data must be kept, and add its name at the end of
`changes/order.txt` (D191: files of one day can't rely on their names; the release and `tanio deploy` refuse a file that isn't
listed, and `ChangeOrderTest` finds it in the build; a line is empty, a `#` comment in its first column, or exactly one file
name, read the same way by both, D193) → change the Java side
(entity → repository → DTO → service) → reset the dev database and start the service. A new table also gets one line in
`database-schema.md`; columns aren't repeated there.

**Test a change file** on a database with the old state before production: the build creates its test databases from `schema.sql`,
so it never runs a change file. One trap: `setting.value` is JSON, so compare it as JSON: `value = CAST('false' AS JSON)`, not
`value = 'false'` (found on 2026-12-22 with `2026-12-22_maintenance_number.sql`).

**Three commands** (only for a MySQL on the same computer, so they can never delete production data):

| Command | Eclipse on Windows | Dev server |
|---|---|---|
| **reset**: delete and create again | run configuration `db reset player`, `2 db reset all` | `env/db.sh reset <service\|all>` |
| **apply**: run a change file, keep the data | `DevTool` with `db-apply <service> <file>` | `env/db.sh apply <service> <file>` |
| **check**: compare with `schema.sql` | run configuration `3 db check all` | `env/db.sh check <service\|all>` |

Both columns use the same program, `DevTool` in `tanio-common/src/test`. It shows an SQL error with the line in the file and refuses
a file that isn't UTF-8.

### 3.1 What the start check finds, and what it doesn't

Every service starts with Hibernate `ddl-auto=validate`. Tested result:

| Found at start | **Not** found |
|---|---|
| missing table | text too short in the database (`VARCHAR(10)`, Java allows 200) |
| missing column | `NULL` / `NOT NULL` different |
| wrong type | missing unique key or index |
| | a new `NOT NULL` column without a default that Java doesn't know. The start is fine, but **every insert fails** |

So a new column is `NULL` or has a `DEFAULT`, and **check** finds everything of the right column.

### 3.2 Is this database the same as `schema.sql`?

**check** loads `schema.sql` into an empty helper database, compares tables, columns, types, defaults, indexes, foreign keys and
checks, and deletes the helper database again. It also lists the change files that weren't applied yet:

```
tanio_player:
  - loadout.hat_item_id: missing in the database. schema.sql has: bigint NULL
  - changes/2026-12-28_add_hat_to_loadout.sql: not applied yet
```

Each database notes its applied files in the small table `schema_change`. This is only a notebook, not a migration tool: nothing runs
by itself, and you can still change everything by hand.

**Production**, at every release with a database change. `tanio deploy` does this by itself (below); these are the steps by hand:

| # | Where | What |
|---|---|---|
| 1 | database server | write the structure into a file, without any player data (commands below), and copy it to your PC |
| 2 | your PC | `DevTool` with `db-check player player.sql`. It lists exactly the change files that are missing. Anything else is a surprise: clear it up first |
| 3 | database server | make a backup, then run the missing files, oldest first: `mysql tanio_player < 2026-12-28_add_hat_to_loadout.sql` |
| 4 | database server | note each file: `INSERT INTO schema_change (file_name) VALUES ('2026-12-28_add_hat_to_loadout.sql')` |
| 5 | both | steps 1 and 2 again → `OK, the same as schema.sql`. Now start the new version |

```bash
mysqldump --no-tablespaces --no-data tanio_player > player.sql
mysqldump --no-tablespaces --no-create-info tanio_player schema_change >> player.sql
```

Since step 3f `tanio deploy` does it with one command (`operations.md` §4): it reads `schema_change`, needs a dump of the last
26 hours, runs the missing files in the order of `changes/order.txt` and notes each one. Steps 1, 2 and 5 stay a good check by hand.

### 3.3 Changing a big table while the game runs (8.0.28)

| Change | Effect |
|---|---|
| add a column **at the end** | instant (`ALGORITHM=INSTANT`) |
| rename a column | instant. But the old Java version no longer finds it, so not in a running system |
| add an index | online, the game goes on (`ALGORITHM=INPLACE, LOCK=NONE`) |
| add a column in the middle, drop a column | rebuilds the table (instant only from 8.0.29) |
| change a type; `VARCHAR` from 63 or fewer to 64 or more characters | copies the table, **writing is blocked** |

- Write the `ALGORITHM=…` you expect into the `ALTER`. MySQL then refuses to start instead of blocking the game.
- One change per file. An `ALTER` can't be rolled back, so a file with five changes can stop in the middle.
- During a release the old and the new version run at the same time. First add, remove one release later.

### 3.4 Changing data by hand

| Data | By SQL? |
|---|---|
| rules, prices, texts (`*_rule`, `shop_offer`, `quest_def`, `setting`, …) | yes. The services see it after at most 60 s (cache). If the new rows are broken, for example a level is missing, they keep the old values and write an ERROR into the log |
| gems, guild treasury | **no**, use the admin API. Otherwise the balance and the ledger don't match |
| nickname, level, ban | no, use the admin API. Otherwise the copies in the other schemas stay old |
| delete an item or a product | no, set `enabled = 0`. A player may own it |

## 4. Database users

| User | Rights | Used by |
|---|---|---|
| one per service: `tanio_identity`, `tanio_player`, `tanio_ranking`, `tanio_lobby` | `SELECT, INSERT, UPDATE, DELETE` on its own schema (the lobby's is `tanio_social`) | the running service: `tanio.db.<service>.user` and `.password` in `tanio.properties` |
| `tanio_admin` | everything on the four schemas | `tanio deploy` for change files (`/etc/tanio/mysql-admin.cnf`, only root reads it), and you |
| `tanio_backup` | `SELECT, SHOW VIEW, TRIGGER, LOCK TABLES, EVENT` on the four schemas; `RELOAD`, `PROCESS`, `REPLICATION CLIENT`, `REPLICATION SLAVE` | the dump and the binlog copy (§10, `/etc/tanio/mysql-backup.cnf`) |

In production a service user **can't** change tables. So a programming error or an SQL injection can't drop one. On
dev there's only one user for all four schemas (`tanio_dev` on the dev server, `root` on your PC), written in
`backend/local/tanio.properties` as `tanio.db.user` (a service without its own `tanio.db.<service>.user` uses it). In production
each user may log in only from the app host, and the connection uses TLS. The statements: `operations.md` §3.

## 5. Transactions and locks (D68)

**Three rules:**

1. **Isolation level `READ COMMITTED`** (the MySQL default is `REPEATABLE READ`). With the default, a transaction that
   waited for a lock can still see old data. In the test, an offer with "limit 1 per account" was sold twice that way.
2. **Lock the owner first.** Every writing transaction starts with `SELECT … FOR UPDATE` on the main row: `player` in
   player-service, `guild` in lobby. Then two requests of the same player run one after the other, and the code after
   the lock is simple: read, check, write. Different players never wait for each other. Read the rows to change **after** the
   lock: Hibernate gives a row that the transaction read before again, without the changes committed meanwhile (D156).
3. **Always the same order**, so that two transactions can't block each other: contest → guilds by ascending id →
   everything else; a guild match that ends (its result, a void) locks its row before its guilds, and nothing locks a guild
   before a guild match (D186). Never lock two players in one transaction, with two exceptions in lobby: a change between two
   players (a friend request, accept, removal, block) locks both `player_card` rows, the lower account id first (D139), and locks
   nothing else; a change of guild membership locks the guild, then the `player_card` rows whose `guild_version` rises (a
   disband: all members), also the lower account id first (D173). Friend changes never lock a guild, so the order stays fixed.

If MySQL still reports a deadlock or a lock timeout (errors 1213 and 1205), the class `Transactions` in `tanio-common` repeats
the whole transaction up to 3 times. Every transaction starts there (`code-guide.md` §7). No HTTP call is made inside a transaction.

**Main transactions**

| Use case | Schema | Steps in one transaction |
|---|---|---|
| Life or match result | ranking | insert `life_result` (exists → done) · stats · boards · outbox to player, and to lobby if the player has a guild |
| Reward for a result | player | **lock player** · inbox · exp and level · pickup limit (`player_daily`) · wallet + ledger · quests · used equipment (also when the rewards are skipped, D143) · outbox |
| Purchase | player | key · **lock player** · offer, level, limit, price · wallet + ledger · item · `purchase` · VIP points · store the answer |
| Convert, feature upgrade, class choice | player | key · **lock player** · check · wallet + ledger · change · VIP points (feature upgrade) · store the answer |
| Claim a quest or box | player | **lock player** · not claimed yet? · reward · `claimed_at` |
| Payment credited | player | **lock player** · order still `CREATED` or `EXPIRED`? · order `PAID` · wallet + ledger · `payment_event` |
| Join, leave, kick | social | **lock guild** · member limit · member row · cooldown · the player's other requests and invites (step 3e; the outbox with the events of Phase 4) |
| Guild exp of a result | social | inbox · still a member? · **lock guild** · still a member? · exp and level (step 3e, D155) |
| Treasury distribution | social | key · **lock guild** · leader? · sum ≤ treasury · members for 24 h? · daily rows of the receivers in account order (`blue + amount <= cap`) · per member: payout + ledger + outbox (step 4f) |
| Treasury income of a match | social | inbox · the guilds of the players in id order: **lock guild** · members · stats · income, the daily cap, ledger (step 4f, D172) |
| Tournament step: register, withdraw, check-in, seating | social | **lock contest** · status and times · entries and roster · the guild's tournament columns by an update of just them, guilds in id order (step 5f, D186) |
| Guild match finished | social | inbox · **lock the guild match** · **lock guilds by id** · sides, players · rating · points · daily limit · treasury + ledger · outbox; a tournament game: no rating or treasury, its bracket changes in the next tournament run |
| Tournament run (the engine, after a game's end, an admin's decide or replay) | social | **lock contest** · bracket, entries · an admin's void: lock the guild match · the guilds' tournament columns by updates of just them, in id order · the end: entries, prize rows, `CLOSING` (step 5f part 2, D186) |
| Tournament game start · not started | social | **lock contest** · its slot `DUE` for that game · **lock guilds by id** · match, sides · slot `PLAYING` · or: lock the guild match · `VOID` · slot `DUE` again (D186) |
| Refresh token | identity | lock the session row · compare the hash · write the new one |

"Key" = the row in `idempotent_request`. It's the only thing written before the lock. A second request with the same key waits
there until the first one is finished, and then gets its answer. Requests with different keys never meet in this table.

**Balance**: the player row is locked, so the service reads the balance, checks it, and writes the new balance and
the ledger row with `balance_after`.

**Guild creation** needs two services (fee in player, guild in lobby). To never lose gems:

1. lobby: insert the guild with status `CREATING` and the leader's `guild_member` row. Name, tag and the player are now reserved
   (the unique keys and the primary key of `guild_member`).
2. lobby → player: `POST /internal/players/{id}/guild-fee`, outside any transaction. player-service checks the blocked words and
   takes 500 blue with the reason `GUILD_CREATE` and the guild id as reference, once: a repeat answers 200 and pays nothing.
3. lobby: status `ACTIVE`. If player-service refused (not enough gems, a blocked word, a ban: any 4xx), the guild and the member row
   are deleted instead. Without an answer (5xx, timeout) the guild stays `CREATING`.

The job `guild-fees` repeats step 2 every minute for guilds that are still `CREATING` after 2 min, for example after a crash; the
same player's next create goes on with its guild at once. Only one call per guild at a time (a set in the lobby's memory), and a
fee that was taken answers "paid" for good, also after a ban or a new blocked word. As built in step 3e (D154, D156).

## 6. Doing things exactly once

| Danger | Protection |
|---|---|
| The phone repeats a request, or the player taps twice | `idempotent_request`: the same key returns the stored answer. A second tap with a new key: `expectedPrice` stops it, because the next level costs more |
| An event arrives twice | `processed_event`, written in the same transaction as the effect |
| A result is sent again from the spool | primary key `life_id` / `match_id` |
| A mistake in the code books something twice | unique business key in the ledgers (`reason` + `ref_id`) |
| Payment callback, confirm and job at the same time | player lock + order status + unique `payment_tx_id` |
| A box is claimed twice | unique `(account_id, source, source_ref)` + `claimed_at` |
| Two instances run the same job | `job_lock` |
| The rating is reset twice at the end of a season | `rating_season` |

**Events (outbox)**

```
business transaction ── writes ──▶ outbox: one row per event AND receiver
relay (one instance, holds job_lock "outbox:<receiver>") every 0.5 s:
   WAITING rows whose time has come → PENDING again
   read up to 100 PENDING rows by id, without accounts that have a WAITING row
   POST them as one list to the receiver's /internal/events
   receiver: one transaction per event (inbox + effect) → answers which ones are done and which ones it refused
   done → SENT     refused → WAITING, later events of the same account wait too     receiver down → everything waits
```

**This is in the code** (`tanio-common`, package `events`). Identity sends `AccountRegistered` to player and `AccountStatusChanged`
to player and lobby (the class `AccountEvents`). Ranking gets no event from identity: a ban reaches it with `ProfileChanged` of
player (`ranking.md` §6).

- **One row per receiver**: if lobby is down, player still gets its events.
- **The addresses** are in `application.yml` or `tanio.properties`, for example
  `tanio.player.url=http://127.0.0.1:8120,http://127.0.0.1:8121`. If the first instance doesn't answer, the next one gets the list.
- **Receiver down** isn't counted as a failed attempt. The relay tries again every 5 s, and the status page shows it.
- **Refused** (the receiver answers, but can't handle this event): next try after 2 s, 4 s, 8 s … at most 5 min. After 20 refusals,
  about 70 min, it becomes `DEAD`: an ERROR in the log and a number on the status page. When the reason is repaired, an admin sends
  it again (`administration.md` §4.1).
- **Crash**: if the sending instance is killed in the middle, its lock ends after at most 1 min and the other instance goes on. The
  receiver skips what it already has. After a normal stop the other instance goes on at once.
- **Only our own services** may call `/internal/**`: nginx blocks the path, and every call needs the header `X-Internal-Token`
  (`tanio.internal-token`, the same in all services). Without this setting a service doesn't start.
- The order is guaranteed only for the same aggregate and the same sender. Events from different senders can arrive in
  any order. So copies (`player_card`, `guild_card`) are written with "insert or update, only if the version is
  newer", and a missing row is never an error. The ban of a player has no version, there the time decides
  (`player.status_changed_at`).
- **Speed**: about 78 new players per second on the dev server, about 10 times what we expect at the launch.
- The inbox is kept for 14 days. Nobody may resend an event that is older than that.

**New account**: the event `AccountRegistered` can arrive later than the first request of the new player. So
player-service creates the player (row, two wallets, loadout, login calendar) **at the first request or at the event,
whichever comes first**. lobby does the same with `player_card`.

## 7. How long data is kept, and how big it gets

Planning numbers: 2,000 players at peak, 900 on average, 4 min per life → **about 300,000 lives per day**. About
20,000 active players per day and 500,000 accounts after the first year. Bytes per row are measured with indexes;
numbers marked ~ are estimates.

| Table | Rows per day | Kept | Rows | Bytes per row | Size |
|---|---|---|---|---|---|
| `wallet_tx` | 350,000 | pickups 35 days, others 13 months, payments forever | 48 million | 314 | **15 GB** |
| `life_result` | 300,000 | 35 days | 10.5 million | 227 | **2.4 GB** |
| `leaderboard_entry` | 100,000 | daily 35 days, weekly 13 weeks, seasons and all-time forever | ~10 million | 140 | 1.4 GB |
| `presence_session` | 60,000 | 90 days | 5.4 million | 176 | 1.0 GB |
| `outbox` (all) | 470,000 | 3 days | 1.4 million | 494 | 0.7 GB |
| `processed_event` (all) | 550,000 | 14 days | 7.7 million | 92 | 0.7 GB |
| `player_quest` | 100,000 | daily 14 days | ~6 million | 95 | 0.6 GB |
| `login_history` | 24,000 | 90 days | 2.2 million | ~200 | 0.4 GB |
| `reward_box` | 20,000 | 90 days | 1.8 million | 235 | 0.4 GB |
| `inventory_tx` | ~100,000 (a third of the lives use equipment) | 60 days | ~6 million | ~150 | ~0.9 GB |
| all tables per account | | forever | 500,000 accounts | ~1,200 | 0.6 GB |
| **Total** | | | | | **about 26 GB** |

Other tables that grow (step 6c, D192); the numbers are estimates (~) for the same planning load:

| Table | Rows per day | Kept | Rows | How |
|---|---|---|---|---|
| `auth_session` (identity) | ~5,000 new devices | 30 days after the last use, then 30 more; at most 20 per account (D189) | ~0.5 million | purge rule |
| `idempotent_request` (player, lobby) | a few thousand | 2 days | small | purge rules |
| `friend_request`, `guild_join_request`, `guild_invite` (lobby) | a few thousand | 30 days; 1 day after the end | small | purge rules |
| `match_result`, `match_participant` (ranking) | ~5,000 matches, ~50,000 players | 35 days | ~2 million | purge rule, 40 matches per statement (up to 24 players each in TEAMS4): the players go with their match (`ON DELETE CASCADE`) |
| `ccu_history` (lobby) | 1,440 per node | 400 days | ~1.2 million with 2 nodes | purge rule |
| `player_daily` (player) | ~20,000 | 60 days | ~1.2 million | purge rule |
| `guild_daily`, `guild_payout_daily` (lobby) | ~2,000 each | 35 days | ~70,000 each | purge rules |
| `guild_treasury_tx`, `guild_payout` (lobby) | ~10,000, ~2,000 | 13 months; admin corrections for ever | ~5 million | purge rules |
| `guild_challenge` (lobby) | ~500 | 90 days | ~45,000 | purge rule |
| `guild_points` (lobby) | weekly rows of the active guilds | weeks 13 weeks, seasons for ever (one row per guild and season) | ~100,000 | the nightly guild purge (job `guild-purge`, 03:40 UTC): 1,000 rows per statement |
| `guild_match`, `guild_match_side`, `guild_match_player` (lobby) | ~300 matches, ~4,000 rows together | ended matches 400 days; open ones and those of contests for ever | ~1.6 million | the nightly guild purge: per step the 50 oldest ended matches outside contests (key `ix_created_at`), locked, then their players, sides and the matches |
| `contest*` (lobby) | a few contests a month; a points event ~20,000 `contest_member_score` rows | for ever | ~0.5 million per year | none: the history of the contests, made by admins |
| `purchase`, `payment_order`, `payment_event` (player) | ~5,000 | for ever | ~2 million per year | none: the proof of each purchase and the `limit_per_account` |
| `admin_audit` (all) | a few hundred | for ever | small | none: every admin action |

Every other table has one row per account, guild or period (for example `player_stats`, `guild_member`, `guild_cooldown`), or
rows that only admins add (settings, rules, the catalog, news, bans): it doesn't grow with the play.

- **No partitions** (D66). MySQL wants the partition column in every unique key, which would break our protection
  against duplicates. They aren't needed either: a nightly job deletes one day of results (300,000 rows) in 27 s.
- **Purge job**: every night at 04:00 UTC, one per schema, in steps of 1,000 rows with a commit after each step (fewer where a
  row takes others with it: `rows` of the rule). Each kept-for-a-while table has an index on its time column. Which table, which
  column and how many days: `tanio.purge.rules` in the YAML files, for example
  `outbox: {table: outbox, time: created_at, days: 3, only: "status = 'SENT'"}`. A new rule needs no code.
  Rows without a time, or in more than one table, need code: the lobby's job `guild-purge` (`GuildPurge`, D192).
- Why 35 days for results: a season has 28 days, so a season board can be recalculated completely.
- **Binlog**: about 2 GB per day (4.3 KB per result measured, plus the rest), 28 GB for 14 days. **Full backup**:
  about 4 GB, 60 GB for 14 days. Together with the copied binlog that's about 90 GB on the app host, so it needs 200
  GB instead of 100 GB.
- IP addresses are personal data. They're deleted after 90 days together with the login and presence rows, and at once when the
  player deletes the account (D107).

## 8. Reading fast

- **Leaderboard in two steps**: first the top 150 from `leaderboard_entry`, then the names with `WHERE account_id IN
  (…)`, then drop hidden players and show 100. The same in one `JOIN` took 3.3 s in the test, in two steps 2 ms. MySQL
  chose the wrong table first.
- **My rank**: count the better entries, but stop at 10,000 (8 ms). Below that the client shows "10,000+".
- Boards are cached for 30 s, rules and catalog for 60 s per instance. Because of the price check (`expectedPrice`),
  an old cache can never charge a wrong price.
- **No long reads during play**: every service query is stopped after 5 s (`max_execution_time` in the connection, not
  in the server, so the backup isn't affected).
- `open-in-view=false`. Lists are read as DTOs. Big inserts use `JdbcTemplate` batches.
- Entities with a given id (`player`, `life_result`) implement `Persistable`. Otherwise Spring Data runs an extra
  `SELECT` before every insert.

## 9. Server and connection settings

Production `my.cnf` (16 GB RAM). Everything here was started on 8.0.28, with a smaller buffer pool:

```ini
[mysqld]
character-set-server       = utf8mb4
collation-server           = utf8mb4_0900_ai_ci
default-time-zone          = '+00:00'
transaction-isolation      = READ-COMMITTED
max_connections            = 200
innodb_buffer_pool_size    = 10G
innodb_log_file_size       = 1G          # 2 files. innodb_redo_log_capacity exists only from 8.0.30
innodb_flush_method        = O_DIRECT
innodb_flush_log_at_trx_commit = 1       # a committed purchase survives a power failure
sync_binlog                = 1
innodb_lock_wait_timeout   = 5           # default 50 s is too long for a player
innodb_rollback_on_timeout = ON
innodb_print_all_deadlocks = ON
local_infile               = OFF
mysqlx                     = OFF
server-id                  = 1
log-bin                    = binlog
binlog_expire_logs_seconds = 1209600     # 14 days
slow_query_log             = ON
long_query_time            = 0.2
```

**Dev** (D110): `env/mysql-dev.sh` uses the lines from `transaction-isolation` to `innodb_print_all_deadlocks`, and a binlog
that is kept 3 days. On a Windows PC, put the same four lines into `my.ini` under `[mysqld]` (`windows-eclipse.md`). So a test on dev
waits for a lock as long as production does.

JDBC URL of every service:

```
jdbc:mysql://<db-host>:3306/tanio_player?sslMode=REQUIRED&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true
  &rewriteBatchedStatements=true&sessionVariables=max_execution_time=5000
hibernate.jdbc.time_zone=UTC   hikari.transaction-isolation=TRANSACTION_READ_COMMITTED   hikari.connection-timeout=3000
```

| Service | Instances | Pool | Connections |
|---|---|---|---|
| identity | 2 | 10 | 20 |
| player | 2 | 10 | 20 |
| ranking | 2 | 10 | 20 |
| lobby | 1 | 10 (was 5: guild, contest and event work share it) | 10 |
| **Total** | | | **70** of 200 |

In lobby and game-server, no database or HTTP call runs on a network thread.

MySQL must never be reachable from the internet: the MySQL 8.0 line gets no security updates any more (since April
2026), and the version is fixed (D7).

## 10. Backup and restore (D71)

| What | How | Where |
|---|---|---|
| Full backup, every night at 03:00 UTC | **one** `mysqldump --single-transaction --source-data=2 --databases` with **all four schemas** | app host, 14 days |
| Every change since then | `mysqlbinlog --read-from-remote-server --raw --stop-never`, running all the time as a systemd unit on the app host | app host, 14 days |

- **All schemas in one dump**, because they belong together. With one dump per schema, a restore could contain a guild
  payout that the player never got, or the other way round.
- The binlog is copied continuously instead of every 5 min, so a lost MySQL host costs seconds of data, not minutes.
- **Never restore a single schema** into a running system. To repair one table, restore everything on another machine
  and copy the rows by hand.
- Restore test every month (`operations.md` §8). Write the needed time into the table of `operations.md` §10.3.

**After an accident** (for example a dropped table at 14:05), the steps of `operations.md` §8:

1. Stop the services. The game-servers may run on, results wait in their spool.
2. Find the time just before the accident in the copied binlog (`mysqlbinlog -v --base64-output=DECODE-ROWS`).
3. `tanio restore <dump> --to <empty MySQL> --until "<that time>"`: the last full backup the fast way (below), then the
   binlog from the position written in the backup up to that time.
4. Create the users, make a new full backup with a new binlog copy, start the services. Waiting results and events are
   delivered, and duplicates are skipped.

**Fast restore** (3 times as fast in the test; with a full year of data about 20 min instead of 1 hour):

- `tanio restore` ✔ (step 3f) splits the backup file into tables, data and indexes. It creates the tables without
  indexes, loads the data with 4 connections at the same time, and builds the indexes at the end, the foreign keys last.
- It writes no binlog of its own (`sql_log_bin=0`, `--disable-log-bin`) and sets `innodb_flush_log_at_trx_commit=2` during the
  restore. `innodb_doublewrite=OFF` in the target's `my.cnf` makes it faster still (needs a restart in 8.0.28; on again
  afterwards). If something fails, the restore simply starts again from an empty MySQL.
- The less data, the faster the restore. That's another reason to keep results for 35 days only.

## 11. Nightly checks

After the purge, at 04:30 UTC, the job `nightly-checks` compares numbers that must match. Every problem is an ERROR in the log, and
the status page shows how many each check found. It never repairs anything by itself (D105).

**In the code**: wallets, payments, events, battle uses and guilds (step 3e: `member_count` and the leader of active guilds, no
members in a disbanded guild, no guild that waits for its fee for an hour; step 4f: the treasury), and matches in ranking (step 4f,
D172). The check of `player.guild_id` is not built.
Each is a bean of the type `NightlyCheck`; a new check needs no other change.

| Check | Must be |
|---|---|
| `wallet.balance` | = `balance_after` of the newest ledger row. Only if that row is younger than the shortest purge time of `wallet_tx` (35 days), because newer rows of an inactive player may be deleted already. 1,000 players per query |
| `guild.treasury_blue` | = `balance_after` of the newest treasury row, as for the wallet only if that row is younger than the purge time (400 days); a guild made since then without rows has 0 (step 4f) |
| `guild.member_count` | = number of `guild_member` rows; exactly one `LEADER`, the one of `leader_id` |
| `player.guild_id` | = `guild_member` (compared through the internal API). Not built |
| outbox | no `DEAD` rows, no `PENDING` rows older than 10 min |
| matches (ranking) | every counted match and every guild match of the last 2 days has all its final lives (`players`) an hour after its end; else the lobby never got `MatchRecorded` (`ranking.md` §10) |
| payments | no `REVIEW` orders, no `CREATED` orders older than 1 h, no message of the last day that a person must clear up (`economy-and-shop.md` §3) |
| battle uses | no player with `battle.missing-alert` (10) or more items used in battle without owning them in the last day (`economy-and-shop.md` §4.1). A few are normal; many look like a trick |

**Measured** on 2026-12-22 (MySQL 8.0.28, 630,000 ledger rows): the wallet query for 1,000 players with 60 rows each takes 0.1 s. It
reads the unique key of `wallet_tx` only, so the time grows with the rows per player: 100,000 players need about 10 s to 1 min.

## 12. To do in Phase 1

| # | Task |
|---|---|
| 1 | ✔ done 2026-12-15: `schema.sql` and `seed.sql` per service |
| 2 | ✔ done 2026-12-21: `tanio-common` with `job_lock`, outbox relay, inbox, `idempotent_request`, purge job, repeat after a deadlock, UUID v7 |
| 3 | ✔ done 2026-12-21: `DevTool` with `reset`, `apply` and `check` (§3) |
| 4 | ✔ done 2026-12-22: `env/mysql-dev.sh` has the isolation level, lock timeout and binlog of production (D110) |
| 5 | ✔ done 2026-12-22: the nightly checks of §11 for wallets, payments and events |
| 6 | ✔ done 2026-12-22: nginx sends `/api/v1/players/{id}/stats` to ranking-service |
| 7 | ✔ done in step 3f (D157), tried on RHEL 9 in Docker on 2026-12-25 (D194): users of §4, `my.cnf` of §9, backup units and `tanio restore` of §10 (`operations.md` §3, §7, §8) |
