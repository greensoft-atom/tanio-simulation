# Code Guide: Structure, Layers and Patterns

Status: **v1** (2026-12-21, R23). It describes the code in `backend/`. What isn't written yet is marked **planned**. Why the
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

A module is a package for one topic. `player-service` has four so far:

| Module | Owns the tables | Main classes |
|---|---|---|
| `profile` | `player` | `ProfileService`, `PlayerCreator`, `Player` |
| `progression` | `player_level_rule`, `player_feature`, `player_tank_class` | `ProgressionService`, `LevelTable` |
| `economy` | `wallet`, `loadout` | `EconomyService`, `Wallet`, `Loadout` |
| `liveops` | `player_login_calendar` | `LoginCalendarService` |

- A module uses another module only through its **service class**, never through its repositories or entities (one exception
  today: §11, point 1).
- Because all four are in one service and one database, one transaction can change all of them. Example: buying an upgrade changes gems
  and the feature level together.
- `identity-service` is small and has one module, `account`.

## 4. Two requests, step by step

**A. `GET /api/v1/me`** (own profile)

```
 RequestIdFilter          gives the request an id for logs and error answers            tanio-common
 ApiSecurityConfig        checks the access token; missing or wrong → 401               tanio-common
 MeController.me          gets the account id from the token (@CurrentAccount)          api
 ProfileService           finds the player                                              application
   └ PlayerCreator        only the first time: creates player, 2 wallets, loadout and
                          calendar in ONE transaction
   ├ ProgressionService   grade, free points, cannon level: calculated, never stored
   │   └ LevelTable       plain Java, easy to test                                      domain
   └ EconomyService       gems and equipped items
 MeResponse.of            turns the result into the JSON answer                         api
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

## 5. Patterns

### 5.1 In the code today

| Pattern | Where | Why |
|---|---|---|
| **Layered architecture** | `api` → `application` → `domain` | everybody knows where to look |
| **Domain-driven design, light** | services and modules by topic; `Account.loginFailed()` holds the rule, not the service | rules are in one place and can be tested without a database |
| **Dependency injection by constructor** | `@RequiredArgsConstructor` + `private final` | no hidden dependencies, no `@Autowired` fields |
| **Repository** | `AccountRepository`, `WalletRepository` … | Spring Data writes the simple SQL |
| **Service layer** | `AuthService`, `ProfileService` | one method per use case |
| **DTO** (own classes for JSON) | `LoginRequest`, `MeResponse` | the database can change without breaking the client |
| **Static factory method** | `Player.create(…)`, `Account.register(…)`, `Wallet.empty(…)` | a new object is always complete; there are no public setters |
| **Immutable value object** | `LevelTable`, `ClientInfo`, `LoginTokens` | safe between threads |
| **Cache with a time limit** | `Settings`, `LevelTableCache` (60 s) | rules are read from memory; a change in the table works without a restart |
| **Row lock** (pessimistic lock) | `AccountRepository.lockById` | two requests of the same account run one after the other |
| **"The database decides"** (unique key, then handle the error) | `AuthService.register`, `PlayerCreator` | correct also when two requests arrive in the same millisecond |
| **Filter and central error handler** | `RequestIdFilter`, `ApiExceptionHandler` | controllers have no `try/catch`; every error has the same format |
| **Stateless login (JWT)** | `ApiSecurityConfig`, `AccessTokens` | any instance can answer any request |
| **Injected clock** | `Clock` instead of `Instant.now()` | tests can set the time |

### 5.2 Planned

| Pattern | For what |
|---|---|
| **Idempotency key** (table `idempotent_request`) | the phone sends "buy" twice after a bad connection, but the player pays once |
| **Outbox and inbox** (tables `outbox`, `processed_event`) | events between services: none is lost, none counts twice |
| **Ports and adapters**: interface + implementations | only where a part is really exchanged: `PaymentGateway` (test version now, real provider later) |
| **Job lock** (table `job_lock`) | a timed job runs on one instance only |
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
| check that a field isn't empty or too long | annotation in the `…Request` class |
| check a game rule ("enough gems?", "level high enough?") | method of the entity or value object in `domain` |
| do several steps together | method in the `application` service with `@Transactional` |
| read or write a table | repository in `domain` |
| refuse a request | `throw new ApiException(status, "CODE", "text")` |
| change a number of the game | table `setting` or a rule table, not Java |
| call another service or a payment provider | `infra` (planned) |
| share technical code between services | `tanio-common`, never game rules |

**Names**: `…Controller`, `…Request`, `…Response`, `…Service`, `…Repository`. Entities have the name of the thing (`Wallet`).

## 7. Example of a new feature (planned): upgrade a cannon feature

`POST /api/v1/me/features/{feature}/upgrade` with `{currency, expectedPrice}`. New classes in the module `progression`:

```
 api/           FeatureController, UpgradeFeatureRequest, FeatureResponse
 application/   FeatureUpgradeService
 domain/        FeatureRule, FeatureRuleRepository; new method PlayerFeature.levelUp()
```

```java
@Transactional
public FeatureLevel upgrade(Long accountId, int feature, Currency currency, long expectedPrice) {
    Player player = players.lock(accountId);                     // 1 lock the player row: always first
    int next = levelOf(accountId, feature) + 1;                  // 2 read
    FeatureRule rule = ruleFor(feature, next);
    checkAllowed(player, rule, currency, expectedPrice);         // 3 check: point, grade, price. Refuse = ApiException
    wallet.pay(accountId, currency, rule.price(currency));       // 4 write: gems and history row
    return raise(accountId, feature, next);                      // 5 write: feature level
}
```

**Lock, read, check, write**: every method that changes something of a player looks like this. If any step fails, MySQL undoes all of
them. Rules for transactions:

1. The lock on the player row comes first (`database.md` §5).
2. No HTTP call and no password check inside a transaction.
3. `@Transactional` is on the service method, never in `api`. A method called by the same class ignores the annotation, so the
   transaction part gets its own class (`LoginRecorder`).
4. A helper that must run inside a foreign transaction says so: `Propagation.MANDATORY` (`EconomyService.openAccount`).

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
| Login check | `ApiSecurityConfig`, `PublicPaths`, `@CurrentAccount` | everything needs a token except the listed paths; `/api/v1/admin/**` needs the role ADMIN |
| Errors | `ApiException`, `ApiExceptionHandler` | `{"error": {"code", "message", "requestId"}}` |
| Request id | `RequestIdFilter` | the same id in nginx log, service log and error answer |
| Settings | `Settings`, `tanio-common.yml` | table `setting`; common Spring settings |
| Database | `AssignedIdEntity` | no extra SELECT before an insert when we set the id ourselves |

At the start, Hibernate compares the entities with the tables (`ddl-auto: validate`). If a column is missing, the service stops with a
clear message.

## 10. Tests

| Kind | Tests | State |
|---|---|---|
| Domain, without Spring and database (milliseconds) | `AccountTest`, `LevelTableTest`, `RegisterRequestTest` | in use; for every rule |
| Whole service with a real MySQL | register → login → profile, parallel requests | done by hand so far; automatic tests are planned |
| Load test with 2,000 test players | game-server | planned (Phase 2) |

## 11. Known weak points

| # | Finding | Proposal |
|---|---|---|
| 1 | `MyProfile` and `MeResponse` (module `profile`) use the entity `Loadout` of the module `economy`. That breaks the rule of §3 | `EconomyService` returns a small read-only object instead |
| 2 | **Modules would soon need each other in a circle**, and then Spring refuses to start. Today `profile` calls `progression` and `economy` for the page `/me`; the next features need the opposite direction (lock the player row). Level-ups give gems, and the shop sells exp and tank classes, so `progression` and `economy` would need each other, too | the module order below |
| 3 | The repeat after a deadlock (`database.md` §5) isn't written yet | with the first feature that spends gems |
| 4 | Nothing checks the layer rules automatically | a small unit test that reads the imports |

**Proposed module order in player-service** (waits for the owner's OK). A module may only call modules further down:

```
 me           page /me, creates a new player          (new, taken out of profile)
 liveops      login calendar, quests, reward boxes, news
 shop         offers, purchases, inventory, loadout    (new, taken out of economy)
 progression  exp, level, features, tank classes
 wallet       gems, history, VIP points                (today: economy)
 profile      the player row, lock, name
```

`payment` (later) stands beside it and calls only `wallet`. With this order there can't be a circle. The change now is small, because
only a few classes exist; the database stays the same.
