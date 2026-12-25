# Services and Domains (DDD)

Status: **v4.2** (2026-12-25, R43: checked against the code of Phases 1–7; earlier: the events of the treasury and of the guild
copies, D172, D173; guild matches in `MatchRecorded`, D174; the places of a Guild Clash in it, D179). Implements D23, D91, D95,
D111, D112 and D120: domain-driven, separately buildable and deployable projects, **without** a complex microservice setup.
There's no message broker, no service mesh and no container platform: five Spring Boot / Netty processes, one MySQL server, and
nginx.

## 1. Bounded contexts → deployable services

| Bounded context | What it owns | Service | DB schema |
|---|---|---|---|
| **Identity & Access** | credentials (username + password), JWT issuing, refresh sessions, login history, account status (active/banned/deleted) | `identity-service` | `tanio_identity` |
| **Player Profile** | nickname, avatar, cannon shape, birthday (month/day), profile card | `player-service` | `tanio_player` |
| **Progression** | player exp/level/grade, feature points, cannon feature levels, tank-class unlocks (`progression.md`) | `player-service` | `tanio_player` |
| **Economy** | wallet (blue + red gems) and ledger, payment orders, item catalog, shop, inventory, loadout, VIP (`economy-and-shop.md`) | `player-service` | `tanio_player` |
| **LiveOps** | quests (daily/overall), reward boxes (daily login, birthday, holiday, compensation), news (`liveops.md`) | `player-service` | `tanio_player` |
| **Social & Presence** | online/offline/in-room status, presence sessions, friends, blocks, temporary parties, quick chat + emoticons, notifications | `lobby-service` | `tanio_social` |
| **Guild** | guilds, roles, join requests/invites, guild level/stats, treasury and payouts, leader broadcasts (`guild.md`); guild matches, guild rating, contests (`guild-battles.md`) | `lobby-service` | `tanio_social` |
| **Matchmaking** | queues per game mode, party placement, room reservation, join tickets | `lobby-service` | (memory only) |
| **Arena (gameplay)** | rooms, game modes, authoritative simulation | `game-server` (N instances) | none (memory only) |
| **Competition** | match/life results, player stats, leaderboards (daily/weekly/season/all-time) | `ranking-service` | `tanio_ranking` |

Why Profile, Progression and Economy share one service: their main use cases change all three
**in one transaction**. For example, "upgrade cannon feature" checks the player's level, debits
gems, and raises the feature level. Splitting them would need sagas and compensation logic for no
real benefit. Inside `player-service` they remain separate modules with their own packages and
tables, so one of them can be split out later if needed. LiveOps sits here for the same reason:
claiming a quest or reward box credits the wallet, exp and inventory in one transaction.

Why Guild lives in lobby-service: it's social (members, invites, broadcasts) and needs the lobby's
live connections to push updates. Its treasury is separate from player wallets: payouts reach the
wallets through an event (`guild.md` §3). The `guild` module has its own packages and tables, so it
can become its own service later without changes to other services.

Why Matchmaking lives in the lobby: matchmaking needs the lobby's live state (who's online, who's
in which party, who's ready), and it pushes "match found" over the lobby WebSocket.

## 2. Communication

```
                      ┌──────────── nginx (public :80 / :443) ─────────────┐
 client ── HTTPS/HTTP ┤ /api/v1/auth/**, /api/v1/config → identity-service   │
                      │ /api/v1/me/**, /players/**, /shop/**, /progression/**,
                      │ /payments/**, /news         → player-service
                      │ /api/v1/social/** (incl. guild), /api/v1/play → lobby-service (REST)
                      │ /api/v1/admin/<service>/** → that service (nginx IP allow-list)
                      │ /admin/ (the web admin page, plain files) → nginx itself (IP allow-list)
                      │ /api/v1/leaderboards/**, /me/matches, /me/match-results, /me/stats,
                      │ /players/{id}/stats        → ranking-service
 client ── WS ────────┤ /ws/lobby                  → lobby-service (JSON)    │
 client ── WS ────────┤ /ws/game/{node}            → game-server {node} (binary)
                      └─ /internal/** and /actuator/** are blocked publicly ─┘

 service ↔ service (private, localhost or LAN):
   sync  : internal REST  /internal/**  with the header X-Internal-Token (tanio.internal-token, one secret for all services)
   async : domain events through a transactional OUTBOX in the publisher's DB
           → an outbox relay POSTs them to subscribers' /internal/events
           → subscribers deduplicate by eventId (INBOX table) → at-least-once, idempotent
```

### Synchronous calls (few, all with timeouts and retries where idempotent)

| Caller → callee | Call | Why it must be synchronous |
|---|---|---|
| lobby → player | `GET /internal/players/{id}/battle-profile` | build the join ticket: name, level, bonus per stat (features + VIP, capped), unlocked classes, look, equipment of the slots with the owned counts (`lobby.md` §4.2) |
| lobby → player | `POST /internal/players/{id}/guild-fee` (once per guild id, step 3e) | guild creation fee and the blocked words: the answer decides whether the guild is created (`guild.md` §7.1) |
| lobby → game-server | `POST /internal/reservations` | hold seats in a room of a mode (a new room if needed), or a closed room for a guild match; the game-server picks the team (`game-modes.md` §6), `withAccount` for joining a friend |
| lobby → game-server | `GET /internal/status` (every second) · `PUT /internal/switches` (when changed) | rooms, seats and load per node · mode and bot switches (D116) |
| lobby → game-server | `GET /internal/sessions` (every second, D131) · `POST /internal/kick` | "who plays where" · admin kick, ban |
| game-server → ranking | `POST /internal/results` (every second from the spool file; idempotent by lifeId) | hand over results (`realtime-and-rooms.md` §9) |

### Asynchronous domain events (outbox)

| Event | Publisher | Subscribers → reaction |
|---|---|---|
| `AccountRegistered` | identity | player: create the player (if the first request hasn't done it yet); the new player sends its first `ProfileChanged` |
| `AccountStatusChanged` (banned/deleted) | identity | lobby: kick from the game, disconnect, hide · player: block changes, then `ProfileChanged` with the new status (ranking gets the ban this way, `ranking.md` §6). Deleted: the leader role moves on, friends and nickname are removed |
| `ProfileChanged` (nickname, tag, avatar, level, VIP, status, `profileVersion`, `guildId` from 4f) | player | ranking, lobby (3a): update the copy of the card. Sent whenever `profile_version` rises (`ranking.md` §6) |
| `ResultRecorded` (per life/match: score, earned exp, kills, bot kills, shapes, gems, active seconds, mode, end reason, equipment used, guildId, qualified, won, friendly). Event id = lifeId | ranking | player: equipment out of the inventory, exp (→ level, grade, gem gift), blue gems for the arena gems (`ranking.md` §7); quest progress, not for a `friendly` life (D160, D174) · lobby/guild (only lives with a guild): guild exp (3e), the points of running points events (5e, D185) |
| `MatchRecorded` (per counted match and per guild match: matchId, mode, end, end reason, winner, participants with team, guild, won, qualified, kills, seconds; `guildMatchId` from 4g, D174; in a Guild Clash the side's `place` and `teamScore` from 4h, D179). Event id = matchId | ranking | lobby/guild: guild stats, treasury income of the team modes (4f; a guild match pays by its own rules: the guild match, rating, points, 4g; a clash by place, 4h; a tournament game by its guild match, 5f, D186) |
| `PlayerLeveledUp` (level, grade) | player | lobby: notify friends (optional) |
| `GuildChanged` (name, tag, level, version) | lobby | ranking: tags on the boards · player: profile card (step 4f, D173) |
| `GuildMembershipChanged` (guild id or null, version) | lobby | player: `player.guild_id`, sent on to ranking in `ProfileChanged` (step 4f, D173) |
| `GuildPayoutIssued` (payoutId, guildId, blue, phraseId). Aggregate = the account | lobby | player: credit blue gems (`GUILD_PAYOUT`, once per payout id) |
| `ContestRewardIssued` (contestId, reward, expiresAt; the account is the aggregate; 5a, D181) | lobby | player: create a reward box (source `CONTEST`, once per player and contest) |
| `SystemNewsRequested` (sourceKey, category, title, body, pinned, publishAt?, expireAt?, ends?; the aggregate is minus the id of what it tells about, a contest; 5a, D181, D185) | lobby (later any service) | player: a `SYSTEM` news post, once per `sourceKey`; the posts of the `ends` keys end now |

Events are JSON: `{eventId (UUID), type, aggregateId, occurredAt, payload}`. The relay
retries with backoff and keeps the order per aggregate. A consumer handles an event and records
its eventId in the **same** transaction. Details (one row per receiver, lists, refused events): `database.md` §6.

**In the code**: `AccountRegistered` and `AccountStatusChanged` from identity to player, `AccountStatusChanged` to lobby (step 2d),
`ProfileChanged` from player to ranking and `ResultRecorded` from ranking to player (step 2e). Phase 3 adds
`ProfileChanged` to lobby (3a), the equipment used in `ResultRecorded` (3d), `ResultRecorded` to lobby with the guild id (3e)
(D136). Phase 4 adds `MatchRecorded` from ranking to lobby and `GuildPayoutIssued` from lobby to player with the treasury (4f, D172),
`GuildChanged` to player and ranking, `GuildMembershipChanged` to player and `guildId` in `ProfileChanged` (4f, D173).
Phase 5 adds `ContestRewardIssued` and `SystemNewsRequested` from lobby to player (5a, D181) and the points events from
`ResultRecorded` (5e, D185). `PlayerLeveledUp` isn't built yet. There is no `GuildRatingChanged`: the lobby serves the guild
boards from its own tables (D165).
An event class only gets new fields, never other meanings, because during a release old and new versions run together (D95).

## 3. Project layout (one main project, separate services, D83)

```
backend/
  pom.xml             main project: list of all projects, versions, Java 8 rules. Import this one in Eclipse
  tanio-game/         plain Java, no Spring (D112): game data (resources/gamedata), realtime protocol, join ticket, the format
                      of a life result. Used by game-server, loadtest and the services that need one of these parts
  tanio-common/       shared code of the web services, no business rules: errors, login check, settings, database helpers,
                      events (outbox/inbox)
  tanio-test/         tools for the automatic tests of all services. Never in a release
  identity-service/   Spring Boot app, port 8110      db/schema.sql, db/seed.sql  → tanio_identity
  player-service/     Spring Boot app, port 8120      db/…                        → tanio_player
  ranking-service/    Spring Boot app, port 8130      db/…                        → tanio_ranking
  lobby-service/      Spring Boot app, port 8140      db/…                        → tanio_social
  game-server/        Phase 2: Spring Boot without web (settings, logs) + Netty (WebSocket and /internal), ports 9101, 9102.
                      Uses tanio-game, not tanio-common: no Tomcat, no Spring Security
  loadtest/           Phase 2: 2,000 test players over the real protocol, not deployed (`load-test.md`)
  eclipse/            run configurations for Eclipse (`windows-eclipse.md`)
  local/   (not in git)  settings and keys of this computer
  dist/    (not in git)  the fat JARs of the last build
```

- **One build, separate services.** All projects have the same version and are built together in a few seconds. Each service
  still has its own JAR, its own database and its own start and stop, so services can be deployed and scaled one by one. One
  service alone: `env/build-all.sh -pl player-service -am`.
- Why not completely independent Maven projects (the first plan): a service alone didn't build until its libraries were
  installed, and Eclipse needed an extra step after every change of a library.
- `tanio-common` has no database dependency of its own. A service with a database adds `spring-boot-starter-data-jpa`.
- Services never share database tables. A service reads another context's data only through its
  API or events.
- Code that only developers need (`DevTool`: setup, database reset) lies in `tanio-common/src/test`, so it's never in a release.

### Package structure inside a service (the same in every service)

Explained with examples from the code: `code-guide.md`.

```
io.tanio.player
  PlayerServiceApplication
  events/       (handlers for events of other services)
  admin/        (admin endpoints)
  me/                            ← one module
    api/                         REST controllers + request/response DTOs (+ validation)
    application/                 use-case services, transactions (`code-guide.md` §7)
    domain/                      JPA entities (aggregates), value objects, domain events, repository interfaces
    infra/                       clients to other services, mappers, adapters
  liveops/      (quests, reward boxes, news; same layers in every module)
  payment/      (orders, messages of the payment API; infra: the test payment)
  shop/         (offers, purchases, inventory, loadout, giving rewards)
  progression/  (exp, level, features, tank classes)
  wallet/       (gems, history, vip)
  profile/      (the player row)
  config/                        Spring config, security, properties classes
```

A layer or module is created when it has its first class, so there are no empty packages. `identity-service` has two modules,
`admin` and `account`.

Rules:
- `api` → `application` → `domain`. `infra` implements interfaces that `application` defines.
- A module calls another module only through that module's `application` service, never through
  its repositories or entities. In `player-service` it may only call modules below it in a fixed order (D91). The build checks it.
- Entities never leave the service: controllers return DTOs or the read-only objects of the services.
- Business rules live in domain objects and application services, not in controllers or SQL.
- Parameter names are always written out: `@PathVariable("id")`, `@Param("id")`. Eclipse can compile without parameter names, and
  then the short form fails only there.

## 4. Scaling and availability per service

| Service | State | Scaling | At 2,000 CCU |
|---|---|---|---|
| identity | stateless | N instances behind an nginx upstream | 2 instances (for zero-downtime restarts) |
| player | stateless | N instances | 2 |
| ranking | stateless (leaderboard cache per instance, 30 s) | N instances | 2 |
| lobby | **stateful** (connections, presence, parties, queues); guild REST is stateless | 1 instance handles 2,000 sockets easily. Later: shard by accountId plus a presence directory | 1 (restart → clients auto-reconnect, parties rebuilt by the client) |
| game-server | **stateful** (rooms) | N instances, selected by lobby matchmaking | 2 × 72 rooms |
| MySQL | | one server, one schema per context, so contexts can move to separate servers later without code changes | 1 (+ backups) |

## 5. Technology per project (Java 8)

| Concern | Choice |
|---|---|
| App framework | Spring Boot 2.7.18 (the last Java 8 line) |
| REST | Spring MVC, Bean Validation, springdoc-openapi 1.x (Swagger UI for the client team) |
| Persistence | Spring Data JPA (Hibernate 5.6) + `JdbcTemplate` for bulk or leaderboard queries; HikariCP; MySQL Connector/J 8.0.33 |
| Schema | plain SQL files per service, edited by hand (`database.md`); Hibernate `ddl-auto=validate` |
| Security | Spring Security 5.7: JWT resource server (RS256 public key) in every service; identity signs with the private key (Nimbus JOSE); BCrypt for passwords |
| Lobby WebSocket | Spring WebSocket (raw, JSON frames) |
| Game realtime | Netty 4.1.115 (WebSocket, binary; `/internal` on the same port), Spring Boot core only for settings and logs |
| Boilerplate | Lombok |
| Cache | no cache library: `Cached` of `tanio-common` for rule tables (60 s) and plain maps with a time, for example the boards of ranking (30 s). Caffeine 2.9 is only in the offline repository |
| Tests | JUnit 5, AssertJ, fakes written by hand (no Mockito in the code); integration tests against the dev MySQL (no Docker) |
