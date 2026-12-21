# Code Guide: Structure, Layers and Patterns

Status: **v2.3** (2026-12-21, R23–R27). It describes the code in `backend/`. What isn't written yet is marked **planned**. Why the
services are cut like this: `services.md`. How to run everything in Eclipse: `windows-eclipse.md`.

**In one sentence**: a few separate services, each with its own database; inside a service there are modules by topic; inside a
module there are three or four simple layers.

## 1. The whole system

```
 Unity client ──► nginx ──┬─► identity-service ─► tanio_identity    accounts, login, tokens          started
                          ├─► player-service   ─► tanio_player      profile, levels, gems, shop      started
                          ├─► ranking-service  ─► tanio_ranking     results, stats, leaderboards     planned
                          ├─► lobby-service    ─► tanio_social      friends, guilds, matchmaking     planned
                          └─► game-server ×N      (no database)     rooms, movement, bullets, hits   planned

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

 infra  (planned)      clients of other services, payment provider: everything outside MySQL
 config                Spring settings and beans of the service
```

| Layer | Contains | May use | Must not |
|---|---|---|---|
| `api` | `…Controller`, `…Request`, `…Response` | application, domain (only simple values) | contain rules, use a repository, return an entity |
| `application` | `…Service` and helpers, result objects | domain, other modules' services | know HTTP requests or JSON |
| `domain` | entities, enums, value objects, repositories | only domain | know controllers, services or HTTP |
| `infra` | HTTP clients, adapters | application, domain | contain rules |

The one exception: a service may throw `ApiException` with an HTTP status. One extra translation step would only add code.

**The domain isn't "pure"**: entities have JPA annotations, and repositories are Spring Data interfaces. A strict separation would
need a second class and a mapper for every table. That's not worth it here.

## 3. Modules inside a service

A module is a package for one topic. It owns its tables: no other module reads or writes them. In `player-service` the modules have a
fixed order, and **a module may only call modules below it** (D91). So there can never be a circle.

| Module, top first | Topic | Tables | State |
|---|---|---|---|
| `events` | handles events of other services: account created, banned; later "life finished" | | **started** |
| `admin` | everything an admin can do (`administration.md`) | | **started** |
| `me` | answers that need several modules: own profile, public card. Creates a new player | | **exists** |
| `liveops` | login calendar, quests, reward boxes, news | `player_login_calendar`, `daily_login_rule`, `quest_def`, `player_quest`, `reward_campaign`, `reward_box`, `news` | **started** |
| `payment` | orders for real money | `payment_product`, `payment_order`, `payment_event` | planned |
| `shop` | offers, purchases, inventory, loadout | `loadout`, `item_def`, `shop_offer`, `purchase`, `inventory` | **started** |
| `progression` | cannon features (exist); exp and level-up, tank classes, daily limits (planned) | `player_level_rule`, `player_feature`, `player_tank_class`, `feature_rule`, `player_daily` | **started** |
| `wallet` | gems, history, converting, VIP | `wallet`, `wallet_tx`, `vip_rule` | **exists** |
| `profile` | the player row (name, level, status), the lock | `player`, `guild_card` | **started** |

`events`, `admin` and `me` only combine: they call the services of the modules below and contain no game rules.

**What one module may use of another**: its `…Service` classes and its read-only `…Info` objects, never a repository or an entity.
There's one exception, the entity `Player`: every change of a player starts with locking this row, so everybody needs it. Three
simple enums are also shared: `PlayerStatus`, `Currency` and `WalletReason`. The list is in `CodeRules`.

- Because all modules are in one service and one database, one transaction can change all of them. Example: buying an upgrade
  changes gems and the feature level together.
- `identity-service` is small and has two modules: `admin` above `account`.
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
 MeResponse.of            turns the result into the JSON answer                         me/api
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
| **DTO** (own classes for JSON) | `LoginRequest`, `MeResponse` | the database can change without breaking the client |
| **Static factory method** | `Player.create(…)`, `Account.register(…)`, `Wallet.empty(…)` | a new object is always complete; there are no public setters |
| **Immutable value object** | `LevelTable`, `FeatureTable`, `ClientInfo`; `WalletInfo`, `CannonInfo` between modules | safe between threads; nobody can change data of another module by mistake |
| **Cache with a time limit** | `Cached` (60 s), used by `Settings`, `LevelTableCache`, `FeatureTableCache`, `VipTableCache` | rules are read from memory; a change in the table works without a restart. If the new rows are broken, the old ones stay active and the log gets an ERROR |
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

### 5.2 Planned

| Pattern | For what |
|---|---|
| **Ports and adapters**: interface + implementations | only where a part is really exchanged: `PaymentGateway` (test version now, real provider later) |
| **Game loop, spatial grid, one thread per room** | game-server (§8) |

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
| check a game rule ("enough gems?", "level high enough?") | method of the entity or value object in `domain` |
| do several steps together | method in the `application` service with `@Transactional` |
| change gems | `WalletService.spend` (the player buys, gives VIP points) or `WalletService.change` (everything else), never the table |
| tell another service that something happened | class in `io.tanio.common.events` + `outbox.publish(…)` in the same transaction |
| react to an event of another service | module `events`: a class with `EventHandler<…>` |
| let a request that costs something be repeated | `IdempotentRequests.once(…)` in the controller |
| delete old rows of a table | a rule in `tanio.purge.rules` in the YAML file, and an index on the time column |
| read or write a table | repository in `domain` |
| refuse a request | `throw new ApiException(status, "CODE", "text")` |
| change a number of the game | table `setting` or a rule table, not Java |
| call another service or a payment provider | `infra` (planned) |
| share technical code between services | `tanio-common`, never game rules |

**Names**: `…Controller`, `…Request`, `…Response`, `…Service`, `…Repository`. `…Info` = read-only object for other modules. Entities
have the name of the thing (`Wallet`).

**Is an extra `…Response` class needed?** Only if the answer differs from the read-only `…Info` object (`MeResponse`,
`WalletResponse`). Otherwise the controller returns the `…Info` object directly (`CannonInfo`). An entity is never returned.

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
@Transactional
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
    return new UpgradeResult(info(player), wallets.info(accountId), player.getVipLevel());
}
```

The controller puts it into `IdempotentRequests.once(…)`, so a repeated request gets the first answer and costs nothing.

**Lock, read, check, write**: every method that changes something of a player looks like this. If any step fails, MySQL undoes all of
them. Rules for transactions:

1. The lock on the player row comes first (`database.md` §5).
2. No HTTP call and no password check inside a transaction.
3. `@Transactional` is on the service method, never in `api`. A method called by the same class ignores the annotation, so the
   transaction part gets its own class (`LoginRecorder`).
4. A helper that must run inside a foreign transaction says so: `Propagation.MANDATORY` (`WalletService.change`, `Outbox.publish`).
5. An `ApiException` undoes everything. If something must be saved although the request is refused, return a result and throw later
   (`LoginRecorder`), or write `noRollbackFor` (`SessionService.refresh`: a stolen token ends the session).

## 8. game-server (planned)

It has no layers like the web services, because it has other problems: it must be fast and regular.

```
 network threads (Netty) ──► inbox of the room ──► room thread, every 50 ms:
                                                     1 read inputs
                                                     2 movement → weapons → bullets, drones → collisions → damage → levels
                                                     3 send each player what they can see
```

- **One thread owns a room**, so the game code needs no locks. One thread serves many rooms.
- **One class per system** (`MovementSystem`, `WeaponSystem`, …), always in the same order.
- The rules are plain Java without Spring and without database, so they can be tested directly.
- Results leave over HTTP to `ranking-service`. If it's down, they wait in a file.

Details: `realtime-and-rooms.md` §5.

## 9. What `tanio-common` does for every service

| Topic | Class | Result |
|---|---|---|
| Login check | `ApiSecurityConfig`, `PublicPaths`, `@CurrentAccount` | everything needs a token except the listed paths; `/api/v1/admin/**` needs the role ADMIN. `@CurrentSession` = the device |
| Errors | `ApiException`, `ApiExceptionHandler` | `{"error": {"code", "message", "requestId"}}` |
| Request id | `RequestIdFilter` | the same id in nginx log, service log and error answer |
| Settings | `Settings`, `tanio-common.yml` | table `setting`; common Spring settings |
| Rule tables in memory | `Cached` | read again after 60 s; broken rows are refused |
| Administration | `AdminController`, `AdminSettingsController`, `AdminEventsController`, `AdminAudit` | status, history, settings and dead events in every service (`administration.md` §4.1) |
| Timed jobs | `JobRunner` | one instance only, result on the status page. 4 threads for all jobs of a service |
| Events between services | `Outbox`, `OutboxRelay`, `EventInbox`, `EventHandler` | `database.md` §6. Receivers: `tanio.events.receivers` in `application.yml` |
| Calls between services | `ApiSecurityConfig` | `/internal/**` needs the header `X-Internal-Token`; a player token doesn't work there |
| Repeated requests | `IdempotentRequests` | the same `Idempotency-Key` gets the first answer |
| Transactions | `Transactions` | runs the work again after a deadlock |
| Old rows | `PurgeJob`, `PurgeRules` | deletes them every night at 04:00 UTC, rules in the YAML files |
| Long lists | `PageResponse` | `{items, nextCursor}` |
| Database | `AssignedIdEntity`, `TimeUuid`, `LikePattern` | no extra SELECT before an insert when we set the id ourselves; ids that start with the time; safe search for the beginning of a name |

The file `backend/lombok.config` belongs to the code: with it, Jackson can read our `@Value` classes back from JSON (events, stored
answers).

At the start, Hibernate compares the entities with the tables (`ddl-auto: validate`). If a column is missing, the service stops with a
clear message.

## 10. Tests

| Kind | Tests | State |
|---|---|---|
| Rules, without Spring and database (milliseconds) | `AccountTest`, `PlayerTest`, `LevelTableTest`, `FeatureTableTest`, `VipTableTest`, `RegisterRequestTest`, `CachedTest`, `TimeUuidTest` | in use; for every rule |
| Structure of the code | `CodeRulesTest` | in use: layers, module order, forbidden imports |
| Structure of the database | `3 db check all` | in use, by hand after a change (`database.md` §3.2) |
| Whole service with a real MySQL | `AuthApiTest`, `AdminApiTest`, `PlayerApiTest`, `CannonApiTest`, `WalletApiTest`, two `EventsTest` | in use: real requests through security, controller, service and database, also parallel ones. `TestClock` jumps 30 days ahead instead of waiting |
| Load test with 2,000 test players | game-server | planned (Phase 2) |

The tests with MySQL use their own databases (`tanio_test_identity`, `tanio_test_player`), made new at every start. So your dev data
stays. If MySQL isn't running, these tests are skipped and the build says so.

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
| 8 | Nobody compares the balances with the gem history every night (`database.md` §11) | planned with the payment |
| 9 | Players get no exp yet, so they stay at level 1 | comes with the results of the game-server and the exp boxes of the shop |

**Review of 2026-12-21** (R27): all main code read by the author and by an independent reader. Points 10–13 were confirmed with a
test. All are open.

| # | Finding | Fix |
|---|---|---|
| 10 | When a new player or account can't be saved, the real MySQL error is lost (`PlayerCreator`, `AuthService.register`). After a wrong table change every registration says "username already taken" | pass the error on, and say "taken" only if the name really exists |
| 11 | A missing row in `setting` is noticed only when a player needs it, then the answer is 500 | read all settings and rule tables once at the start |
| 12 | `@Data` puts passwords into `toString()`. With debug logging on they are in the log (`LoginRequest` and three others) | `@Getter @Setter`, as in the other request classes |
| 13 | A player who doesn't exist yet gets 404 from `/me/features`, 500 from `/me/wallet`, an empty list from the history | the same 404 everywhere |
| 14 | `WalletService.change` trusts a comment that the player is locked | take the locked `Player` as parameter |
| 15 | Service names are written by hand in three places. `CodeRulesTest` doesn't notice a new service that isn't in its list | one list; the test compares it with the folders |
| 16 | `TestDatabase` and most of `ApiTest` exist once per service | one shared test project, before the third service |
| 17 | Four ways to open a transaction, and no rule which one to use | a table in §7; ban, unban and logout also repeat after a deadlock |
| 18 | The status of an account is one enum in identity and another one in player; both must have the same words | one enum beside the event in `tanio-common` |
| 19 | `database-schema.md` repeats `schema.sql`: about 280 of 376 comments word for word. Every table change must be written twice | keep the columns only in `schema.sql` |
| 20 | Small duplicates: paging in three services, SHA-256 twice, JSON errors in five classes, `LoginResponse` = `LoginTokens` | small helpers, delete the copy |
