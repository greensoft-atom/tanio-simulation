# Backend Architecture (overview)

Status: **v4.3** (2026-12-25, R43), after decisions D1–D199 (`decisions.md`; owner's words in `requirements-log.md`). Phases 1
to 7 are built (§7); the load test of Phase 2 is in `load-test.md`. Still open: the load test on the production host, then the
first public test (§7, step 3f). `open-questions.md` lists the few facts that are still missing.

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
| Game-server: rooms, simulation, bots, results, operations, load test | `realtime-and-rooms.md` |
| Realtime protocol: the contract for the client | `game-protocol.md` |
| Results, statistics, leaderboards, rewards per life | `ranking.md` |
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
3. **Play**: `POST /api/v1/play {mode}` (Phase 2), from Phase 3 also `party.play` on the lobby socket for a party (D141) →
   the lobby reserves a seat on a game-server and signs a ticket → the client opens `/ws/game/<node>` and sends `Hello` with the
   ticket → server-authoritative play (`game-protocol.md`).
4. **Results**: when a life or match ends, the game-server writes the result into a spool file and sends the file to
   ranking-service every second. Ranking stores it and updates leaderboards, then publishes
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
/opt/tanio/releases/<version>/lib/<service>.jar   /opt/tanio/current → releases/<version>, previous → the one before
/etc/tanio/                                   settings and keys of the server (root:tanio 0640), TANIO_CONFIG_DIR points here
/var/lib/tanio/spool/game-server-<n>/          result spool
/var/log/tanio/<service>-<n>.log               plain text logs, rotated by logback; GC logs next to them
/var/backups/tanio/{dumps,binlog}/             the nightly dump and the copied binlog, 14 days
```

All of it, the first installation and the runbooks: `operations.md` (D145, D157).

| Unit | Port (127.0.0.1) | Instances at 2,000 CCU |
|---|---|---|
| `tanio-identity@.service` | 8110, 8111 | 2 |
| `tanio-player@.service` | 8120, 8121 | 2 |
| `tanio-ranking@.service` | 8130, 8131 | 2 |
| `tanio-lobby.service` | 8140 | 1 |
| `tanio-game@.service` | 9101, 9102 (WS + /internal) | 2 |

- JVM (Java 8): G1GC, `-XX:MaxGCPauseMillis=50` (game-server 10, `realtime-and-rooms.md` §5.8), `-Xms` equal to `-Xmx`
  (stateless services 512 MB–1 GB, lobby 1 GB, game-server 2 GB), GC logs, heap dump on OOM.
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

- `/actuator/health` per web service, `/internal/health` per game-server (localhost). `GET /internal/status` on game-servers
  (players, rooms, tick p99, I/O delay, spool backlog); the lobby has no `/internal/status`: its view of the nodes is
  `GET /api/v1/admin/lobby/rooms` and `…/online`.
- An admin API on each service (`administration.md`): status page, accounts, players, gems, shop content, switches, guilds.
  Every change is audited.
- `ccu_history` (one row per node per minute, written by lobby) for capacity trends. Plain text logs with the requestId (web
  services) and the room id (game-server).
- One command on the app host, `tanio` (`operations.md`): `status`, `deploy <file>`, `rollback`, `restart`, `drain`, `kick`, `bots`,
  `threads`, `backup`, `restore`. On the dev server `env/tanio.sh`.

## 7. Delivery phases

In every phase, the admin endpoints are built together with their feature (`administration.md` §8).

0. **Foundations**: offline toolchain ✔, dev MySQL ✔, main POM + shared library ✔, schema and start data of all databases ✔,
   Eclipse on Windows ✔ (`windows-eclipse.md`), game data extracted from client assets ✔ (the files of step 2a, `game-data.md`).
1. **Identity + Player** (done 2026-12-22): register ✔, login ✔, own profile ✔, refresh/logout ✔, events between services ✔, wallet
   and VIP points ✔, cannon upgrades ✔, exp and level-up ✔, class unlocks ✔, catalog, shop, inventory, loadout ✔, admin endpoints for
   all of these ✔, payment orders with a test payment ✔, nightly checks of balances and payments ✔, `GET /config` with maintenance
   and lowest client version ✔, own devices, own logins, deleting the account ✔, nickname, birthday, public card, rules for the
   client ✔.
2. **Realtime core** (designed 2026-12-22, D111–D119; done 2026-12-22, D120–D135): protocol, game-server, FFA with bots, tickets,
   results → ranking → rewards, load test at 2,000 CCU. Six steps, each with its tests and admin part:

   | Step | What | Admin part | Done when |
   |---|---|---|---|
   | 2a ✔ | `tanio-game`: game data files from the client values with their checks (`game-data.md`), protocol reader and writer, join ticket, life result, test vectors (`game-protocol.md` §12). `/config` takes the game data version from the files | | every file is checked at start; every message is written and read again. Done 2026-12-22 (D120) |
   | 2b ✔ | game-server: Netty, connections, rooms and workers, the tick with all systems of FFA, view and packets, spool, drain (`realtime-and-rooms.md`) | status, drain, kick (`/internal/**`, `env/tanio.sh`) | the formula tests give the client's numbers; room and connection tests. Done 2026-12-22 (D121–D128) |
   | 2c ✔ | bots (`realtime-and-rooms.md` §8) | switches `bots.enabled`, `bots.fill-to`; `tanio bots` until the lobby runs | a room with one test player fills up to 8 tanks; bots farm, hunt and flee. Done 2026-12-22 (D129) |
   | 2d ✔ | lobby-service with matchmaking only (`lobby.md` §4.1–§4.4), battle profile in player-service, nginx routes | players online, rooms, player place, kick, `mode.<MODE>.enabled`, players per minute | login → `/play` → play through nginx; a second connection takes the tank over. Done 2026-12-22 (D131) |
   | 2e ✔ | ranking-service (`ranking.md`), events `ProfileChanged` (player → ranking) and `ResultRecorded` (ranking → player); `AccountStatusChanged` goes from identity to player and lobby, and ranking learns of a ban through `ProfileChanged` (`ranking.md` §6); rewards in player-service | results of a player, clear boards, `season.first-day`, `battle.*` | a life gives exp and gems within 2 s and shows on the boards; ranking down for a minute loses nothing. Done 2026-12-22 (D133, D134) |
   | 2f ✔ | load test (`load-test.md`, the program `backend/loadtest`), tuning | `env/loadtest.sh` | the targets below are met. Done 2026-12-22 (D135): met where a node has cores of its own, as on the production host; the test runs again on that host before the public test |

   **Targets of the load test** (D119), 2,000 simulated players for 30 minutes, about 100 FFA rooms:

   | Measure | Target |
   |---|---|
   | Tick time of one room | p99 ≤ 5 ms |
   | Busy time of a worker per 50 ms | p99 ≤ 25 ms (half the tick) |
   | Traffic per player (payload) | on average ≤ 3 KB/s down, ≤ 0.5 KB/s up |
   | Time between two packets at a test player | p99 ≤ 80 ms |
   | GC | pauses p99 ≤ 20 ms; heap after a full collection ≤ 1 GB |
   | Results | none missing, none twice, also when a node is drained during the test |
   | Errors | no ERROR in any log, no protocol error |

   At the end of Phase 2 the client team can play against the dev server with the new client.
3. **Lobby + Guild, first public test** (designed 2026-12-22, D136–D145, changed after the review of the design; built
   2026-12-23, D146–D157; still open: the load test on the production host, then the public test): six steps, each with its
   tests and admin part. Not in Phase 3: waiting queues and match modes, the guild treasury, battle commands, guild boards and
   battles (Phase 4–5).

   | Step | What | Admin part | Done when |
   |---|---|---|---|
   | 3a ✔ | lobby socket `/ws/lobby` (`lobby.md` §2–§3): token at the handshake and with `auth`, one socket per account, `hello`, ping, limits; presence from the socket and the node polls (§7); `presence_session`; player cards from `ProfileChanged`; friends, requests, blocks, search (§8); nginx location | sockets online, close a socket, a notice to everybody online; a player's friends and blocks, remove a friendship | a friend sees ONLINE → IN_GAME → ONLINE within 3 s; a block hides everything; the limits hold. Done 2026-12-22 (D146, D147) |
   | 3b ✔ | quick chat and emotes with the catalog (§9); party, `party.play`, joining a friend (§10) | catalog entries on and off; parties online, break up a party | a party of 4 is in one room within 1 s; nothing reaches a blocked player. Done 2026-12-22 (D148, D149) |
   | 3c ✔ | 2 Teams (`game-modes.md` §6): teams in the reservation, bases, no friendly fire, bots per team, protocol additions with test vectors; quick chat and emotes in the room | `mode.TEAMS2.enabled`; teams in `GET /lobby/rooms` | every placement goes to the smaller team when it fits; with bots both teams have the same number of tanks; a party never splits; no friendly damage; nobody hits into or out of a base. Done 2026-12-22 (D150, D151) |
   | 3d ✔ | equipment in battle (`economy-and-shop.md` §4.1): counts in the ticket, `UseItem`, Level Up, Mine, Camouflage, Detection Scope, uses in the life result, taken from the inventory once per life; hidden things aren't sent | a player's battle uses; the nightly check of missing items | the room never allows more than the ticket's counts; every use is taken once; uses above the owned count only when a visit starts before the last results arrived, and reported. Done 2026-12-22 (D152, D153) |
   | 3e ✔ | guilds (`guild.md` §7): create, join, roles, leave and kick, transfer, the claim, disband, guild exp from 2 Teams, guild channel, broadcasts; guild id and tag in the ticket and the roster | search, details, rename, change the leader, disband; the nightly guild check | creating a guild never loses or doubles gems; a kicked member loses the guild channel at once. Done 2026-12-23 (D154–D156) |
   | 3f ✔ | release and operations (D145): release file, `tanio deploy` and rollback, systemd units, backup units (D71) and `tanio restore`, runbooks; the RHEL 9 rehearsal (owner's OK for Docker); the load test on the production host (D135) | `tanio status`, `tanio deploy`, `tanio rollback`, `tanio backup`, `tanio restore` | a release goes out and back without losing a result or an event; a restore works; the targets of D119 and below hold on the production host. Built 2026-12-23 (D157) and rehearsed with user units on the dev server and on RHEL 9 in Docker (2026-12-25, D194; `operations.md` §10). Still open: the load test on the production host |

   **Targets of Phase 3** (D136), in addition to those of Phase 2:

   | Measure | Target |
   |---|---|
   | Presence | a change reaches the friends with a socket within 3 s, usually 1–2 s (the node's list and the lobby's poll run every second) |
   | Lobby sockets | 2,000 sockets, one presence change per player and minute: a push leaves the lobby within 200 ms (p99) of the change it sees, not counting the wait of the 1 s limit; no full GC, and the heap after a GC stays under 300 MB |
   | Playing together | a party of 4 is in one room (2 Teams: one team) within 1 s of `party.play` |
   | 2 Teams | team sizes differ by at most 1 when no party joins; never damage between teammates |
   | Equipment and gems | no more uses than the ticket allows; each use taken once; creating a guild never loses or doubles gems |
   | Release | deploy and rollback on the RHEL 9 rehearsal without losing a result; the nightly backup restores |

   At the end: a public test with FFA + 2 Teams (D47).
4. **LiveOps + other modes** (designed 2026-12-23, D158–D166; done 2026-12-23, D167–D179): eight steps, each with its tests and
   admin part. Every new mode starts switched off (`mode.<MODE>.enabled` 0). Not in Phase 4: contests, scheduled challenges,
   system news (Phase 5).

   | Step | What | Admin part | Done when |
   |---|---|---|---|
   | 4a ✔ | reward boxes (`liveops.md` §3): daily login with the VIP bonus, birthday, campaigns, boxes from an admin, made when the player looks; claims; news for the client (§4), without a token (D159) | boxes of a player, a box for a player, campaigns, news | two claims at the same time give one reward; no source gives two boxes for one day, year or campaign; a switched-off campaign stops its boxes. Done 2026-12-23 (D159, D167) |
   | 4b ✔ | quests (`liveops.md` §2): the daily set with the VIP extra quests, overall chains, progress from life results, claims; the start pool (D160) | quests; a player's quests of a day | a life counts once; the progress shows within 2 s of the life's end; the daily list stays for the day. Done 2026-12-23 (D160, D168) |
   | 4c ✔ | the web admin page (`administration.md` §7, D161) under `/admin/`, plain HTML and JavaScript | every screen of D161 | every action of the page goes through the admin API with its reason; nothing of a player is shown as HTML; the page needs nothing from the internet. Done 2026-12-23 (D161, D169) |
   | 4d ✔ | 4 Teams (`game-modes.md` §7, D162): the team code for N teams, four bases, bots per team, protocol additions with test vectors | `mode.TEAMS4.enabled`; four teams in `GET /lobby/rooms` | the rules of 3c hold for four teams. Done 2026-12-23 (D162, D170) |
   | 4e ✔ | match rooms and Domination (`game-modes.md` §8, D163): match phases, the end, `qualified`, the win bonus and the `wins` board, the match result to ranking, dominators, `ModeState` | `mode.DOMINATION.enabled`; a player's matches; match phase in the room status | one match result per match, also when ranking is down or the node is drained; a win counts once; a match without enough humans per team counts for nobody; the end comes within one tick of its rule. Done 2026-12-23 (D163, D171) |
   | 4f ✔ | guild treasury, payouts, battle commands, tags on the boards (`guild.md` §3–§4, D164). Part 1: the treasury (`guild.md` §8, D172); part 2: commands and tags (`guild.md` §9, D173) | treasury correction; the treasury and payouts on the guild page; commands in the catalog | the treasury never goes below 0; income only for a win against others; each payout is credited once; the daily limits hold; a command reaches only its guild's team |
   | 4g ✔ | Guild War (`guild-battles.md` §2–§7, D165): squads, ranked queue, rating, challenges, closed rooms, the match lifecycle, guild boards. Part 1 ✔: the closed room in the game-server, the result through ranking (`game-modes.md` §9, D174). Part 2 ✔: squads, the matcher, challenges, the guild match in the lobby, rewards, boards, back into the room (`lobby.md` §11, D175) | guild matches, void a match | the rating changes once per match; a guild never meets itself; a match without a result is `VOID` 10 min after its deadline; a starter who drops gets back into the same room |
   | 4h ✔ | Tag, Maze, Guild Clash (D166). Part 1 ✔: Tag (`game-modes.md` §10, D176). Part 2 ✔: Maze (§11, D177). Part 3 ✔: the Guild Clash room (§12, D178). Part 4 ✔: the clash queue, the places through ranking, the rewards by place (`lobby.md` §11, `guild-battles.md` §6, D179) | their switches; the clash in the guild matches and squads | the rules of D166, with the same tests as 4d–4g |

   **Targets of Phase 4** (D158), in addition to those of Phases 2 and 3:

   | Measure | Target |
   |---|---|
   | Rewards and quests | each claim pays once, also with two requests at the same time; progress within 2 s of the life's end |
   | News | `GET /news` from the cache: p99 ≤ 10 ms in the service; a published item shows within 60 s |
   | Match modes | no match result lost or twice; the end of a match within one tick (50 ms) of its rule |
   | Treasury | never below 0; payouts = debits, checked by the nightly guild check |
   | Load test | the targets of D119 with a mix of the open modes (FFA, 2 Teams, 4 Teams, Domination) |

5. **Guild contests** (designed 2026-12-23, D180–D186, changed after the review of the design; done 2026-12-23): six steps,
   each with its tests and admin part. They need real guilds and tuned guild wars first, so contests open only when the owner
   switches them on (`contest.enabled` 0 at the start).

   | Step | What | Admin part | Done when |
   |---|---|---|---|
   | 5a ✔ | system news and contest reward boxes (`liveops.md` §3–§4, D181): the events `SystemNewsRequested` and `ContestRewardIssued` into player-service | system posts in the news list; contest boxes of a player | one post and one box per key, also when an event comes twice; what can't be shown or given is refused |
   | 5b ✔ | seasons in the guild data (`guild-battles.md` §5.1, D182): the calendar in `tanio-common` and the lobby's `season.first-day`, season points and their board, the season rating, the effective rating halfway back, tiers | `season.first-day` of both services in one form | season points in the week and season rows; a rating moves halfway once per season passed, also for a guild that played no war for seasons |
   | 5c ✔ | rule sets and challenges at a time (§2, §4, D183): `DOMINATION` in Guild War rooms (game-server, protocol), `EQUAL` stats in every ticket of such a match, `startsAt`, `agree`, the window to play | the rule set and stat policy in the guild match details | a Domination war ends by its rules; every equal ticket (also back in) has no bonus, all classes and no items; a challenge at a time plays only in its window |
   | 5d ✔ | the contest engine and the season contest (§5, §5.1, D184): `ContestJob`, `CLOSING`, prize rows, pay, boxes, news; the season's close; the players' `GET /social/contests[/{id}]` | contests list and details, prizes of the running season, standings | each prize once, also after a crash between the steps of the close; the order from the season's ratings also when the close runs late |
   | 5e ✔ | points events (§5.2, D185): rules, counting from `ResultRecorded`, the best members, the standings, the close | create, change, publish, cancel, standings | a result counts within 2 s, once; a player's points stay with one guild; two results at once lose nothing |
   | 5f ✔ | tournaments (§5.3, D186), part 1: make, registration with rosters, check-in, places, seeds and the bracket; part 2: the tournament squads, the starts, no-shows, results, draws, the best-of-3 final, the end with places and prizes | entries, rosters, bracket, decide or replay a slot, cancel | a tournament of 16 runs to its end by itself; a lobby restart in the middle loses no slot; no prize twice |

   **Targets of Phase 5** (D180), in addition to those of Phases 2–4:

   | Measure | Target |
   |---|---|
   | Contest steps | each step once: a crash or a restart at any point pays no prize twice, sends no box or news twice |
   | Prizes | the treasury income of the reason `CONTEST` equals the paid prize rows (the nightly guild check) |
   | Season close | 10,000 placed guilds paid within 10 min, 200 per run, without holding up the other contests |
   | Points events | a result counts within 2 s of its arrival; the standings p99 ≤ 50 ms |
   | Tournaments | a match starts within 2 s after both squads are full and ready in its time (the squad tick); 16 matches of one round at once |

6. **Launch readiness** (designed 2026-12-25, D187, R36; done 2026-12-25, D188–D193): three steps, each with its tests and
   admin part. No new game feature: the last part of the Phase 5 design, a review of everything built, and what the launch needs.

   | Step | What | Admin part | Done when |
   |---|---|---|---|
   | 6a ✔ | the room reserve for tournaments (`guild-battles.md` §5.3, D188): the engine counts the rooms the tournaments need in the next 10 min, and the room choice of the other modes keeps that many free | the reserve and the free rooms in `GET /admin/lobby/online`; `contest.room-reserve-minutes` (0 = off) | a round of 16 games finds its 16 rooms on nodes that the other modes had filled; the other modes use the rooms that have seats. Done 2026-12-25 (D188) |
   | 6b ✔ | a review of the whole system (D187, as built D189–D191 and D193): independent reviews by area (identity and player, ranking and game-server, the lobby's play, live and guild modules, the contests and the admin page, operations and nginx), each finding checked, then fixed or answered | what the reviews find missing | every confirmed bug is fixed with a test; the answered findings are in `decisions.md` |
   | 6c ✔ | the data kept and cleaned, the launch checklist (D187, as built D192): every table that grows has its keep time and a job that deletes in batches; the owner's steps for the launch in order in `operations.md` | the last result of every job in `GET /admin/<service>/status` (`guild-purge` in the lobby) | no table grows without a limit; the checklist names every setting, change file and switch of Phases 1–6 |

   **Targets of Phase 6** (D187), in addition to those of Phases 2–5:

   | Measure | Target |
   |---|---|
   | Room reserve | the games of a tournament round start in their minute although the other modes filled every node before; a lobby restart or a stopped engine lets the reserve end within 2 min |
   | Review | no confirmed bug left open |
   | Data | every growing table has a keep time and a cleanup of at most 1,000 rows per statement |

7. **The C# client library** (built 2026-12-25, D195–D197, R39–R42): one library for the Unity 2019 client, for every REST
   call, the lobby socket and the game socket (`csharp-client.md`). Steps:

   | Step | What | Done when |
   |---|---|---|
   | 7a ✔ | the design (D195); the .NET SDK in `tools/dotnet` | the design is recorded |
   | 7b ✔ | JSON; the REST client; `nullable` in the services' OpenAPI and its export test; the generator; all calls | the REST tests and the live REST test pass |
   | 7c ✔ | the game protocol: all messages, the packet reader and writer | every protocol vector passes |
   | 7d ✔ | the game connection and the step clock | the live test plays a tank through nginx |
   | 7e ✔ | the lobby socket | the live lobby test passes |
   | 7f ✔ | the Unity files, the pack, the example; a last review | the Unity files compile against stubs; the docs are complete |

Client work (separate team, from Phase 1): new HTTP + WS layers, server-driven gameplay, lobby UI.
The OpenAPI spec (springdoc) and the realtime protocol spec are the contracts.
