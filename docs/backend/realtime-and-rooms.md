# Realtime: Game Server and Rooms

Status: **v6.1** (2026-12-25, R31–R35, R43, D111–D135, D171–D178, D183): the game-server of Phase 2, match rooms in step 4e,
battle commands in 4f, closed Guild War rooms in 4g, Tag, Maze and Guild Clash rooms in 4h, the rule set `DOMINATION` in 5c.
Built: the library `tanio-game` (step 2a), the game-server with rooms, the tick, FFA, the internal API and the spool (step 2b,
D121–D128), the bots (step 2c, D129, D130), the lobby that places players (step 2d, D131, D132), and all eight modes (steps 3c–4h).
Load-tested with 2,000 players in step 2f (`load-test.md`, D135). The wire protocol is in `game-protocol.md`. Game rules:
`tank-classes.md`, `movement-and-physics.md`, `progression.md` §2, `game-modes.md`. Every number here is a starting value in a
settings file or in game data; the load test and playtests tune them.

**In one sentence**: one Java process per game-server node; each room is a small world that one thread moves 20 times per second;
players talk to it over one WebSocket; results leave through a file on disk to ranking-service.

## 1. Transport

- **WebSocket over nginx's http module** (D6), binary frames only. One packet per tick per player (`game-protocol.md` §1).
- **One port per game-server node** (9101, 9102, …) for the WebSocket (`/ws/game/<node>`) and for `/internal/**`. Both are served by
  Netty; there's no Tomcat in the game-server (D112).
- `ws://` (D15, D16). The channel carries no secret: the ticket is valid 30 s, works once and only on its node. `wss://` can be
  switched on later in nginx without a change in the game-server.
- **nginx**: one `location ~ ^/ws/game/(?<game_node>[0-9]+)$` for all nodes (`deploy/nginx/tanio-routes.conf`) that passes to
  the upstream `tanio_game_<n>` of the environment file (`upstreams-prod.conf`: one per node), with `proxy_http_version 1.1`, the
  `Upgrade` and `Connection` headers, `proxy_read_timeout 60s` and `proxy_buffering off`. No access log, so no query strings.
- **TCP_NODELAY** on every player socket, so a small packet leaves at once and doesn't wait for the next one.

## 2. Protocol

The full contract is **`game-protocol.md`**: messages, bytes, order, prediction, limits. The ideas behind it (D17):

| Technique | Effect |
|---|---|
| Binary messages with a type and a length, no field names | the old SFS2X protocol sent about 100 bytes for one tank position, ours 6 |
| One packet per tick and player, all messages inside | one WebSocket frame instead of dozens |
| Deltas against what this player received last; TCP loses nothing, so no acknowledgements | a quiet world costs almost nothing |
| Positions in 1/64 u (i16), small moves as i8, turret as u8, health as u8 | half the bytes or less |
| View box like the camera, roster once per room | 10–15 tanks instead of 20 |
| Bullets as one `Volley` per shot; the client flies them | no bytes per bullet and tick |
| Drones as a mask of the living ones; the client moves them (D90) | no bytes per drone and tick |
| Shapes and gems only when they come into view or change | 400 shapes cost nothing while they stand still |

Result: about 2.8 KB/s down and 0.3 KB/s up per player in a busy room (`game-protocol.md` §11).

## 3. Room sizing for 2,000 CCU (FFA; other modes in `game-modes.md`)

| Parameter | Value | Reasoning |
|---|---|---|
| Map | 400 × 400 (±200) | the client's multiplayer arena (`floorSize 400`) |
| **Players per room** | **20** humans | about 8,000 u² per player keeps fights frequent on a phone screen |
| Matchmaking soft cap | 18 | the lobby places players up to 18 (`lobby.md` §4); the last 2 seats are for joining a friend (Phase 3). A player who comes back to its own tank needs no seat |
| Bots | a room with at least one human is filled up to **8 tanks** (`game-modes.md` §5). Bots never take a seat from a human | |
| **Shapes per room** | **400**: 240 cubes, 100 pyramids, 60 icospheres (60/25/15 %) | about 11 on the screen; they stand still and cost no traffic (D63) |
| Shape respawn | at once, at a random free place ≥ 3 u from other things and ≥ 15 u from any tank | no pop-ins on top of players |
| **Gems per room** | **12**, worth 5 blue each in the wallet (D82) | about 1 gem per minute and player |
| Gem respawn | 10–20 s after pickup, random free place | |
| Tank spawn | a random place with no shape or gem within 5 u and no tank within 30 u; after 50 tries the 30 u become 15 u | no spawn inside a fight |
| Daily gem limit | 300 blue per game day from pickups. player-service applies it; the room doesn't know it | |
| **Rooms at peak** | about **118 rooms** for the full mode mix (`game-modes.md` §3) | 2 game-server processes × at most 72 rooms |
| Tick | 20 per second (50 ms) | enough for this pace; one packet per tick |
| View box | left/right ±66 u, ahead 34 u, behind 25 u, removed 6 u farther out; snipers ×1.08 / 1.17 / 1.37 | the camera of a 19.5:9 phone (`movement-and-physics.md` §8, §10) |

**CPU**: a room tick with 20 tanks and a few hundred bullets takes an estimated 0.1–0.3 ms; the worst room (20 Ultra Guards with full
Reload, about 3,600 bullets, `tank-classes.md` §8) a few ms. Encoding and network take more than the simulation. The load test (§12)
measures the real numbers.

## 4. Room lifecycle and placement

```
created by a reservation ──▶ OPEN ⇄ FULL ──▶ (no human for 60 s) ──▶ CLOSED
                               └──────────── drain: DRAINING (no new seats) ──▶ CLOSED
```

| Rule | Detail |
|---|---|
| **Placement** | the lobby decides (`lobby.md` §4) and calls `POST /internal/reservations`. The game-server only checks the seats |
| **New rooms** | created when a reservation asks for one (no `roomId`). Creating a room takes less than 1 ms (400 shapes, 12 gems), so there are no rooms kept ready in advance (D116) |
| **Seats** | a reservation holds a seat for 30 s; the ticket (30 s) uses it once. A seat that isn't used is freed. A reservation for an account that has a tank in the room needs no seat |
| **Join** | `Hello` with a valid ticket → the tank appears at a spawn place, protected for 10 s |
| **One tank per account** (D115) | the game-server keeps an index account → tank. A new connection of the same account (a new ticket for the same room) takes over the tank, alive or dead; the old connection gets `Kick DUPLICATE`. A ticket for another room ends the old life first (`LEFT`). Across nodes the lobby makes sure of it (`lobby.md` §4.1) |
| **Lost connection** | the tank stays 30 s: it stands still, doesn't fire, can be hit. A new ticket from `/play` within this time continues the life (a takeover). After it the life ends with `DISCONNECTED`, and exp and gems are saved like after a death |
| **`Leave` in a fight** | if the tank took damage from a tank in the last 10 s, it stays like after a lost connection until 10 s pass without damage, then the life ends with `LEFT` (`game-protocol.md` §2) |
| **Empty room** | when the last human leaves, the bots leave too. The room closes after 60 s without a human, so a quick return finds it |
| **Drain** (deploy, `tanio drain`) | no new reservations. Running rooms play on until they're empty, at most `drain-minutes` (15). Players get `Notice` 5 min and 1 min before the end, then the lives end with `DRAIN` and the results are written |
| **Closed rooms** (guild matches, Phase 4) | the reservation carries the guild match, its squads (2; Guild Clash 3 or 4) and the rule set. Only listed accounts may join; the room closes after one match (`guild-battles.md` §7) |
| **Room id** | `<node>-<number>`, for example `1-17`. Room state lives only in its game-server (D3) |

## 5. Room implementation

### 5.1 Projects and packages

| Project | Content |
|---|---|
| `tanio-game` (library, plain Java 8 + Jackson, D112) | `data`: game data files and their checks (§7) · `protocol`: message types, `PacketReader`, `PacketWriter`, the game values of `game-protocol.md` §3 · `ticket`: the join ticket (sign, check) · `result`: the life result that game-server writes and ranking reads |
| `game-server` (Spring Boot without web + Netty) | the packages below |

```
io.tanio.gameserver                 (packages from top to bottom; each uses only packages below it, D127)
  GameServerApplication
  config/   GameServerProperties, GameServerConfig (wiring), GameServerLifecycle (start, stop in order), NodeTimers, GameJson
  net/      NettyServer (one port), Session (one WebSocket: size, limits, decode → room inbox), InternalHttpHandler (token),
            RateLimits, IoDelay (§5.2)
  api/      InternalApi (/internal/** as plain Java), ApiResponse
  room/     RoomManager (rooms of the node, Hello checks, drain), Room (one world, its players, the tick), RoomWorker (the 50 ms
            loop), Player, Connection (what a room needs of a connection), Reservation, Admission, RoomStatus, WorkerStatus,
            NodeSettings, TickTimes
  match/    Match (phases and books of a match room, step 4e), Lineup (the sides of a guild match, step 4g)
  lobby/    GameSwitches (set by the lobby). The lobby polls status and sessions; the node never calls it (D131)
  result/   LifeResults (builds a result), ResultSpool (files + sending), ResultSender, HttpResultSender
  view/     ViewState (what one player knows), PacketBuilder, Leaderboard, RoomInfo
  bot/      Bots (who joins and leaves, the room's entry point), BotBrain (the input of a bot), Bot (the mind of one bot),
            BotPlan (how a bot spends its skill points)
  sim/      Simulation (steps 2–11), InputSystem, WeaponSystem, MovementSystem, ProjectileSystem, CollisionSystem, DamageSystem,
            HealthSystem, BaseSystem (bases, walls), ItemSystem (equipment), ProgressionSystem, SpawnSystem, Lives,
            TankStats (stat formula), Motion, Sweep
  mode/     GameMode, FfaMode (FFA, Maze), TeamsMode (2 and 4 Teams), TagMode, DominationMode, GuildWarMode, GuildClashMode,
            Dominators, MatchGoal (what a match room asks of its mode), ModeTank
  world/    World, Tank, Profile, Bullets, Shapes, Gems, Mines, Walls (Maze), DroneSwarm, SpatialGrid, ContactSet, InputBuffer,
            IntList, WorldEvents, EndedLife, ViewBox (what a tank can see; bots use it too)
```

- `world`, `sim`, `mode` and `bot` are plain Java: no Netty, no Spring, no clock of their own. A test can build a world, give it inputs
  and run ticks.
- `net` knows Netty but no game rules. `room` connects both.
- Spring is used only to read the settings, write the logs and connect the parts at the start. Nothing of Spring runs in a tick.

### 5.2 Threads

| Thread | Number | Work |
|---|---|---|
| Netty accept | 1 | new connections |
| Netty I/O | `io-threads` (2) | read a frame → check size and rate → decode → put it into the room's inbox; write the packets |
| Room worker | `workers` (2) | runs the ticks of its rooms, every 50 ms |
| Results | 1 | every second: new results into a spool file, then send the files (§9) |
| Node timer | 1 | every second: drain time and notices, forgetting used ticket ids; gives up on reservations after 3 s |

**Rule**: the state of a room is touched only by its worker thread, so the game code has no locks. Between threads there are only
queues: the room inbox (I/O → worker), the result queue (worker → results). A new room goes to the worker with the fewest tanks
and stays there.

**Cores** (load test, D135): a tick that waits for a core comes late. With 2 I/O threads and 2 workers on 2 cores the tick of a room
was p99 6.3 ms, with 1 + 1 on the same cores 3.25 ms. So each busy thread of a node needs a core: on the production host (8 cores,
about 4.5 of them busy at 2,000 players) the defaults fit; a node pinned to cores of its own (`CPUAffinity`) gets no more I/O
threads and workers together than it has cores. One I/O thread with epoll was 69 % busy with 1,000 players (`load-test.md` §5).

**I/O delay** (D135): a worker hands each packet to the I/O thread of its connection as a task. When that thread can't keep up, the
tasks wait in its queue and every player of the node gets old packets, though still 50 ms apart. Once a second a probe goes into the
queue of each I/O thread (`IoDelay`); the status shows the longest wait as `ioDelayMs`, and the lobby places no new players on a node
whose I/O is more than 200 ms behind (`lobby.md` §4.4). In the load test one I/O thread with 1,300 players on a full server fell up
to 8 s behind; so a node keeps 2 I/O threads (the default).

### 5.3 The tick

Each worker wakes up every 50 ms and runs `tick()` for each of its rooms. The steps are always in this order, so a room with the same
seed and the same inputs gives the same result:

| # | Step | What happens |
|---|---|---|
| 1 | Inbox | joins, takeovers, lost connections; commands (`AddStat`, `ChooseClass`, `ChooseBuff`, `Respawn`, `UseItem`, `QuickChat`, `Emote`, `GuildCommand`, `Leave`) in arrival order |
| 2 | Inputs | `BotBrain` sets the input of each bot (right after the inbox); one input per human tank from its buffer (`game-protocol.md` §8.1) |
| 3 | Weapons | reload clocks with the time left over (D87); volleys with rounded origin, aim and speed (`game-protocol.md` §3.4); recoil into the velocity; drones appear and come back |
| 4 | Movement | velocity and position of each tank (`movement-and-physics.md` §10, rule 1), out of the walls (Maze, rule 19), border |
| 5 | Projectiles | bullet positions from their start tick (formula of `movement-and-physics.md` §3); drones (rule 12); bullets end by lifetime and range, and enemy shots at the border of a base (2 Teams) or at a wall (Maze) |
| 6 | Collisions | grid of 16 u cells; bullets as moving circles, tested over the whole path of the tick (rule 3); pairs that start to touch (rule 4) |
| 7 | Damage | contacts in a fixed order: bullets by id, then drones, then bodies. Penetration, push, kill credit, exp for kills and shapes |
| 8 | Health | regeneration after 5 s without damage; end of the spawn protection; the bases hurt enemies and heal their team (2 Teams) |
| 9 | Equipment | camouflages end (time, fire, damage); mines run out, and an armed mine that an enemy touches explodes (`economy-and-shop.md` §4.1) |
| 10 | Progression | exp → battle level, skill points, class choice at 15/30/45, buff at 60 |
| 11 | Spawner | shapes and gems come back |
| 12 | Mode | rules of the mode (FFA: none; Domination: the dominators, `game-modes.md` §8) |
| 13 | Lives | 30 s timers of lost connections, idle timers; bots join and leave (§8); ended lives → results (§9) |
| 14 | Send | for every player: what is new in the view → one packet → write (§5.6) |

**A match room** (step 4e, D171) adds two steps: before step 2 the phase changes (a match starts: free-play lives end with
`MATCH_START`, every player starts at level 1 in its base; the intermission ends), and after step 13, while a match runs, its books
(the humans of each team, active seconds) and its end (goal, forfeit, time). In the intermission steps 2–12 don't run, so nothing
moves; commands that change a tank are ignored. Each tick the room builds `ModeState` and sends it when it changed
(`game-protocol.md` §5.1).

A tick that takes too long doesn't break anything: the next one starts at once. If a worker is more than 2 ticks behind, it skips the
missing ticks and logs a warning. The tick time of every room is measured (§11).

### 5.4 World data

| Thing | Stored as | Why |
|---|---|---|
| Tanks | objects, at most 28 per room, in an array by tank id | few, with many fields |
| Bullets | arrays per field (x, z, speed, damage, penetration, owner, start tick, …), reused slots | up to 3,600 per room: no object per bullet, no garbage for the GC |
| Shapes, gems | arrays of fixed slots (400 and 12) | they never move; their slot id is their protocol id |
| Drones | per drone tank, arrays of 10 or 14 places | the place on the ring is the id |
| Grid | 16 u cells; tanks, bullets and drones are entered again each tick, shapes and gems only when they change | finding neighbours is cheap |
| Touching pairs | a set of numbers (two ids in one `long`) | damage only when a contact starts |
| Random | one per room, with a seed that is written to the log | a bug can be replayed with the same seed and inputs |

Shared by all rooms and never changed: the game data (§7).

### 5.5 Sessions and input

- A `Session` belongs to one connection: Netty channel, rate limits, its tank. The Netty thread puts messages into the room's inbox
  (a queue for many writers and one reader); it never touches the tank.
- Each tank has a buffer of 4 inputs with the rules of `game-protocol.md` §8.1 (kept short, repeated at most 3 ticks, emptied at a
  new connection and a new life). Commands wait in the inbox until the next tick.
- Limits per connection (`game-protocol.md` §10) are counted in the Netty thread, so a flood never reaches the room.

### 5.6 View and packets

- For each player the room keeps a `ViewState`: the tanks it knows with the last values sent (position, aim, health, level, class,
  flags), the shapes and gems it knows, and messages that must still be delivered.
- Tanks are checked against the view box every tick (at most 28 tanks, a simple loop). Shapes and gems every 4 ticks, through the grid
  cells under the box.
- The `PacketBuilder` writes one packet into the room's reused `PacketWriter`, in the order of `game-protocol.md` §7, and only what
  changed; the connection copies it into a Netty buffer.
- **Slow player**: the lag comes from `Input.lastTick` (`game-protocol.md` §9). Above 1 s of lag, positions go out only every 4th
  tick; above 10 s, or 256 KB waiting in Netty, `Kick SLOW`. One slow player never slows down the room.

### 5.7 Failures inside a room

- Every tick runs inside `try/catch`. The error is logged with room id, seed and tick number. The events of a failed tick were
  never sent, so every connected player gets a Welcome packet again in the next tick, with everything (D128). A life that ended
  is reported once, even if the tick failed after it.
- 3 failed ticks in a row: the room stops. All lives end with `ROOM_ERROR` (with the exp and gems they had), the results are written,
  players get `Kick ROOM_CLOSED` and can call `/play` again. A player that can't be removed after the error still has its
  connection closed, so nothing waits for a room that no longer ticks. The other rooms go on.
- A worker whose ticks are slow (p99 above 40 ms) gets no new rooms, and the lobby stops placing players into its rooms (§10).
- A closed room still runs its inbox for one second: a late join gets `Refused ROOM_CLOSED`, a late reservation `ROOM_GONE` (D122).

### 5.8 Performance rules

- No new objects in the tick loop for bullets, contacts or packets: arrays and pooled buffers are reused.
- No locks, no logging per tick, no I/O in a worker thread.
- JVM: 2 GB heap (`-Xms` = `-Xmx`), G1 with `MaxGCPauseMillis=10`. G1 takes it as a goal it meets on average, so the goal is
  half the target of 20 ms (D119): with a goal of 20 ms the pauses of the load test were 20–21 ms (D135). A GC pause under 20 ms
  is shorter than half a tick.

## 6. Server authority and anti-cheat (D5)

The server simulates everything, so the client can't send positions, damage, hits, exp or deaths. What remains:

| Concern | Measure |
|---|---|
| Speed hack | impossible: speed comes from server stats, and the server uses at most one input per tick (`game-protocol.md` §8.1) |
| Fire-rate hack | impossible: the reload clock runs on the server |
| Input flooding | limits per connection, checked in the Netty thread; flooding → `Kick PROTOCOL_ERROR` |
| Broken or huge frames | 4 KB for the first packet, 1 KB later; a decode error closes the connection |
| Illegal choices | class, stat and buff choices are checked against level, free points, the class tree and the classes unlocked on the account (from the ticket) |
| Ticket replay | single use (ticket id kept until it expires), 30 s, bound to node and room |
| Two tanks for one account | one tank per account on a node; across nodes the lobby sends a player who has a tank or an unused ticket to that room (D115) |
| Farming by standing still | idle time doesn't count as play time; kick after 5 min (`game-protocol.md` §8.1) |
| Farming kills with a friend | there's no fixed reward per kill. A kill pays 25 % of the victim's exp through `earned`, and a tank that respawns has lost half its level, so killing the same tank again and again gives less and less (`ranking.md` §7) |
| Leaving to escape a kill | `Leave` in a fight keeps the tank 10 s after the last damage (§4) |
| Reward fraud | rewards come only from the life's real events on the server; once per life id; daily gem limit (`ranking.md` §7) |
| Wallhack for hidden things | camouflaged tanks and mines aren't sent to players who can't see them (D38, step 3d) |
| Using more equipment than owned | the room allows only the uses of the ticket; the ticket has at most the owned count (D143) |
| Aim bots | can't be prevented by design (same as diep.io); can be found in the results later |

## 7. Game data (shared by server and client)

The rules of a battle live in JSON files in `tanio-game` (`resources/gamedata`). The client ships the same files. Every field and
every check: `game-data.md`.

| File | Content | Source |
|---|---|---|
| `version.json` | the number of this set of files | raised by hand with every change |
| `classes.json` | 31 classes in protocol order: id, name, tier, parent, cannon type (bullets or drones), base stats, stats per point, recoil, view factor, drone count and shape, barrels (position, angle, bullet size) | `docs/mobile-client/extracted/tank-classes.json`, with the Hexa Guard fix (`tank-classes.md` §7) |
| `battle.json` | exp for each battle level 1–70, skill points per level, 10 points per stat, size growth, health per level, respawn level, protection 10 s, regeneration after 5 s, kill exp 25 %, bot kill 50 %, bullet lifetime and range, contact costs and pushes | `game-data.json` and `movement-and-physics.md` §4 |
| `buffs.json` | 4 buffs with their factors | `progression.md` §2.4 |
| `shapes.json` | 3 shape types: health, exp, size, share | `client-protocol.md` §5 |
| `modes/*.json` | one file per mode (8): map size, seats, soft cap, shapes, gems, respawn times, spawn distances, bots; teams, match, dominators, guild match, Maze walls where the mode has them | §3, `game-modes.md` |
| `bot-names.json` | about 200 names for bots | new |

- The **formulas** (movement, bullet path, drones) are code, the same in Java and C#, described in `movement-and-physics.md` §10. The
  **numbers** are data.
- At the start, `GameData` reads all files and checks them (every parent exists, 31 classes, 70 levels, shares add up to 100 %, …).
  A broken file stops the start with a clear message.
- `version.json` is the `gameDataVersion` of `Welcome`, of the node status and of `GET /api/v1/config` (D112). During a release the
  nodes are updated one after the other, so for some minutes they have different versions; the lobby places a client only on a node
  with the client's version (`lobby.md` §4.1).
- player-service and lobby-service read all the same files (`GameData` of `tanio-game`), identity-service the same `version.json`
  (`game-data.md` §1).

## 8. Bots (`game-modes.md` §5) ✔ step 2c (D129, D130)

- A bot is a tank without a connection. `BotBrain` sets its move, aim and fire in every tick with the state table of
  `movement-and-physics.md` §9. Once per second it looks for a target within 30 u that a player at its place could see (the view box
  of its class): enemy tanks before shapes, the nearest first. Not a target: a tank with spawn protection, a tank without a
  connection (lost, or its player left during a fight: it can't fight back), a tank of the own team (`GameMode.enemies`). A target
  that died, was destroyed, lost its connection or left the view box (plus 6 u) starts a new search at once.
- **Honest**: the same stats, start level, exp and rules as a player; no hidden help, no persistent bonus, no equipment, the standard
  look. It doesn't see a camouflaged enemy, nor mines (step 3d). It aims at where the enemy is, not where it will be. Skill points
  follow one of four plans chosen at the join (bullets, body, speed, balanced: a weight per stat), spent within a second of a
  level-up. A class choice is a random allowed child, within a second too; a buff at random from level 60. Bots may use every class.
  **Bots take no gems** (D130): gems are a reward for players, and seven bots per human would take most of them.
- **How many** (`Bots.update`, every tick, step 13 of §5.3):

  | Rule | Value |
  |---|---|
  | Join | while the room has at least one human with a connection, fewer than `bots.fill-to` (8) tanks plus held seats, and `bots.enabled`: one bot every 2–5 s (`modes/ffa.json` `bots.joinSeconds`), the first 2–5 s after the first human. A held seat stays free for its human, so no bot has to leave when the human comes |
  | Death | the bot leaves in the same tick. `TankDeath` comes before `RosterRemove` in that packet, so the kill feed still names it. A new bot comes 2–5 s later if the room still has fewer than `fill-to` tanks |
  | Seats | bots take no seat: the seat check counts humans and held seats only. A room never has more than `seats` (20) tanks: when a human joins a full room, the bot with the lowest level leaves at once (of equal ones the newest) |
  | No humans | every bot leaves at once; then the room closes after 60 s like an empty room |
  | `bots.enabled` false | no new bot; the bots that are there leave at their next death |

- **Marking**: `RosterAdd` with account 0 and the flag "bot". Name from `bot-names.json`, not used by another tank of the room if
  one is found in 10 tries; a random tag 1000–9999.
- **No results**: a bot's life writes nothing. A human who kills a bot counts it in `botKills` and gets half the battle exp.
- **Same game for the same seed**: every chance of a bot comes from the room's random, so a test can replay a room.
- **Admin**: the switches `bots.enabled` and `bots.fill-to` (0–20) come from the lobby (D116, 2d); until then
  `tanio bots <node> on|off [fill-to]` (`administration.md` §4.6). The status shows the bots per room and per node (§10).
- **Cost**: a bot thinks in a few microseconds per tick; the search once per second looks at the tanks of the room and the shapes
  of the grid cells within 30 u.

## 9. Life results

A life ends by death, `Leave`, the end of the 30 s after a lost connection, a kick, a drain or a room error. Every ending writes a
result, so exp and gems are never lost (`client-code-flows.md` §12, rule 3).

| Field | Meaning |
|---|---|
| `lifeId` | new time-ordered UUID (D67) made by the game-server; ranking ignores a second delivery |
| `accountId`, `mode`, `node`, `roomId` | |
| `startedAt`, `endedAt` | UTC; the game day of a result is the day of `endedAt` |
| `score` | battle exp at the end, as on the screen (boards, stats) |
| `earned` | exp gained in this life = `score` − exp at the start. Rewards use this one, so the exp that a respawn keeps isn't paid twice (D117) |
| `maxLevel` | highest battle level |
| `kills`, `botKills`, `shapes`, `gems` | counters of this life. `gems` = gems picked up, not their value |
| `activeSeconds` | seconds alive and not idle |
| `endReason` | `KILLED`, `LEFT`, `DISCONNECTED`, `KICKED`, `DRAIN`, `ROOM_ERROR`, and in match rooms `MATCH_END`, `MATCH_START` |
| `killerAccountId` | empty for bots, shapes and other reasons; a mine's kill names its owner |
| `team` | 1 Blue, 2 Red, and in 4 Teams 3 Green, 4 Purple; empty without teams (steps 3c, 4d) |
| `itemsUsed` | item code → uses of equipment in this life, at most 8 codes and 255 uses each; empty if none (step 3d). player-service takes them out of the inventory (`economy-and-shop.md` §4.1) |
| `guildId` | the guild of the ticket; empty without a guild (step 3e, D155). ranking sends such a life to the lobby too (guild exp) |
| `match` | only in a final life (`MATCH_END`, step 4e, D171): `matchId`, `startedAt`, `endedAt`, `endReason` (`GOAL`, `TIME`, `FORFEIT`, `DRAIN`, a guild match also `VOID`), `winner` (0 = none), `counted`, `team`, and over all the account's lives of the match `kills`, `score` (exp earned), `seconds` (active); `qualified`, `won` (empty for a draw), `players` (how many final lives the match has, step 4f, D172); in Guild Clash also `place` (1–4, sides with as many points share one) and `teamScore` (the points of the side), none after `VOID` or `DRAIN` (step 4h, D178). A player dead or waiting at the end gets an empty life (start = end, `maxLevel` 0) with it, and from step 4f also an account that played in the match and left the room before the end (never qualified). ranking stores the match once and tells the lobby when all its final lives are in (`ranking.md` §11) |
| `friendly` | `true` in every life of a friendly guild match (a challenge, step 4g, D174), else empty: no quest and no board counts it. A guild match's final lives also have `match.guildMatchId` |

**Every result goes through the spool** (D117): one thread, every second:

```
1 take the new results from the queue → write them into a new file  spool/results-<time>.jsonl  → flush to disk
2 send the files, oldest first, to ranking: POST /internal/results (at most 100 results per call, D135; ranking takes 500)
     200 → results that ranking refused go into spool/refused/results-<time>.jsonl, then the file is deleted
     400, 413, 422 → ranking refuses the whole file: it goes into spool/refused/, the next file is sent (D128)
     other error or no answer → stop here, try again after 1, 2, 4 … 60 s
```

- There is one way for every result, so the path for "ranking is down" is the same path that runs every second, and it's tested all
  the time.
- If the game-server is killed, the files are still there and are sent at the next start. Only lives that were running at that moment
  are lost; that's why deploys drain (§4).
- A line that can't be read (the process stopped in the middle of writing: broken JSON or broken UTF-8) is skipped with an ERROR
  log; the other lines of the file are sent (step 6b). While old files are sent (ranking was down), the new results are written to
  disk after each file, so a catch-up of hours keeps nothing only in memory.
- If a file can't be written (disk full), its results stay in memory and are written first in the next second (D128).
- The status (§11) shows the files waiting and the age of the oldest one. Older than 5 minutes → an ERROR in the log every minute.
- A refused result is a bug, for example a new mode that ranking doesn't know yet. It's never deleted: after the fix, the admin moves
  the file from `spool/refused/` back to `spool/`, and it's sent again (`administration.md` §5). The status shows the number of
  refused files.

## 10. Internal API

Every call needs the header `X-Internal-Token` (`services.md` §2). nginx never forwards `/internal/**`.

**Offered by the game-server**:

| Method and path | Caller | What it does |
|---|---|---|
| `POST /internal/reservations` | lobby | `{mode, roomId?, accountIds, withAccount?}` → `{roomId, expiresAt, team?}`. Without `roomId` a new room is made. An account that has a tank or a held seat in the room needs no new seat and is taken also while draining or with the mode switched off; the room's worker decides that (D131, D132). 409 `ROOM_FULL`, `ROOM_GONE` (the room is closed), `NODE_DRAINING`, `ROOM_LIMIT`, `MODE_CLOSED`. `withAccount` (step 3b, joining a friend, `lobby.md` §10): needs `roomId` (400 without); the room must have that account's tank, else 409 `FRIEND_GONE`; the joiner may take all seats (the soft cap is the lobby's rule). In a team mode the game-server chooses the team of the accounts and names it in `team` (1 Blue, 2 Red, 3 Green, 4 Purple; left out without teams): `withAccount` → the friend's team up to all its seats, else 409 `ROOM_FULL` (also when the joiner's own tank is on the other team: a tank never changes its team); else the rules of `game-modes.md` §6 (D150, D151). **A guild match room** (step 4g, D174): `{mode: GUILD_WAR, lineup: {guildMatchId, friendly, ruleSet?, sides: [{team, guildId, accountIds}]}}` without `roomId`, `accountIds` and `withAccount` opens it (`ruleSet`, step 5c, D183: `KILLS` or `DOMINATION` in `GUILD_WAR`, `CLASH` in `GUILD_CLASH`, the mode's own without one; 400 for another) (400 for a lineup of another mode, a new room of a guild mode without one, a side per team missing (`GUILD_CLASH`: 3 or 4 sides, step 4h, D178), a team, guild or account twice, more than 20 accounts; 409 `ROOM_FULL` for a side larger than the seats of a team). Into its room come only the accounts of the lineup: a reservation with `roomId` answers with their side if all are on one (else no `team`), also while draining or with the mode off; another account: 409 `NOT_LISTED`; at its end screen: 409 `ROOM_GONE` |
| `GET /internal/status` | lobby every second, `tanio status` | node, state, game data version, players, bots, `maxRooms`, `ioDelayMs` (how far the I/O threads are behind, §5.2) (D135), `playable` (the modes this node can run), per room: mode, humans, bots, held seats, average player level, tick p99, in a team mode `teams` (per team: `team`, `humans`, `bots`, `held`; left out without teams, D150); per worker: rooms, tanks, tick p99; spool (files waiting, oldest, refused); the switches (D124) |
| `PUT /internal/switches` | lobby | `{modes, botsEnabled, botsFillTo}`, sent when the switches in the status differ (D116, D124) |
| `GET /internal/sessions` | lobby every second (D131) | every account with a tank: room, mode, connected or waiting |
| `POST /internal/kick` | lobby (admin, ban, second tank) | `{accountId, reason}` (`ADMIN`, `BANNED` or `DUPLICATE`): the life ends with `KICKED` (`LEFT` for `DUPLICATE`), the player gets `Kick` with the reason. The account's tickets for this node issued up to this second are void from now on, so an unused ticket or a held seat can't bring it back (D132). Answer `{found}` |
| `POST /internal/drain` | `tanio drain <node>` | `{minutes?}` (default `drain-minutes`; a second call only shortens it): stop taking players (§4). Answer `{state, endsAt}` |
| `GET /internal/health` | systemd checks, scripts | 200 `{status: UP, state}` while every room worker ran in the last 5 s, else 503 (D123) |

**Called by the game-server**:

| Call | When | If it fails |
|---|---|---|
| `POST <ranking>/internal/results` | every second, from the spool | the files wait (§9) |

The lobby isn't called: it asks for `status` and `sessions` every second (D131), so nothing waits for the lobby.

Example status (shortened):

```json
{"node":1,"state":"OPEN","gameDataVersion":7,"players":312,"bots":41,"maxRooms":72,"ioDelayMs":0.2,"playable":["FFA"],
 "rooms":[{"id":"1-17","mode":"FFA","humans":14,"bots":0,"held":1,"avgLevel":23,"tickP99Ms":0.4}],
 "workers":[{"number":1,"rooms":9,"tanks":120,"tickP99Ms":3.1}],
 "spool":{"files":0,"oldestSec":0,"refused":0},"switches":{"modes":["FFA"],"botsEnabled":true,"botsFillTo":8}}
```

The dominators of Domination are tanks of the room but count neither as humans nor as bots here. A match room adds
`"match":{"phase":"RUNNING","secondsLeft":512,"matchId":"…","lastWinner":0}`: the running or the last match, which
`GET /api/v1/admin/ranking/matches/{matchId}` shows (step 4e).

## 11. Settings and operations

**Settings file** (`application.yml`, secrets in `tanio.properties` of `TANIO_CONFIG_DIR`, D85):

| Setting | Default | Meaning |
|---|---|---|
| `tanio.game.node` | 1 | node number, part of the WebSocket path and the room ids |
| `tanio.game.port` | 9101 | WebSocket and `/internal/**` |
| `tanio.game.io-threads`, `tanio.game.workers` | 2, 2 | §5.2 |
| `tanio.game.native-transport` | true | Netty's epoll on Linux, Java's NIO elsewhere (Windows). false: always NIO. Measured in `load-test.md` §5 (D135) |
| `tanio.game.max-rooms` | 72 | |
| `tanio.game.drain-minutes` | 15 | |
| `tanio.game.protocol.min-version` | 1 | oldest protocol version accepted (`game-protocol.md` §3.6) |
| `tanio.game.slow-tick-warn` | 25ms | a tick of one room that takes longer is logged as WARN (at most once per 10 s per room) |
| `tanio.game.spool-dir` | `${TANIO_SPOOL_DIR:../local/spool}/game-server-<node>`; production `/var/lib/tanio/spool/game-server-<node>` | §9 |
| `tanio.ranking.url` | `http://127.0.0.1:8130,…` | the first that answers is used. The game-server never calls the lobby: the lobby polls (D131) |
| `tanio.game.ticket-secret`, `tanio.internal-token` | (secret file) | at least 32 characters; the same in lobby. Without them the server doesn't start |

**Switches that admins change while the game runs** are in lobby's `setting` table and are sent to every game-server (D116):
`mode.<MODE>.enabled` of all eight modes, `bots.enabled`, `bots.fill-to`. If the lobby is down, the game-server keeps the last
values.

**Status and logs**:

- `GET /internal/status` (§10); `tanio status` shows it for all nodes. The admin sees all rooms through the lobby
  (`administration.md` §4.5).
- Plain text logs like the other services; every line about a room names its id (D127). INFO: room opened and closed, a player
  connected and left (account, room, duration, bytes, reason). WARN: slow ticks with room id, slow players. ERROR: tick errors with
  seed and tick, unreadable spool lines, old spool files. Nothing per tick or per message.

**Deploy and restart**:

| Action | Steps |
|---|---|
| New version | `tanio drain <node>` → wait until the node is empty or `drain-minutes` passed → stop → start the new JAR. With two nodes, one after the other: players move to the other node with `/play` |
| `systemctl stop` without drain | the server ends all lives with `DRAIN`, writes the results, and exits within 10 s: rooms 3 s, workers 1 s together, the spool thread 1 s (a file is deleted only after ranking took it, so nothing is lost), the port 3 s (D128) |
| Start fails (the port is taken) | what has started is stopped again and the process ends with an error, so systemd sees the failure. Worker and timer threads are daemon threads (D128) |
| Crash or `kill -9` | the running lives are lost; the spool files are sent after the restart. Players call `/play` again |

## 12. Tests and load test

| Test | What it proves |
|---|---|
| Formulas (no network) | top speed 11.0 u/s for Simple, 28.1 u after 3 s, the bullet distance formula, exact fire rate with the left-over time, recoil per class, the battle exp curve, 60 skill points, respawn levels, stat formula with bonus and buff |
| Collisions | a fast bullet never jumps over a target; a contact does damage once; penetration costs; push |
| Rooms | a world with a fixed seed and scripted inputs: one tank shoots another until it dies → kill credit, exp, `LifeEnd`, result. The same seed and inputs give the same world |
| Protocol | every message written and read again; the test vectors (`game-protocol.md` §12) |
| Connections | a real Netty server on a free port and a Java WebSocket client: `Hello`, wrong tickets, takeover (alive and dead), `Leave` in a fight, limits, idle kick, slow player by `lastTick` |
| Spool | ranking down for a minute: nothing lost, nothing twice; a broken line |
| Drain | lives end with `DRAIN`, results arrive |
| End to end, through nginx | login → `/play` → play → die → exp and gems in player-service, the life on the boards |

**Load test** (step 2f, project `backend/loadtest`, never deployed): `load-test.md` (D135). A Java program with Netty plays like
2,000 phones (login, `/play`, WebSocket, an `Input` every 50 ms, respawn, leave and come back), reads the status of both nodes, and
at the end checks every life against `life_result`. Targets: D119, `architecture.md` §7.
