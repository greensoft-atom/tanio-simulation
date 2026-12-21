# Realtime Server, Rooms and World

Status: **DESIGN v3.2** (adds closed rooms for guild matches). The numbers below are starting values: every one of them is in config, and
they'll be tuned with the load test and playtests. Modes: `game-modes.md`. Tickets and placement:
`lobby.md` §4.

## 1. Transport

- **WebSocket over nginx's http module** (D6). Binary frames only. One frame per server tick per
  player carries the snapshot plus all events for that tick.
- Client → server: inputs at 20 Hz plus occasional commands. Server → client: 20 Hz.
- `ws://` (D15, D16). The realtime channel carries no secrets: the join ticket is short-lived,
  single-use and bound to a node. `wss://` can be enabled later in config (the client will be on Unity
  2019 / .NET 4.x, which supports TLS 1.2).
- nginx: `proxy_http_version 1.1`, `Upgrade`/`Connection` headers, `proxy_read_timeout 60s`, and
  `proxy_buffering off` for `/ws/`. The app pings every 10 s.

## 2. Protocol (summary; the full spec is a Phase 1 deliverable)

### Traffic optimization (D17)

The original SFS2X protocol sent one message per event per recipient, with string keys inside every
message. A position update was about **100 bytes** (`"CLIENT.UPDATE_PLAYER_POSITION"`, `"POSX"`,
`"POSZ"`, `"ROTY"`, type tags, and so on), sent 10 times a second for each pair of players.

Our protocol:

| Technique | Effect |
|---|---|
| Binary, numeric message types, no field names | ~100 B → ~9 B per tank update |
| **One frame per tick per player** (snapshot + all events batched) | one WebSocket/TCP frame instead of dozens |
| **Delta snapshots** against the last snapshot sent to that player (TCP guarantees order, so no ack is needed): only changed entities and fields, with a per-entity bitmask | an idle or straight-moving world costs almost nothing |
| Quantization: position int16 (~0.006 u), small deltas as int8, angle u8, HP u8 % | half the bytes or less |
| AOI: only entities inside the camera's view box + hysteresis | sends 10–15 tanks instead of 20–24 |
| Bullets as spawn/end events; the client simulates the flight | no per-tick bullet data |
| Drones as a bit mask of the living ones; the client moves them (D90) | no per-tick drone data; 14 positions would be about 1.7 KB/s per visible tank |
| Static things (shapes, gems, walls) sent only when they enter the view or change | |
| Client inputs sent **only when changed** (plus a 5 Hz keepalive) | uplink ~0.3–1 KB/s |

Estimate: **2–4 KB/s downlink per player** in a busy fight, so 2,000 CCU ≈ 4–8 MB/s egress. That's
about 5–10× less than a naive per-event protocol. Full snapshots are sent on join and resume, and
every 5 s as a safety resync.

Encoding: a hand-written compact binary codec, little-endian (cheap for both Java and C#), with no
codegen and no dependencies on either side.
Frame = `u8 msgType` + body. A server frame bundles several messages: `u8 count` + messages.

Positions are quantized to int16 over the map range (±200 → step ≈ 0.006). Angles are u8 or u16.
HP is u8 (percent). Entity ids are u16, assigned by the server and unique within a room.

| Direction | Message | Content |
|---|---|---|
| C→S | `Hello` | protocolVersion, ticket |
| C→S | `Resume` | resumeToken, lastAckTick |
| C→S | `Input` (20 Hz) | seq, moveX, moveZ (i8 each), aimAngle (u16), buttons (fire, autoFire) |
| C→S | `ChooseUpgrade` | tank class id (validated against the class tree and level) |
| C→S | `AddStatPoint` | stat type (0–7, `UpgradeType`) |
| C→S | `ChooseBuff` | buff id |
| C→S | `Respawn` | — |
| C→S | `Ping` | clientTime |
| C→S | `QuickChat` / `Emote` | channel (room/team), phraseId / emoteId (rate-limited) |
| C→S | `UseItem` | loadout slot (0–3); the server checks count, cooldown and per-life limits (`economy-and-shop.md` §4.1) |
| C→S | `GuildCommand` | commandId, optional ping x/z; only leader/vice (from the ticket), 1 per 3 s (`guild.md` §4) |
| S→C | `Welcome` | yourEntityId, roomId, tick, map size, resumeToken, server time |
| S→C | `Snapshot` (20 Hz) | tick, lastProcessedInputSeq, own full state, visible tanks [id, x, z, rot, hp%, flags (one of them: firing)] |
| S→C | `DroneState` | tank id, alive drones (one bit per place on the ring, 10 or 14), Bullet Speed. Sent only on change; with `EntityEnter` once also the current drone positions. The client moves the drones itself from aim and firing (`movement-and-physics.md` §10); the server decides the hits (D90) |
| S→C | `EntityEnter` / `EntityLeave` | full descriptor (name, skin, class, stars, team, bot flag, …) for AOI enter / id |
| S→C | `Volley` / `BulletEnd` | owner, first bullet id, x, z, aim angle, bullet speed / id. One message for all barrels of a shot: the client derives each bullet from the class's barrel data (`tank-classes.md` §8). The client simulates the straight flight itself; the server is authoritative for hits |
| S→C | `ShapeState` | id, type, x, z, hp%; sent on AOI enter and on change |
| S→C | `GemState` | id, x, z; on AOI enter and on change |
| S→C | `Damage` | target, source, amount, knockback direction (for hit effects) |
| S→C | `Death` | victim, killer, score; for the victim also a life summary (score, kills, gems, time) |
| S→C | `ProgressUpdate` | exp, level, unspent stat points, available classes (children of the current class that are **unlocked on the account**), buffs |
| S→C | `Leaderboard` (1 Hz) | top 10 in the room: name, score |
| S→C | `QuickChat` / `Emote` | from entityId, channel, id |
| S→C | `ModeState` | mode-specific: team scores, dominator owners, Tag team sizes, match timer; guild modes: guild name and tag per side, kills or points, warm-up and overtime |
| S→C | `ItemState` | your slots: counts left, cooldowns, active effects (camouflage, scope) with time left |
| S→C | `MineState` | id, owner, x, z, armed / exploded; sent **only** to the owner, teammates and players with an active scope in range |
| S→C | `GuildCommand` | from entityId, commandId, ping x/z (only to same-guild players on the same team) |
| S→C | `Pong` / `Kick` / `Error` | |

**Visibility filter (D38)**: before AOI, each viewer gets only the entities it may see. A
camouflaged enemy tank and enemy mines are skipped unless the viewer has an active Detection Scope
within range. If something becomes hidden, an `EntityLeave` is sent. The data is never sent and
then hidden by the client, so a modified client can't reveal it.

Client model: predict your own tank's movement from inputs and reconcile using
`lastProcessedInputSeq`. Interpolate other entities about 100 ms behind. Show bullets from
`Volley` with local straight-line flight.

## 3. Room sizing for 2,000 CCU (FFA reference; per-mode sizes in `game-modes.md`)

| Parameter | Value | Reasoning |
|---|---|---|
| Map | 400 × 400 (±200) | the client's multiplayer arena (`floorSize 400`); walls and art already exist |
| **Max players per room** | **20** | about 8,000 u² per player keeps fights frequent on a phone screen. O(n²) interaction cost stays small; the leaderboard stays meaningful |
| Matchmaking soft cap | 18 | leaves slots for reconnects |
| **Shapes per room** | **400**: 240 cubes, 100 pyramids, 60 icospheres (60/25/15 %) | the original single-player has 1 per 250 u² (1,000 on 500 × 500). 400 is 1 per 400 u²: about 11 on the screen instead of 18, so there's competition but no starvation. They stand still and cost almost no traffic (D63) |
| Shape respawn | instantly, at a random free position ≥ 3 u from other entities and ≥ 15 u from any tank | no pop-ins on top of players |
| **Gems (diamonds) per room** | **12** | each one is worth **5 blue gems** in the wallet (D29, D82). With up to 18 players that's about 1 gem per minute and player (estimate), so about 300 blue per hour |
| Gem respawn | 10–20 s after pickup, random free position | |
| Per-account gem cap | 300 blue (60 gems) per game day from pickups **(default)** | protects the economy from farming. player-service applies it, the room doesn't know it |
| **Rooms at peak** | about **118 rooms** for the mode mix in `game-modes.md` §3; capacity **144 rooms** | 2 game-server processes × 72 rooms max |
| Tick rate | 20 Hz (50 ms) | enough for this pace of game; snapshots are sent every tick |
| AOI (view area) | a box around the tank: left/right ±66 u, ahead 34 u, behind 25 u; removed 6 u farther out | matches the client camera on a 19.5:9 phone; about half the area of a circle with the same corners. Sniper classes ×1.08 / 1.17 / 1.37 (`movement-and-physics.md` §8, §10) |

Bandwidth: see the traffic optimization table in §2 (≈2–4 KB/s per player downlink).
CPU: about 118 rooms × 20 ticks/s, each tick an estimated 0.1–0.3 ms with spatial hashing, which is
under one core for simulation. Netty I/O and encoding take most of the rest. A host with 4–8 cores
has a lot of headroom.

## 4. Room lifecycle and placement

```
CREATED → OPEN (accepting) → FULL ⇄ OPEN → DRAINING (no joins) → CLOSED
```

- **Placement** is decided by the lobby matchmaker (`lobby.md` §4) through `POST /internal/rooms/reserve`.
  The game-server only checks capacity and team rules, holds the seats for 30 s, and creates rooms on
  request. Keep 1 pre-warmed empty room per enabled mode per process (not for guild modes: their rooms are created on demand).
- A room that has been empty for 60 s closes; the pre-warm rule then applies.
- **Closed rooms** (guild matches): the reserve call carries the guildMatchId, rule set, both squads, start
  level and stat policy. Only listed accounts may join, their seats are held until the match ends, and
  the room closes after one match (`guild-battles.md` §7).
- **Connection lost (default)**: the tank stays in the room for 30 s, stands still, doesn't fire and can be hit. `Resume`
  within that time continues the life. After it, or when the player leaves by choice, the life ends with reason `LEFT`, and
  its exp and gems are saved like after a death. The original lost them (`client-code-flows.md` §4).
- **Drain** (deploy or admin): the process stops accepting tickets. Rooms play on until empty or for
  up to 15 min. Then remaining lives are ended and their rewards are written.
- Room ids are unique per process (`nodeId-seq`). Room state lives only in its game-server.

## 5. Room implementation

```
Netty event loops (I/O only)
  WebSocket frame → decode → validate shape/size → session.rateLimiter → room.inbox.offer(cmd)

RoomWorker threads (count = CPU cores, each pinned to a fixed set of rooms)
  every 50 ms, for each room it owns:
    room.tick():
      1 drain inbox (bounded, max K commands per session per tick)
      2 apply inputs → tank intents
      3 systems in fixed order:
          Movement (accel, friction, wall clamp, knockback)
          Weapons (reload timers, spawn bullets/drones from class definitions)
          Projectiles (advance, lifetime, penetration)
          Collision (spatial hash, 16 u cells): bullet↔tank/shape/bullet/drone, tank↔tank/shape/gem
          Damage & Death (HP, regen, protection, kill credit, score)
          Items (Level Up, mines arm/trigger, camouflage/scope timers)
          Progression (exp → level → stat points / class unlocks / buffs)
          Spawner (shape & gem respawn)
      4 AOI + build per-session outbound frame
      5 channel.write(frame) (skip the snapshot if the channel isn't writable; events stay queued up
        to a limit, after which the session is disconnected)
      6 emit LifeResults → RewardWriter queue
```

Classes: `RoomManager`, `Room`, `RoomWorker`, `World` (entity stores with arrays/maps per type),
`SpatialHash`, one class per system (`MovementSystem`, …), `Session`, `AoiTracker`,
`OutboundFrameBuilder`, `RewardWriter`, `RewardSpool`.

Movement, bullet flight, contact and collision rules: `movement-and-physics.md` §10. Classes and firing: `tank-classes.md` §8.

Rules:
- All room state is touched only by its RoomWorker thread, so there are no locks in game code.
- Game data (stats, classes, exp curve) is immutable and shared read-only by all rooms.
- A `Random` per room with a logged seed, so bugs can be replayed.
- Each tick runs inside try/catch. 3 consecutive failures shut the room down.
- Tick time is measured. If p99 > 40 ms, log it and stop placing new players in that worker's rooms.

## 6. Server authority and anti-cheat (D5)

With the server simulating everything, most cheats aren't possible: the client can't send
positions, damage, hits, exp or deaths. What remains to enforce:

| Concern | Measure |
|---|---|
| Input flooding | at most 30 inputs/s and 5 commands/s per session; extra messages are dropped; sustained abuse leads to a kick |
| Malformed or oversized frames | max frame 1 KB inbound; decode errors close the session |
| Speed / fire-rate hacks | impossible: speed and reload come from server stats |
| Illegal upgrades | class/stat/buff choices are checked against the level, unspent points, the class tree and the account's unlocked classes |
| Item abuse | item counts come from the signed ticket; uses are limited per life/match with cooldowns; uses are reported in the result and debited by player-service |
| Wallhack for hidden things | impossible: camouflaged tanks and mines aren't sent to players who can't see them |
| Aim bots | can't be prevented by design (same as diep.io); can be detected statistically later |
| Ticket replay | single-use nonce, 60 s expiry, bound to the node |
| Reward fraud | rewards are computed only on the server from the life's actual events; idempotent by lifeId; per-day caps |
| Multi-account farming | rate limits on guest account creation per IP/device; admin ban |

## 7. Game data (shared by server and client)

The server needs the exact rules that currently live in the client assets:

The values are already extracted: `tank-classes.json` and `game-data.json` in `docs/mobile-client/extracted/`.

- tank class tree: 31 classes in 4 tiers with stats and barrels (`tank-classes.md`, extracted to
  `docs/mobile-client/extracted/tank-classes.json`; with the Hexa Guard parent fix)
- 8 upgrade stats × levels (`UpgradeType`, `UpgradeStats`)
- buffs (`BuffInfo`: damage/health/speed/heal values)
- exp curve (`GameController.GetTotalExpForLevel`), max level 70
- shapes: HP 10/20/100, exp 10/25/150
- 50 skins (cosmetic catalog, D55)
- equipment rules (Level Up, Mine, Camouflage Net, Detection Scope)

Phase 0 extracts these into versioned JSON files in `tanio-common` (`resources/gamedata`). The client build ships the
same files, and `Welcome` carries a game-data version so a mismatch is detected.
