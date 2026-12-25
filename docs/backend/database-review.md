# Database Review

Status: **DONE** (2026-12-15, requirement R13). What was wrong or missing in the database design up to v3.2, how it's
solved now, and the tests behind it. The result is `database.md` (rules) and `database-schema.md`
(all tables). Since
2026-12-21 the columns are described only in the SQL files (D98).
Decisions: D66–D73. The ✔ marks of what was solved later were added on 2026-12-25 (R43).

## 1. Result

The basic idea was right and stays: one MySQL server, one schema per service, events between the services, schema
files edited by hand. But the details had **9 errors** that would have lost gems, stopped features or made a restore
unsafe, **12 gaps** where a rule had no place in the database, and **6 security or privacy problems**. All of them are
solved in the documents. Some parts became simpler.

## 2. Findings

### 2.1 Errors

| # | Problem in the old design | Solution |
|---|---|---|
| 1 | **Double sale.** With MySQL's default isolation level, two purchases at the same time both see "0 bought". An offer limited to 1 was sold twice (tested) | `READ COMMITTED` + lock the player row first (D68) |
| 2 | **Converting red to blue was impossible.** It writes two ledger rows, but the idempotency key had to be unique per account (error 1062) | own table for repeated requests; business key in the ledger (D70) |
| 3 | **Partitions by month were impossible** for `life_result` and `wallet_tx`: the partition column must be in every unique key (error 1503). And if the job for new partitions fails once, every insert fails (error 1526) | no partitions, nightly purge (D66) |
| 4 | Three tables had a column named `key`, a reserved word (error 1064) | renamed to `code`. All names are checked against MySQL's own list |
| 5 | **A new player's first screen could fail**: the player row was created by an event that can arrive after the first request. Also, the nickname belonged to two services | created at the first request or by the event, whichever comes first; the nickname belongs only to player-service (D73) |
| 6 | An event for two receivers had only one "sent" mark. If lobby was down, player would get the event again and again, or lobby would never get it | one outbox row per receiver (D69) |
| 7 | **Guild creation could lose 500 gems** if lobby stopped between the payment and the creation, or if the name was just taken | reserve the name first, then pay, then activate; a job finishes open cases (`database.md` §5) |
| 8 | **One dump per schema** can't be restored consistently: for example, a payout is missing in one schema but already paid in the other | one dump for all four + continuous binlog copy (D71) |
| 9 | If a phone lost the answer to a token refresh, its next try looked like theft and the player was logged out | the previous token is accepted for 60 more seconds |

### 2.2 Gaps

| # | What had no place | Now |
|---|---|---|
| 10 | Daily limits: 300 blue from pickups, 2,000 blue per guild, 10 paid guild matches | `player_daily`, `guild_daily` |
| 11 | "A repeated request returns the first answer": the answer wasn't stored | `idempotent_request` |
| 12 | Two instances of a service would both run the same job | `job_lock` |
| 13 | Switches that an admin changes (open modes, bots, maintenance) were lost at a restart | `setting` |
| 14 | "Every admin action is audited", but only player-service had the table | `admin_audit` in all four schemas |
| 15 | Payment: price and gems weren't copied into the order, no state for a wrong amount, no proof of what the payment API sent | `payment_order` with copies and `REVIEW`; `payment_event` |
| 16 | Leaderboards: no data for the `level` board, no mark for banned players, no guild tag | `player_card`, `guild_card` |
| 17 | Guild matches: best-of-3 final, replay after VOID, "not rated" and "not paid" | new columns in `guild_match` and `contest_bracket` |
| 18 | Weekly and season points had to be set to 0 for all guilds at the same moment; after a crash, ratings could be moved back twice | one row per period (`guild_points`); `rating_season` |
| 19 | `ccu_history` was in ranking, which doesn't know the number of players online | moved to lobby |
| 20 | Small things: quest title, time of the last nickname change, compensation for all players, season number | added. The season is calculated from a start date in the config |
| 21 | Nobody knew which change files were already applied in production | `schema_change` and `db.sh check` (D72, D92) |

### 2.3 Security and privacy

| # | Problem | Solution |
|---|---|---|
| 22 | `login_history` stored the typed username of failed logins. People sometimes type their password there | not stored |
| 23 | A banned player could use the shop for up to 30 more minutes (until the JWT expired) | status is also in `player` and checked in every writing transaction |
| 24 | The note in a treasury payout was free text between players, against D22 | a predefined phrase |
| 25 | The service users could drop tables in production | only read and write rights (`database.md` §4) |
| 26 | BCrypt uses only the first 72 bytes. A long Korean password would be cut without a message | at most 72 bytes |
| 27 | 10 wrong logins blocked a whole IP. With mobile networks, thousands of phones can share one IP | 50 per IP, 10 per account |

### 2.4 Simpler than before

- No partitions, and no job that creates them.
- The class tree is only in the `gamedata` files, no longer also in a table. The exchange rate is a setting instead of a
  table with one row.
- The grade is calculated, not stored. The required player level of an item is stored in one place instead of three.
- Friendships have two rows, so there's one simple query instead of two.
- Eight column types instead of any type. Only JSON needs an annotation in Java.
- One lock per player instead of `version` columns and repeated attempts.

## 3. Found outside the database

| Where | Problem | When |
|---|---|---|
| `deploy/nginx/tanio-routes.conf` | `/api/v1/players/{id}/stats` goes to player-service, but ranking-service has the data | ✔ done 2026-12-22 |
| `env/db.sh` | SQL errors in `reset` and `apply` are hidden | ✔ done |
| `decisions.md` D10, D11 | pointed to the wrong chapter of `architecture.md` | corrected |

## 4. Tests

On the dev server (4 cores, arm64) with a separate, temporary MySQL 8.0.28 and the settings of `database.md` §9 (2 GB
buffer pool instead of 10). Java tests with the pinned versions: Java 1.8.0_292, Hibernate 5.6, Connector/J 8.0.33.

| Test | Result |
|---|---|
| Create all tables exactly as designed | 71 different tables, 90 in total, no error |
| Reserved words, double indexes | none |
| Limit 1 per account, two purchases at the same time | `REPEATABLE READ`: 2 sold. `READ COMMITTED`: 1 sold |
| Load: complete result (ranking + player, 2 transactions, about 20 statements), 20 connections | **about 420 results/s**, half of them within 47 ms, 99 % within 64 ms, no deadlock. Needed: about 8/s at 2,000 players, maybe 25/s for a moment |
| Same load with the MySQL default level and with random order of the boards | also no deadlock. So the reason for `READ COMMITTED` is the double sale, not deadlocks |
| Purge of one day (300,000 of 10 million results) in steps of 1,000 | 27 s; slowest step 0.25 s |
| Leaderboard with names, one `JOIN` | 3.3 s |
| Leaderboard in two steps | 0.7 + 1.3 ms |
| My rank among 300,000, exact / stopping at 10,000 | 130 ms / 8 ms |
| Bytes per row | `database.md` §7 |
| Binlog per result | 4.3 KB, about 1.3 GB per day |
| JDBC URL of `database.md` §9 | TLS 1.2 is used, UTC is set, a query that is too long is stopped after 5 s |
| Which changes are instant or block writing | `database.md` §3.3 |
| What Hibernate's start check finds | `database.md` §3.1 |
| Time zones: JVM in UTC, Seoul and New York | moments and dates are stored and read correctly in all three |

**Java mapping without annotation**: `Long`–`BIGINT`, `Integer`–`INT`, `Boolean`–`BOOLEAN`, `String` and
enum–`VARCHAR`, `Instant`–`DATETIME(3)`, `LocalDate`–`DATE`, `UUID`–`BINARY(16)`. These fail the start check without
one: `JSON`, `TEXT`, `CHAR`, `TINYINT`/`SMALLINT` with `Integer`, `BINARY(32)`, `ENUM`.

## 5. Backup and restore drill

Data: 17 million rows, 6 GB on disk.

| Step | Result |
|---|---|
| Copy the binlog all the time (`--stop-never`) | works, also across a change of the binlog file |
| Full backup of all four schemas (`gzip -1`) | 51 s, 0.7 GB |
| After the backup: two new accounts, 500 gems for one player. Then the "accident": `DROP TABLE wallet_tx`. Then one more account | |
| Restore into an empty MySQL, replay up to the accident | **complete**: both accounts, the 500 gems, the ledger table, all 9,334,363 lives. The account created after the accident isn't there, as expected |

**Restore time** (the owner asked why it takes so long):

| Way | Time | With 100 million rows (estimate) |
|---|---|---|
| Simple: load the backup file with `mysql` | 9 min 20 s | almost 1 hour |
| **Fast**: 4 connections, safety writes off, indexes built at the end | **2 min 56 s** | **about 20 min** |

Why the simple way is slow (measured): it uses only one connection and therefore one CPU core (92 %), and it updates
all indexes for every single row. It also writes everything several times (binlog, redo log, doublewrite, table). The
disk was only 61 % busy. The fast way used 3.3 cores. Both results are identical: same columns, indexes and foreign
keys, and the same checksum for the 6 tables that were compared. So the fast way becomes the standard (`database.md`
§10).

## 6. Not tested

- No service code exists yet, so the services themselves, the event relay and the jobs are only designed. ✔ Built and tested since:
  the relay and the jobs on 2026-12-21 (`database.md` §12), the services in Phases 1–6 (`architecture.md` §7).
- The production server (x86_64, RHEL 9, its own disks) and the 25 GB of a full year. The times there will be different.
- The planning numbers (900 players on average, 4 min per life, 20,000 active players per day) are assumptions. Check
  them after the first public test.
