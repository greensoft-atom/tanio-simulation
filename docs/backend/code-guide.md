# Code Guide: Structure, Layers and Patterns

Status: **v2.13** (2026-12-25, R23–R33, R43). It describes the code in `backend/`, built in Phases 1–7. What isn't written yet
is marked **planned**. Why the services are cut like this: `services.md`. How to run everything in Eclipse: `windows-eclipse.md`.

**In one sentence**: a few separate services, each with its own database; inside a service there are modules by topic; inside a
module there are three or four simple layers.

## 1. The whole system

```
 Unity client ──► nginx ──┬─► identity-service ─► tanio_identity    accounts, login, tokens          built
                          ├─► player-service   ─► tanio_player      profile, levels, gems, shop      built
                          ├─► ranking-service  ─► tanio_ranking     results, stats, leaderboards     built
                          ├─► lobby-service    ─► tanio_social      friends, guilds, matchmaking     built
                          └─► game-server ×N      (no database)     rooms, movement, bullets, hits   built

 tanio-common = a library inside every service. It isn't a service and has no business rules.
```

- A service never reads the tables of another service. It asks over HTTP or receives an event (`services.md` §2).
- `identity-service` signs the access token with a private key. All others check it with the public key, without a call.

There are **two kinds of services**, and they are built differently:

| | Web services (identity, player, ranking, lobby) | game-server |
|---|---|---|
| Work | short requests: read, check, write, answer | a loop that runs 20 times per second |
| State | in MySQL | in memory |
| Many users at once | many threads, one short transaction per request, row locks | one thread per room, no locks |
| Structure | layers (§2) | systems in a fixed order (§8) |

## 2. The layers of a web service

```
 HTTP request
     │
     ▼
 ┌─ api ───────────┐   Controller, Request, Response      knows HTTP and JSON, has no rules
 └───────┬─────────┘
         ▼
 ┌─ application ───┐   Service                            one method = one thing a player can do;
 └───────┬─────────┘                                      loads, checks, saves, opens the transaction
         ▼
 ┌─ domain ────────┐   Entity, value object, Repository   the game rules and the data
 └───────┬─────────┘
         ▼
       MySQL

 infra                adapters for everything outside MySQL: the payment API, the clients of other services
 config                Spring settings and beans of the service
```

| Layer | Contains | May use | Must not |
|---|---|---|---|
| `api` | `…Controller`, `…Request`, sometimes `…Response` | application, domain (only simple values) | contain rules, use a repository, return an entity |
| `application` | `…Service` and helpers, result objects | domain, other modules' services | know HTTP requests or JSON |
| `domain` | entities, enums, value objects, repositories | only domain | know controllers, services or HTTP |
| `infra` | adapters: a class that implements an interface (a "port") of `application` and talks to the outside | application, domain | contain rules |

The one exception: a service may throw `ApiException` with an HTTP status. One extra translation step would only add code.

**The domain isn't "pure"**: entities have JPA annotations, and repositories are Spring Data interfaces. A strict separation would
need a second class and a mapper for every table. That's not worth it here.

## 3. Modules inside a service

A module is a package for one topic. It owns its tables: no other module reads or writes them. In `player-service` the modules have a
fixed order, and **a module may only call modules below it** (D91). So there can never be a circle.

| Module, top first | Topic | Tables | State |
|---|---|---|---|
| `events` | handles events of other services: account created, banned, a life finished (`ResultRecorded`), guild copies and payouts, contest boxes, system news | | **exists** |
| `admin` | everything an admin can do (`administration.md`) | | **exists** |
| `me` | answers that need several modules: own profile, public card. Creates a new player | | **exists** |
| `liveops` | login calendar, quests, reward boxes, news | `player_login_calendar`, `daily_login_rule`, `quest_def`, `player_quest`, `reward_campaign`, `reward_box`, `news` | **exists** |
| `payment` | orders for real money, the messages of the payment API | `payment_product`, `payment_order`, `payment_event` | **exists** |
| `shop` | offers, purchases, inventory, loadout; giving rewards (`RewardService`); equipment used in battle (`BattleUses`) | `loadout`, `item_def`, `shop_offer`, `purchase`, `inventory`, `inventory_tx` | **exists** |
| `progression` | cannon features, exp and level-up, tank classes, daily limits | `player_level_rule`, `player_feature`, `player_tank_class`, `feature_rule`, `player_daily` | **exists** |
| `wallet` | gems, history, converting, VIP | `wallet`, `wallet_tx`, `vip_rule` | **exists** |
| `profile` | the player row (name, level, status), the lock; nickname and birthday | `player`, `blocked_word`, `guild_card` | **exists** |

`events`, `admin` and `me` only combine: they call the services of the modules below and contain no game rules.

**What one module may use of another**: its `…Service` classes and the read-only objects they return (`WalletInfo`, `WalletEntry`,
`CannonInfo`), never a repository or an entity. There's one exception, the entity `Player`: every change of a player starts with
locking this row, so everybody needs it. Some simple enums are also shared, for example `Currency`, `WalletReason`, `UnlockSource`
and `OrderStatus`. The whole list (11, also enums of `liveops` and of the lobby's `guild`) is `SHARED_WORDS` in `CodeRules`.

**Account id or `Player`?** A service often has the same read twice, and the parameter says who calls it:

| Parameter | For | If the player doesn't exist |
|---|---|---|
| `Long accountId` | controllers | 404 `PLAYER_NOT_FOUND`, everywhere the same |
| `Player player` | other modules that have the row already | can't happen, and no second SELECT |
| `Player player` in a method that **changes** something | other modules. The player must be locked | `ProfileService.checkLocked` stops the mistake with an exception, before anything is written |

- Because all modules are in one service and one database, one transaction can change all of them. Example: buying an upgrade
  changes gems and the feature level together.
- `identity-service` is small and has two modules: `admin` above `account`.
- `lobby-service` has eight, top first: `events` (a ban kicks the player and closes its socket; `ProfileChanged`; guild exp and
  points events from `ResultRecorded`; treasury income and guild match results from `MatchRecorded`), `admin` (players online,
  rooms, kick, sockets, notices, friendships, guilds, contests), `contest` (step 5d: the contest engine; it reads the guilds
  through `GuildsForContests` and pays through `GuildTreasury`), `live` (step 3a: the socket `/ws/lobby`, presence, the pushes),
  `play` (`/play`: room choice, ticket; the battle profile from player-service over HTTP), `guild` (step 3e: guilds, members,
  requests, invites, guild exp), `social` (step 3a: player cards, friends, requests, blocks, search) and `game` (the
  game-servers: polling, who plays where, `ccu_history`). Calls to other servers are interfaces in `application` (`NodeApi`,
  `BattleProfiles`, `GuildFees`) with the HTTP code in `infra`, so the tests use fakes; only `LobbySocketTest` (the socket) and
  the tests of the HTTP code (`StubHttp`, a small web server) open a port.
- A module that must not know a higher one tells it through a Spring event: `social` publishes `FriendNews`, `guild` publishes
  `GuildNews`, and `live` pushes them with `@TransactionalEventListener` after the commit, so nothing is pushed for a change that
  was rolled back. `GuildDirectory` (the members in memory) listens first (`@Order`), so a push already sees the new members.
- `ranking-service` (step 2e) has five: `events` (`ProfileChanged`, `GuildChanged`), `admin` (lives of a player, clear boards),
  `results` (`POST /internal/results`, own lives), `stats` (sums per mode) and `boards` (leaderboards, the copy of the public
  card). Its writes are single `INSERT … ON DUPLICATE KEY UPDATE` rows, so no row is locked first (`ranking.md` §3).
- The test `CodeRulesTest` checks the order and the layers in every build. If somebody breaks a rule, the build stops and says:
  `WalletService.java: io.tanio.player.shop.application.LoadoutService: the module wallet may only use modules below it`.

## 4. Three requests, step by step

**A. `GET /api/v1/me`** (own profile)

```
 RequestIdFilter          gives the request an id for logs and error answers            tanio-common
 ApiSecurityConfig        checks the access token; missing or wrong → 401               tanio-common
 MeController.me          gets the account id from the token (@CurrentAccount)          me/api
 MeService                collects the answer from the modules                          me/application
   ├ PlayerCreator        only the first time: creates player, 2 wallets, loadout and
   │                      calendar in ONE transaction
   ├ ProfileService       the player row: name, level                                   profile
   ├ ProgressionService   grade, free points, cannon level: calculated, never stored    progression
   │   └ LevelTable       plain Java, easy to test
   ├ WalletService        gems                                                          wallet
   └ LoadoutService       equipped items                                                shop
 MyProfile                the finished answer, read-only                                me/application
```

**B. `POST /api/v1/auth/login`**

```
 AuthController.login     checks the format of the input (@Valid)                       api
 AuthService.login        too many wrong logins from this IP? → 429                     application
                          compares the password (slow on purpose, so OUTSIDE the
                          transaction: no database connection is blocked)
   └ LoginRecorder        ONE transaction: lock the account row, decide, write the
                          login history and the session
       └ Account          the rule "10 wrong passwords → locked for 15 minutes"         domain
   └ AccessTokens         creates the signed token
```

**C. A ban** (one change, two services)

```
 AdminAccountController   POST /api/v1/admin/identity/accounts/{id}/ban                 identity: admin/api
 AdminAccountService      ONE transaction: account and sessions, admin history,
   └ AccountEvents        event into the table outbox                                   identity: account/application
 ────────────────────────────────────────────────────────────────── the admin has the answer; at most 0.5 s later:
 OutboxRelay              sends the event to /internal/events of player-service         tanio-common
 EventInbox               ONE transaction: event known already? → skip                  tanio-common
   └ AccountStatusChangedHandler   sets player.status                                   player: events
 later: any change        ProfileService.lockActive sees the status → 403               player: profile
```

## 5. Patterns

### 5.1 In the code today

| Pattern | Where | Why |
|---|---|---|
| **Layered architecture** | `api` → `application` → `domain` | everybody knows where to look |
| **Domain-driven design, light** | services and modules by topic; `Account.loginFailed()` holds the rule, not the service | rules are in one place and can be tested without a database |
| **Dependency injection by constructor** | `@RequiredArgsConstructor` + `private final` | no hidden dependencies, no `@Autowired` fields |
| **Repository** | `AccountRepository`, `WalletRepository` … | Spring Data writes the simple SQL |
| **Service layer** | `AuthService`, `MeService` | one method per use case |
| **Modules in a fixed order** | §3, checked by `CodeRulesTest` | no circles; a module can be understood, tested and later split off alone |
| **DTO** (own classes for JSON) | `LoginRequest`, `MyProfile` | the database can change without breaking the client |
| **Static factory method** | `Player.create(…)`, `Account.register(…)`, `Wallet.empty(…)` | a new object is always complete; there are no public setters |
| **Immutable value object** | `LevelTable`, `FeatureTable`, `Catalog`, `Reward`, `ClientInfo`; `WalletInfo`, `CannonInfo` between modules | safe between threads; nobody can change data of another module by mistake |
| **Cache with a time limit** | `Cached` (60 s), used by `Settings`, `LevelTableCache`, `FeatureTableCache`, `VipTableCache`, `CatalogCache` | rules are read from memory; a change in the table works without a restart. If the rows are broken, the service doesn't start; later the old ones stay active and the log gets an ERROR |
| **Row lock** (pessimistic lock) | `AccountRepository.lockById`, `ProfileService.lockActive` | two requests of the same account run one after the other |
| **"The database decides"** (unique key, then handle the error) | `AuthService.register`, `PlayerCreator` | correct also when two requests arrive in the same millisecond |
| **Filter and central error handler** | `RequestIdFilter`, `ApiExceptionHandler` | controllers have no `try/catch`; every error has the same format |
| **Stateless login (JWT)** | `ApiSecurityConfig`, `AccessTokens` | any instance can answer any request |
| **Injected clock** | `Clock` instead of `Instant.now()` | tests can set the time |
| **Rotating refresh token** | `AuthSession.refresh`, `SessionService` | every token works once, so a stolen one is noticed |
| **Job lock** (table `job_lock`) | `JobRunner`, used by `BanExpiryJob` | a timed job runs on one instance only, and its result is on the status page |
| **Audit log** | `AdminAudit`, `AdminCall` | no admin change without a reason and a history row, in one transaction |
| **Outbox and inbox** (tables `outbox`, `processed_event`) | `Outbox`, `OutboxRelay`, `EventInbox` | events between services: none is lost, none counts twice, and the order per account is kept |
| **Idempotency key** (table `idempotent_request`) | `IdempotentRequests`, used in the controllers | the phone sends "upgrade" twice after a bad connection, but the player pays once |
| **Ledger** (history of a balance) | `Wallet.change` always returns the `WalletTx` row | every gem can be explained; the same thing can't be booked twice |
| **Repeat after a deadlock** | `Transactions` | the player doesn't see an error that a second try solves |
| **Ports and adapters**: interface + implementations | only where a part is really exchanged: `PaymentGateway` in `payment/application`, `StubPaymentGateway` and `NoPaymentGateway` in `payment/infra`. The real provider will be a third class | the payment code doesn't change when the provider does; the tests use their own `TestPaymentGateway` |
| **One writer of a status** | only `PaymentRecorder` changes the status of an order, whoever brings the news (callback, confirm, job, admin) | one place for "may this order still be paid?"; parallel news are booked once |
| **Read-only checks** | `NightlyCheck` beans, run by `NightlyChecks` | numbers that must match are compared every night; a person decides what to repair |

### 5.2 Planned

Nothing at the moment. The game loop, the spatial grid and one thread per room, planned here before Phase 2, are built in the
game-server (§8).

### 5.3 Not used on purpose

| Pattern | Why not |
|---|---|
| Interface + `…Impl` for every service | there's only one implementation, so it's only an extra file |
| `@OneToMany` / `@ManyToOne` between entities | they cause hidden queries. We store ids and write the query we need |
| CQRS, event sourcing | too much for this game. Normal tables plus history tables are enough |
| Kafka, service discovery, API gateway, Kubernetes | nginx, HTTP and MySQL do the job for 2,000 players and are easy to operate |
| Generic base service or base controller | hides what a class does |
| Flyway / Liquibase | the owner changes the schema by hand (D21) |

## 6. Where does my code go?

| I want to … | Place |
|---|---|
| add a URL | `api`: controller method + request/response class |
| add a URL for admins | module `admin`, `administration.md` |
| add a new module | package + its place in the list `MODULES` in `CodeRules` |
| check that a field isn't empty or too long | annotation in the `…Request` class |
| check a rule about **one** thing ("enough gems in this wallet?", "which grade has level 12?") | method of the entity or value object in `domain` |
| check the conditions of an action that needs **several** things (level, price, limit) | an `if` with its own error code in the `application` service |
| do several steps together | method in the `application` service, in one transaction: which kind, see §7 |
| change gems | `WalletService.spend` (the player buys, gives VIP points) or `WalletService.change` (everything else), never the table |
| give a player something (items, exp, gems, a tank class together) | a `Reward` and `RewardService.give(…)` in the module `shop`. It knows what happens with an exp box or a package |
| give only exp | `LevelService.addExp`: it also does the level-ups and their gifts |
| tell another service that something happened | class in `io.tanio.common.events` + `outbox.publish(…)` in the same transaction |
| react to an event of another service | module `events`: a class with `EventHandler<…>` |
| let a request that costs something be repeated | `IdempotentRequests.once(…)` in the controller |
| delete old rows of a table | a rule in `tanio.purge.rules` in the YAML file, and an index on the time column |
| read or write a table | repository in `domain` |
| refuse a request | `throw new ApiException(status, "CODE", "text")` |
| change a number of the game | table `setting` or a rule table, not Java. In Java: `settings.number("…")` in the constructor |
| change a number of a battle | a file in `tanio-game/src/main/resources/gamedata` and `version.json` + 1 (`game-data.md` §2) |
| return a long list | `PageQuery` as parameter in the controller, `page.answer(…)` in the service |
| call another service or a payment provider | an interface in `application` (what we need), the class that does it in `infra`. Call it outside the transaction (§7) |
| compare numbers every night that must match | a bean that implements `NightlyCheck`, in the module of the tables. It only reports |
| share technical code between services | `tanio-common`, never game rules |

**Names**: `…Controller`, `…Request`, `…Response`, `…Service`, `…Repository`. `…Info` = read-only object for other modules. Entities
have the name of the thing (`Wallet`).

**Is an extra `…Response` class needed?** Only if the answer differs from the object that the service returns (`WalletResponse`).
Otherwise the controller returns that object directly (`CannonInfo`, `MyProfile`, `LoginTokens`). An entity is never returned.

**Request classes** have `@Getter @Setter`, not `@Data`: `@Data` writes every field into `toString()`, also a password. An object with
a password or token that needs `toString()` names it in `@ToString(exclude = …)`. `SecretsTest` checks the log.

## 7. Example of a feature: upgrade a cannon feature

`POST /api/v1/me/features/{feature}/upgrade` with `{currency, expectedPrice}`. These are all classes of it in the module
`progression`. A new feature looks the same, so this is a good one to copy.

```
 api/           CannonController, UpgradeFeatureRequest
 application/   CannonService, FeatureTableCache; results: CannonInfo, FeatureInfo, UpgradeResult
 domain/        FeatureRule + FeatureRuleRepository (table feature_rule), FeatureTable (all 80 rules, checked when they're loaded),
                PlayerFeature + PlayerFeatureRepository (table player_feature)
```

`CannonService.upgrade`, shortened (every check is an `if` with its own error code):

```java
@Transactional(propagation = Propagation.MANDATORY)                         // runs in the transaction of requests.once(…)
public UpgradeResult upgrade(Long accountId, int feature, Currency currency, long expectedPrice) {
    Player player = profiles.lockActive(accountId);                          // 1 lock the player row: always first. Banned → 403
    PlayerFeature current = …;                                               // 2 read
    int next = current.getLevel() + 1;
    FeatureRule rule = table.rule(feature, next).orElseThrow(…);             // 3 check: highest level?
    if (own.getGrade() < rule.getRequiredGrade()) throw refused(…);          //          grade?
    if (own.getFreeFeaturePoints() < 1) throw refused(…);                    //          point?
    if (price != expectedPrice) throw refused(…);                            //          still the same price?
    wallets.spend(player, currency, price, FEATURE_UPGRADE, feature + ":" + next);  // 4 write: gems, history, VIP points
    current.levelUp();                                                       // 5 write: feature level
    features.save(current);
    return new UpgradeResult(info(player), wallets.info(player), player.getVipLevel());
}
```

The controller puts it into `IdempotentRequests.once(…)`, so a repeated request gets the first answer and costs nothing.

**Lock, read, check, write**: every method that changes something of a player looks like this. If any step fails, MySQL undoes all of
them.

**Which transaction?** There are exactly four cases (D99):

| I write a method that … | What to write | Example |
|---|---|---|
| **starts** a change (called by a controller, a job or the admin) | `transactions.run(() -> { … })`. It runs again after a deadlock | `AdminAccountService.ban`, `AuthService.register` |
| starts a change that a phone may repeat | `requests.once(…)` in the controller. It uses `Transactions` itself | `CannonController` → `CannonService.upgrade` |
| is **a part** of a bigger change | `@Transactional(propagation = Propagation.MANDATORY)`. Without a transaction it throws an exception | `WalletService.change`, `Outbox.publish` |
| only reads | nothing | `WalletService.info` |

A plain `@Transactional` is forbidden: it doesn't say if the method starts a transaction or joins one, and it doesn't repeat after a
deadlock. `CodeRulesTest` finds it. The single exception, a separate transaction inside another one
(`transactions.runSeparately`), is only in `PlayerCreator`, and the reason is written there.

More rules:

1. The lock on the player row comes first (`database.md` §5).
2. No HTTP call and no password check inside a transaction. Example: `PaymentService.order` saves the order, the transaction ends,
   then it asks the payment API for the payment page.
3. An `ApiException` undoes everything. If something must be saved although the request is refused, the transaction returns a result
   and the exception comes after it (`AuthService.login`, `SessionService.refresh`: a stolen token ends the session).
4. After a deadlock the work runs again from the beginning. So change only the database in it, no fields and no lists outside.

## 8. game-server

It has no layers like the web services, because it has other problems: it must be fast and regular.

```
 Netty I/O threads ──► inbox of the room ──► room worker, every 50 ms, for each of its rooms:
 (Session: size,        (a queue of tasks)      1 inbox: joins, commands, lost connections
  limits, decode)                               2–11 Simulation: inputs → weapons → movement → bullets, drones → collisions
                                                     → damage → health → levels → shapes and gems → mode
                                                12 lives: timers, bots join and leave, ended lives → results into the spool queue
                                                13 PacketBuilder: one packet per player with what is new in its view
```

- **One thread owns a room**, so the game code needs no locks. Every public method of `Room` only puts a task into its inbox.
- **One class per system** (`MovementSystem`, `WeaponSystem`, …), always in the same order. They are plain Java: a test builds a
  `World`, gives it inputs and runs ticks (`SimKit`, `RoomKit`).
- **Packages instead of layers**, from top to bottom: `config`, `net`, `api`, `room`, `match`, `lobby`, `result`, `view`, `bot`,
  `sim`, `mode`, `world`. A package uses only packages below it. Netty only in `net`, Spring only in `config` and the main class, no
  `tanio-common`. `CodeRulesTest` checks this (D127).
- **No garbage in the tick**: bullets are arrays per field, contacts a set of `long`s, packets a reused `PacketWriter`.
- Results leave through files (`ResultSpool`) to `ranking-service`; if it's down, they wait.
- **Bots** (`bot`, step 2c) are tanks without a connection: `Bots` decides who joins and leaves, `BotBrain` sets their input right
  after the inbox. They use the room's random, so a room with the same seed and the same inputs plays the same game (D129).

Details: `realtime-and-rooms.md` §5. The shared library `tanio-game` (step 2a): game data (`game-data.md`), the protocol
(`game-protocol.md`, packages `io.tanio.game.protocol`), the join ticket (`io.tanio.game.ticket`) and the life result
(`io.tanio.game.result`). It's plain Java: `CodeRulesTest` refuses Spring and `tanio-common` there.

## 9. What `tanio-common` does for every service

| Topic | Class | Result |
|---|---|---|
| Login check | `ApiSecurityConfig`, `PublicPaths`, `@CurrentAccount` | everything needs a token except the listed paths; `/api/v1/admin/**` needs the role ADMIN. `@CurrentSession` = the device |
| Errors | `ApiException`, `ApiExceptionHandler` | `{"error": {"code", "message", "requestId"}}` |
| Request id | `RequestIdFilter` | the same id in nginx log, service log and error answer |
| Settings | `Settings`, `tanio-common.yml` | table `setting`; common Spring settings. A number is asked for in the constructor, so a missing row stops the start |
| Rule tables in memory | `Cached` | read at the start and again after 60 s; broken rows are refused |
| Administration | `AdminController`, `AdminSettingsController`, `AdminEventsController`, `AdminAudit`, `SettingCheck` | status, history, settings and dead events in every service (`administration.md` §4.1); a service adds a `SettingCheck` bean for a setting with rules beyond its type (D134) |
| Timed jobs | `JobRunner` | one instance only, result on the status page. 4 threads for all jobs of a service |
| Events between services | `Outbox`, `OutboxRelay`, `EventInbox`, `EventHandler` | `database.md` §6. Receivers: `tanio.events.receivers` in `application.yml` |
| Calls between services | `ApiSecurityConfig` | `/internal/**` needs the header `X-Internal-Token`; a player token doesn't work there |
| Repeated requests | `IdempotentRequests` | the same `Idempotency-Key` gets the first answer |
| Transactions | `Transactions` | the only place that starts one; runs the work again after a deadlock (§7) |
| Old rows | `PurgeJob`, `PurgeRules` | deletes them every night at 04:00 UTC, rules in the YAML files |
| Nightly checks | `NightlyCheck`, `NightlyChecks`, `OutboxCheck` | 04:30 UTC: every check of the service; problems as ERROR in the log, the count on the status page |
| Environment | `tanio.environment` | `production` unless the local file says `dev`. Test parts (the test payment) refuse to start in production |
| Long lists | `PageQuery`, `PageResponse` | `?limit=50&cursor=…` → `{items, nextCursor}` |
| Rewards | `Reward` | the one format for all rewards in tables, checked when it's read. The class tree and all battle rules are in `tanio-game` (`game-data.md`) |
| Days | `GameDay` | the date in the game time zone, for everything that counts "per day" |
| Small helpers | `Json`, `Sha256` | JSON text ↔ object, hash, signature (HMAC) |
| Database | `AssignedIdEntity`, `TimeUuid`, `LikePattern` | no extra SELECT before an insert when we set the id ourselves; ids that start with the time; safe search for the beginning of a name |

The file `backend/lombok.config` belongs to the code: with it, Jackson can read our `@Value` classes back from JSON (events, stored
answers).

**Time**: the database and the JVM always work in UTC (`TanioData` sets it, D102). Times are `Instant`. Only the game day has a
zone, so never write `LocalDate.now()`, always `gameDay.today()`.

At the start, Hibernate compares the entities with the tables (`ddl-auto: validate`). If a column is missing, the service stops with a
clear message.

## 10. Tests

| Kind | Tests | State |
|---|---|---|
| Rules, without Spring and database (milliseconds) | `AccountTest`, `PlayerTest`, `LevelTableTest`, `FeatureTableTest`, `VipTableTest`, `CatalogTest`, `RewardTest`, `RegisterRequestTest`, `CachedTest`, `PageQueryTest`, `TimeUuidTest`, `PaymentOrderTest`, `NightlyChecksTest`, `Sha256Test`, `ClientVersionTest`, `NicknameTest` | in use; for every rule |
| Game data, protocol, ticket, result (`tanio-game`) | `GameDataTest`, `BrokenGameDataTest`, `PacketCodecTest`, `MessagesTest`, `ValuesTest`, `ProtocolVectorsTest`, `TicketCodecTest`, `LifeResultTest` | in use: the files have the client values, every message is written and read again, the test vectors (`game-protocol.md` §12) are up to date |
| Structure of the code | `CodeRulesTest` | in use: layers, module order, forbidden imports, unclear transactions, `@Data` in requests. It also notices a service that isn't in the lists |
| Routes of nginx | `RoutesTest` | in use (step 4e): every endpoint of a controller reaches its own service through `deploy/nginx/tanio-routes.conf`, chosen the way nginx chooses; `/internal/` stays closed. A new path that an older location catches stops the build |
| Structure of the database | `3 db check all` | in use, by hand after a change (`database.md` §3.2) |
| Whole service with a real MySQL | `AuthApiTest`, `AdminApiTest`, `SecretsTest`, `PlayerApiTest`, `CannonApiTest`, `WalletApiTest`, `ShopApiTest`, `TankClassApiTest`, `AdminShopApiTest`, `PaymentApiTest`, `AdminPaymentApiTest`, `NightlyCheckTest`, `AccessApiTest`, `MyAccountApiTest`, `ProfileApiTest`, three `EventsTest`; the same kind in ranking and lobby (`ResultsApiTest`, `PlayApiTest`, `GuildApiTest`, …) | in use: real requests through security, controller, service and database, also parallel ones. `TestClock` jumps 30 days ahead instead of waiting |
| game-server without network (milliseconds) | `FormulaTest`, `ContactTest`, `WorldTest` (simulation), `BotsTest` (bots in a world: fill, farm, hunt, run, border, drones, leave, same seed), `RoomTest`, `BotRoomTest`, `PacketFlowTest` (rooms with fake connections: every packet is read back and checked against a client model; bots join, die and leave), `ResultSpoolTest`, `RateLimitsTest`, `InternalApiTest` | in use |
| game-server with network | `NettyServerTest`: a real server on a free port, a Netty WebSocket client and HTTP calls | in use |
| Load test with 2,000 test players | `backend/loadtest` against the real services, `env/loadtest.sh` | done in step 2f (`load-test.md`); once more on the production host before the public test |

**Test tools for all services** are in the project `tanio-test`: `ServiceTest` (starts the service, sends requests, also many at the
same moment), `TestDatabase`, `TestClock`. Each service has a small `ApiTest` on top of it that knows how its users log in. A new test
class extends `ApiTest`, nothing else is needed.

The tests with MySQL use their own databases (`tanio_test_<service>`, for example `tanio_test_player`), made new at every start.
So your dev data stays. If MySQL isn't running, these tests are skipped and the build says so.

## 11. Known weak points

| # | Finding | State |
|---|---|---|
| 1 | The page `/me` used an entity of another module | ✔ solved 2026-12-21: read-only `…Info` objects |
| 2 | Modules would soon have needed each other in a circle | ✔ solved 2026-12-21: fixed order (§3), `me` and `shop` are new, `economy` became `wallet`. The API gives the same answers as before |
| 3 | Nothing checked the layer rules | ✔ solved 2026-12-21: `CodeRulesTest` |
| 4 | A mistake in a rule table would have broken every request after 60 seconds | ✔ solved 2026-12-21: `Cached` keeps the old values |
| 5 | The repeat after a deadlock (`database.md` §5) wasn't written | ✔ solved 2026-12-21: `Transactions` |
| 6 | No automatic test of a whole service with a real MySQL | ✔ solved 2026-12-21 (§10) |
| 7 | A ban wasn't sent to the other services | ✔ solved 2026-12-21: events. Reading still works until the access token ends (at most 30 min), changes don't |
| 8 | Nobody compares the balances with the gem history every night (`database.md` §11) | ✔ solved 2026-12-22: `WalletCheck` and the other nightly checks |
| 9 | Players got no exp, so they stayed at level 1 | ✔ exp boxes and level-ups since 2026-12-21. Exp from battles comes with the results of the game-server |

**Review of 2026-12-21** (R27): all main code read by the author and by an independent reader. All 11 points were repaired on the same
day (R28).

| # | Finding | ✔ Solved |
|---|---|---|
| 10 | When a new player or account couldn't be saved, the real MySQL error was lost. After a wrong table change every registration said "username already taken" | the error is passed on; "taken" only if the name really exists |
| 11 | A missing row in `setting` was noticed only when a player needed it | settings and rule tables are read at the start. A missing or wrong row stops the start |
| 12 | `@Data` put passwords into `toString()`, so with debug logging they were in the log | `@Getter @Setter`; the new `SecretsTest` reads the log |
| 13 | A player who doesn't exist got three different answers | 404 `PLAYER_NOT_FOUND` everywhere |
| 14 | `WalletService.change` trusted a comment that the player is locked | it takes the `Player` and checks the lock (§3) |
| 15 | Service names were written by hand in three places | two lists, `CodeRules` and `DevTool`; a test compares both with the folders |
| 16 | The test tools existed once per service | project `tanio-test` (§10) |
| 17 | Four ways to open a transaction, and no rule | the table in §7, checked by `CodeRulesTest`. Ban, unban and logout also repeat after a deadlock |
| 18 | The status of an account was two enums | one `AccountStatus` beside the event in `tanio-common` |
| 19 | `database-schema.md` repeated `schema.sql` | the columns are only in `schema.sql`. The document went from 1,232 to 229 lines |
| 20 | Small duplicates: paging, SHA-256, JSON errors, `LoginResponse` | `PageQuery`, `Sha256`, `Json`; the copy is deleted |
