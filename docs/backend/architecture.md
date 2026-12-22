# Backend Architecture (overview)

Status: **DESIGN v3.4**, after decisions D1–D82 (`decisions.md`; owner's words in `requirements-log.md`). All design questions are
answered; `open-questions.md` lists the few facts that are still missing.

| Topic | Doc |
|---|---|
| Domains, services, communication, project layout | `services.md` |
| Code structure, layers, patterns | `code-guide.md` |
| Lobby: presence, friends, party, quick chat, matchmaking | `lobby.md` |
| Guild: roles, treasury, leader commands | `guild.md` |
| Guild wars, challenges, contests | `guild-battles.md` |
| Player level, grade, cannon features, tank classes | `progression.md` |
| The same as diagrams, and the reasons for the numbers | `progression-diagrams.md`, `progression-plan.md` |
| All 31 tank classes: stats, barrels, rules (from the client) | `tank-classes.md` |
| Movement, bullets, collisions, camera view, AI (from the client) | `movement-and-physics.md` |
| Gems, wallet, payment, shop, equipment, VIP | `economy-and-shop.md` |
| Quests, reward boxes, news | `liveops.md` |
| Realtime protocol, rooms, simulation, anti-cheat | `realtime-and-rooms.md` |
| Game modes | `game-modes.md` |
| HTTP API | `http-api.md` |
| MySQL: rules, transactions, sizes, settings, backup | `database.md` |
| MySQL: all tables | `database-schema.md`; the columns are in `backend/<service>/db/schema.sql` |
| MySQL: review findings and test results | `database-review.md` |
| Toolchain, offline build, release | `build-and-offline.md` |
| Original client protocol (reference for rules only) | `client-protocol.md` |

## 1. Fixed environment

| Item | Production | Dev server (this machine) |
|---|---|---|
| OS | RHEL 9 | Ubuntu 24.04, **arm64** |
| Java | 1.8.0_292 | 1.8.0_292 (`tools/jdk8u292`, arm64 build) |
| MySQL | 8.0.28 | 8.0.28 (`tools/mysql-8.0.28`, user-local, 127.0.0.1:3306) |
| nginx | 1.18.0, `http` module only | 1.18.0, no `stream` (`tools/nginx-1.18.0`, :8080/:8443, user-local) |
| Build | Maven 3.9.9, fully offline | same (`tools/apache-maven-3.9.9`, `.m2repo`) |
| Client | Unity 2019 (upgrade), .NET 4.x | |
| Network | public IP, no domain; `ws://`, `http://`/`https://` (self-signed) | |

## 2. Big picture

```
 Unity client
   │ HTTP(S) REST (JWT)          │ WS /ws/lobby (JWT, JSON)        │ WS /ws/game/{n} (ticket, binary)
   ▼                             ▼                                 ▼
 ┌──────────────────────────────── nginx 1.18 (public :80/:443) ────────────────────────────────┐
 └───┬──────────────┬──────────────┬──────────────┬───────────────────────┬────────────────────┘
     ▼              ▼              ▼              ▼                       ▼
 identity-svc   player-svc     ranking-svc    lobby-svc  ── reserve ──▶ game-server ×N
 (auth, JWT)    (profile,      (results,      (presence,  ◀─ presence ── (rooms, modes,
                 progression,   stats,         friends,                   simulation)
                 economy,       leaderboards)  party, guild,    results ──▶ ranking-svc
                 payment,                      chat,
                 liveops)                      matchmaking)
     │              │              │              │
     └──────────────┴──── MySQL 8.0.28: tanio_identity · tanio_player · tanio_ranking · tanio_social
                          (one schema per context; outbox events between services)
```

## 3. Main flows

1. **Register / login**: `POST /api/v1/auth/register|login` (username + password) → access JWT
   (RS256, 30 min) + refresh token (rotating, 30 days, stored hashed) (D18).
2. **Lobby**: the client opens `/ws/lobby` with the JWT → presence ONLINE, friends, party, notifications.
3. **Play**: `queue.join(mode)` → the lobby reserves seats on a game-server → `match.found{wsUrl,
   ticket}` → the client connects to the game-server → server-authoritative play.
4. **Results**: when a life or match ends, the game-server posts the result to ranking-service
   (spooled locally if that fails). Ranking stores it and updates leaderboards, then publishes
   `ResultRecorded` → player-service grants player exp (level, grade, gem gift), blue gems,
   quest progress and equipment use; the guild module adds guild exp and treasury income.
5. **Meta**: profile, cannon features, tank-class unlocks, wallet, payment, shop, loadout, quests,
   reward boxes, news, guilds and leaderboards over REST.

## 4. Robustness principles

- **The server is authoritative** for every rule that matters (D5). Clients send intents only.
- **Idempotency everywhere**: results by lifeId/matchId, purchases by Idempotency-Key, events by
  eventId, payments by paymentTxId, reward boxes by (account, source, ref), guild payouts by payoutId.
- **No distributed transactions.** Each consistency boundary is one service and one schema.
  Cross-service effects go through outbox events (at-least-once delivery + deduplication).
- **Isolation**: a room can fail without affecting others; game-servers keep running if MySQL or
  other services are down (results are spooled); stateless services run 2 instances each.
- **Bounded resources**: queues, buffers and rate limits on every input path.

## 5. Deployment (systemd + fat JARs, D10)

```
/opt/tanio/releases/<version>/<service>.jar   /opt/tanio/current → releases/<version>
/etc/tanio/                                   settings and keys of the server (0600, user tanio), TANIO_CONFIG_DIR points here
/var/lib/tanio/spool/game-server-<n>/          result spool
/var/log/tanio/<service>[-<n>].log             JSON logs, rotated by logback
```

| Unit | Port (127.0.0.1) | Instances at 2,000 CCU |
|---|---|---|
| `tanio-identity@.service` | 8110, 8111 | 2 |
| `tanio-player@.service` | 8120, 8121 | 2 |
| `tanio-ranking@.service` | 8130, 8131 | 2 |
| `tanio-lobby.service` | 8140 | 1 |
| `tanio-game@.service` | 9101, 9102 (WS + /internal) | 2 |

- JVM (Java 8): G1GC, `-XX:MaxGCPauseMillis=50`, `-Xms` equal to `-Xmx` (stateless services 512 MB–1 GB,
  lobby 1 GB, game-server 2 GB), GC logs, heap dump on OOM.
- nginx routes paths to upstreams, blocks `/internal/**` and `/actuator/**` publicly, and doesn't
  log query strings on WS locations. RHEL: firewalld opens only 80/443; SELinux
  `httpd_can_network_connect=1`.
- **Hosts (D46)**:

| Host | Size | Runs |
|---|---|---|
| App | 8 cores, 16 GB, 200 GB SSD (backups need about 90 GB), public IP, ≥ 100 Mbit/s | nginx and all services |
| MySQL | 4 cores, 16 GB, 200 GB SSD, private network only | MySQL 8.0.28 (`innodb_buffer_pool_size` 10 GB) |

  Game traffic at 2,000 players is about 32–64 Mbit/s (2–4 KB/s each). Backups of the MySQL host are copied to the app host.
  There's no replica in v1: if the MySQL host fails, running rooms go on and results wait in the spool, but login, shop and
  new matches stop.

## 6. Operations without a metrics stack (D11)

- `/actuator/health` per process (localhost). `GET /internal/status` on game-servers and lobby
  (CCU, rooms, tick p99, queue sizes, spool backlog).
- An admin API on each service (`administration.md`): status page, accounts, players, gems, shop content, switches, guilds.
  Every change is audited.
- `ccu_history` (one row per node per minute, written by lobby) for capacity trends. JSON logs with requestId,
  accountId and roomId.
- Scripts: `tanio status`, `tanio drain <node>`, `tanio deploy <version>`, `tanio backup`, `tanio restore`.

## 7. Delivery phases

In every phase, the admin endpoints are built together with their feature (`administration.md` §8).

0. **Foundations**: offline toolchain ✔, dev MySQL ✔, main POM + shared library ✔, schema and start data of all databases ✔,
   Eclipse on Windows ✔ (`windows-eclipse.md`), game data extracted from client assets.
1. **Identity + Player** (done 2026-12-22): register ✔, login ✔, own profile ✔, refresh/logout ✔, events between services ✔, wallet and
   VIP points ✔, cannon upgrades ✔, exp and level-up ✔, class unlocks ✔, catalog, shop, inventory, loadout ✔, admin endpoints for all of
   these ✔, payment orders with a test payment ✔, nightly checks of balances and payments ✔, `GET /config` with maintenance and lowest
   client version ✔, own devices, own logins, deleting the account ✔, nickname, birthday, public card, rules for the client ✔.
2. **Realtime core**: protocol, game-server, FFA mode, bots, tickets, results → ranking → rewards; load test
   at 2,000 CCU.
3. **Lobby + Guild, first public test**: presence, friends, party, quick chat/emotes, matchmaking, guilds (treasury,
   commands), equipment in battle, 2 Teams mode; nginx/systemd/release
   scripts, backup, runbooks, RHEL 9 rehearsal (D45). At the end: a public test with FFA + 2 Teams (D47).
4. **LiveOps + other modes**: quests, reward boxes, news, VIP; 4 Teams/Domination/Tag/Maze; Guild War and Guild Clash
   (ranked queue, challenges, rating); the web admin page (D60).
5. **Guild contests**: seasons, points events, tournaments. They need real guilds and tuned guild wars first.

Client work (separate team, from Phase 1): new HTTP + WS layers, server-driven gameplay, lobby UI.
The OpenAPI spec (springdoc) and the realtime protocol spec are the contracts.
