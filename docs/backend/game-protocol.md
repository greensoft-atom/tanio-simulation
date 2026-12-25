# Game Protocol (WebSocket, binary)

Status: **v1.10** (2026-12-25, R31–R35, R43, D113–D115, D120, D125, D128, D130, D135, D170, D171, D173, D174, D176–D178, D183),
protocol version **1**, built in `tanio-game` (step 2a) and served by the game-server (step 2b); the C# client library
(`csharp-client.md`) reads and writes it. This is the contract between the game-server and the client: the
client team builds against this page. How the server works inside: `realtime-and-rooms.md`. Game rules: `tank-classes.md`,
`movement-and-physics.md`, `progression.md` §2, the numbers: `game-data.md`. The old SFS2X protocol (`client-protocol.md`) is only a
reference for game rules.

## 1. Overview

| Item | Rule |
|---|---|
| Connection | one WebSocket per player: `ws://<server>/ws/game/<node>`. The lobby gives the path (`POST /api/v1/play`, `lobby.md` §4) |
| Frames | **binary only**. One WebSocket frame = one **packet** = one or more **messages** |
| Rate | the server runs **20 ticks per second** (50 ms) and sends **one packet per tick**. The client sends **one `Input` per step** of 50 ms |
| Byte order | little-endian everywhere |
| Compression | none. The packets are small and already compact; deflate would cost CPU on every packet |
| Authority | the server decides everything: movement, hits, damage, deaths, exp, levels, classes, pickups (D5). The client sends inputs and choices |
| Version | `protocolVersion` = 1, sent in `Hello`. Rules for changes: §3.6 |

## 2. Connection

```
 client                               lobby-service                      game-server <node>
   │ POST /api/v1/play {mode} ──────────▶ choose room, reserve seat ──────▶ POST /internal/reservations
   │ ◀──────── {wsPath, ticket, expiresAt}   (ticket valid 30 s, single use)
   │ WebSocket ws://<server><wsPath> ─────────────────────────────────────▶
   │ Hello {version, ticket, clientVersion} ──────────────────────────────▶ check ticket
   │ ◀────────────────────────────── Welcome + full state (one packet); the tank is alive and protected
   │ Input every 50 ms ───────────────────────────────────────────────────▶
   │ ◀────────────────────────────── a tick packet every 50 ms
   │   …  the tank dies: ◀ LifeEnd (summary), others get TankDeath
   │ Respawn ─────────────────────────────────────────────────────────────▶ ◀ LifeStart
   │ Leave ───────────────────────────────────────────────────────────────▶ the life ends, the server closes
```

| Situation | What happens |
|---|---|
| No `Hello` within 5 s | `Kick PROTOCOL_ERROR`, then the server closes the connection |
| Ticket wrong, too old, used, for another node | `Refused` with a code (§10), then close |
| The connection is lost | the tank stays in the room for **30 s**: it stands still, doesn't fire and can be hit. To come back, the client calls `POST /api/v1/play` again: the lobby sends a player who still has a tank to the same room, and the new connection takes the tank over. After 30 s the life ends (`DISCONNECTED`) with exp and gems saved |
| The same account connects again (second phone, app restart) | the new connection takes over the tank, alive or dead. The old one gets `Kick DUPLICATE`. Every connection starts its input numbers at 0 (§8.1) |
| `Leave` during a fight | the connection closes at once. If the tank took damage from a tank in the last 10 s, it stays like after a lost connection until 10 s pass without damage; then the life ends with `LEFT`. So leaving doesn't save a tank from a kill |
| Nothing received for 10 s | the server closes the connection; then the 30 s of a lost connection begin (an app in the background) |
| The server stops (deploy) | `Notice` some minutes before, then `Kick SERVER_STOP`. The life ends with exp and gems saved. The client calls `/play` again |

There's no resume message in version 1: a reconnect is a normal join with a new ticket. One way in is simpler to build and test,
and no token that could take over a tank travels over `ws://`. Type `0x02` is kept free for it.

## 3. Encoding

### 3.1 Packet and message

```
packet  = message, message, …            (until the end of the WebSocket frame)
message = u8 type │ vu length │ body (length bytes)
```

- **Unknown type**: skip `length` bytes. So the server can add messages without breaking older clients.
- **Body longer than expected**: read your fields, ignore the rest. New fields are only ever added at the end.
- **Body shorter than expected**, or a broken varint: protocol error. The server closes with `Kick PROTOCOL_ERROR`; the client
  should log it and go back to the menu.
- Lists inside a message start with `vu n` (count), unless the table says `u8 n`.
- Each item of `RosterAdd` and `TankEnter` starts with `vu size` (the bytes of the item after this number). A client reads the
  fields it knows and skips to the next item, so fields can be added at the end of an item (§3.6).

### 3.2 Types

| Type | Bytes | Meaning |
|---|---|---|
| `u8`, `i8` | 1 | unsigned / signed |
| `u16`, `i16` | 2 | little-endian |
| `u32` | 4 | little-endian |
| `f32` | 4 | IEEE 754 float, little-endian |
| `vu` | 1–5 | unsigned varint (LEB128): 7 bits per byte, low bits first, high bit = more bytes follow. Values up to 2³² − 1 |
| `str` | vu + n | `vu` byte length, then UTF-8. Empty = `00` |
| `bytes16` | 16 | raw bytes |

### 3.3 Game values

| Name | Encoding | Range and step |
|---|---|---|
| `pos` | `i16 x`, `i16 z`, unit **1/64 u** (value = round(x × 64)) | ±511.98 u, step 0.016 u. Maps are at most ±240 |
| `ang16` | `u16`, 65,536 = 360° | step 0.0055°. Aim of inputs and volleys |
| `ang8` | `u8`, 256 = 360° | step 1.4°. Turret of other tanks (only for drawing) |
| `frac8` | `u8`, 0 = 0 %, 255 = 100 % | health bars. A living thing is never sent as 0 |
| `speed16` | `u16`, unit 1/256 u/s | 0–255.99 u/s. Bullet and drone speed |

**Coordinates**: x to the right, z up on the screen, (0, 0) in the centre of the map. **Angles** turn clockwise from up (+z): the
direction of angle a is `(sin a, cos a)`. This is the convention of `movement-and-physics.md`.

### 3.4 The server rounds first, then simulates

Values that the client uses to simulate (volley origin, aim, bullet speed) are **rounded to the wire format before the server uses
them**. So the client gets exactly the numbers that the server simulates, and the bullets on the screen fly the same line as on the
server. Values only for drawing (positions of other tanks, turret angle, health bars) are rounded only for sending.

### 3.5 Ids

Every kind of thing has its own ids, valid inside one room:

| Kind | Type | Rule |
|---|---|---|
| Tank (player or bot) | `u8`, 1–255 | 0 = none. Given in turn (the next free id after the last one given), and never an id that was freed less than 5 s ago. So a late message never points to a new tank |
| Shape | `u16` | a fixed slot. A destroyed shape comes back with the same id at another place |
| Gem | `u8` | a fixed slot, like shapes |
| Bullet | `u16` | counted up per room, wraps at 65,536. A volley uses consecutive ids. Bullets live at most 5 s, so ids never clash |
| Tank class | `u8`, 0–30 | the position in `gamedata/classes.json` (`tank-classes.md` §3, column `#`) |
| Stat | `u8`, 0–7 | Max Health, Health Regen, Body Damage, Bullet Speed, Bullet Damage, Reload, Movement Speed, Penetration |
| Buff | `u8`, 0–3 | Frenzy, Agility, Protection, Medication (`progression.md` §2.4); 255 = none |
| Mode | `u8` | 1 FFA, 2 Teams2 (2 Teams), 3 Teams4 (4 Teams), 4 Tag, 5 Maze, 6 Domination, 7 Guild War, 8 Guild Clash |
| Team | `u8` | 0 = none (modes without teams), 1 Blue, 2 Red; 4 Teams also 3 Green, 4 Purple. Colours: `client-assets.md` §4 (D65) |
| Phrase, emote | `u16` | the ids of the lobby's catalog (`lobby.md` §9). The game-server passes on any id above 0; the client ignores an id it doesn't know |
| Item (equipment) | `u8`, 1–4 | 1 Level Up, 2 Mine, 3 Camouflage Net, 4 Detection Scope: the item codes `LEVEL_UP`, `MINE`, `CAMO_NET`, `SCOPE` of the shop (`economy-and-shop.md` §4.1) |
| Mine | `u16`, 1–65,535 | counted up per room, then 1 again. A mine lives at most 90 s, so ids never clash |

### 3.6 Compatibility

- **Same protocol version** for these additions, because old clients skip or ignore them (§3.1):
  - new message types;
  - new fields at the end of a message, or at the end of a `RosterAdd` or `TankEnter` item;
  - new bits of the `SelfState` mask above the known ones (fields come in bit order, so an old client stops after its own fields);
  - new `TankUpdate` fields inside the extension of bit 7 (§6.1).
- Any other change (a field changes its type, meaning or place): **new protocol version**. The server accepts a range of versions
  (setting `tanio.game.protocol.min-version`, today 1–1), so old and new clients can play together during a release.
- Game data (classes, levels, …) has its own version. The client sends it to `POST /api/v1/play`, and the lobby places it only on a
  game-server with the same version (`lobby.md` §4.1), so the nodes can be updated one after the other. `Welcome.gameDataVersion`
  is checked again; if it differs, the client asks for an update. `GET /api/v1/config` returns the version of the server (D112).

## 4. Client → server

| Type | Name | Body | Rules |
|---|---|---|---|
| `0x01` | **Hello** | `u16 protocolVersion`, `str ticket` (≤ 2,048 bytes), `str clientVersion` (≤ 16) | first message of every connection |
| `0x02` | reserved | | for a resume message later (§2) |
| `0x03` | **Input** | `u16 seq`, `u16 lastTick`, `i8 moveX`, `i8 moveZ`, `u16 aim` (ang16), `u8 buttons` | one per client step, 20 per second (§8). `seq` starts at 0 on every connection, + 1 per step, wraps. `lastTick` = the low 16 bits of the newest `Tick.tick` received; it tells the server how far behind the client is (§9). Move = (moveX, moveZ) / 127: direction × strength, longer than 1 counts as 1. Buttons: bit 0 = fire |
| `0x04` | **AddStat** | `u8 stat`, `u8 count` | spend up to `count` skill points (1–60) on one stat, as many as are free and fit |
| `0x05` | **ChooseClass** | `u8 classId` | only a class from `SelfState.classChoice` |
| `0x06` | **ChooseBuff** | `u8 buffId` | only when `SelfState.canChooseBuff` = 1 |
| `0x07` | **Respawn** | — | only while dead. A new life starts at the respawn level; sooner than `LifeEnd.respawnSeconds` after the death (Guild War: 5 s) it waits until then |
| `0x08` | **Leave** | — | ends the life (reason `LEFT`, exp and gems are saved; during a fight a bit later, §2), then the server closes |
| `0x09` | **Ping** | `u32 clientTime` | any client clock in ms; at most 2 per second |
| `0x0A` | **Resync** | — | the client found a tank, shape or gem id that it doesn't know (a bug). The server sends `ViewReset`, the whole roster and the full view. At most 1 per 5 s. An unknown bullet id isn't a bug (§9) |
| `0x11` | **QuickChat** | `u8 channel` (0 room, 1 team), `u16 phraseId` | a phrase of the catalog to everyone in the room, or only to the own team (only in a team mode; else dropped). Phrase 0 is dropped |
| `0x12` | **Emote** | `u16 emoteId` | an emote of the catalog over the own tank, to everyone in the room. Emote 0 is dropped |
| `0x10` | **UseItem** | `u8 item` | one use of a piece of equipment of the ticket (§6.2 bit 8, `economy-and-shop.md` §4.1): only alive, with a use left, after the cooldown and when its own rule allows it |
| `0x13` | **GuildCommand** | `u8 commandId`, `u8 flags` (bit 0 = with a point), `pos point` (0, 0 without one) | a battle command of the catalog (`commands`, `lobby.md` §9) to the members of the own guild on the own team (`guild.md` §4, D173). Only in a team mode and only from a guild's leader or vice (the role of the ticket); else dropped. Command 0 is dropped; a point outside the map is moved to its edge |
| `0x14`–`0x1F` | reserved | | |

A command that isn't allowed at this moment (class not offered, no point left, dead, …) is ignored. The client learns the real state
from `SelfState`.

## 5. Server → client

### 5.1 Connection and room

| Type | Name | Body | Sent to, when |
|---|---|---|---|
| `0x40` | **Welcome** | `u16 protocolVersion`, `u8 tickRate`, `u32 tick`, `u8 mode`, `u16 mapHalfSize`, `str roomId`, `u8 yourTankId`, `u8 graceSeconds`, `u32 gameDataVersion`, `u32 unlockedClasses` (bit n = class n unlocked on the account), `u8 team` (your team, 0 = none), `u8 n`, n × {`u8 team`, `pos min`, `pos max`} (the bases of a team mode, `game-modes.md` §6, §7: 2 in 2 Teams, 4 in 4 Teams; n = 0 without teams. In Tag, mode 4, they are only where the teams spawn: no base defense, shots pass, §10) | you, after `Hello`. The same packet has the full state (§7) |
| `0x41` | **Refused** | `u8 code`, `str text` | you; then the server closes (§10) |
| `0x42` | **Kick** | `u8 reason`, `str text` | you; then the server closes (§10) |
| `0x43` | **Tick** | `u32 tick`, `u16 ackSeq` | first message of every tick packet. `ackSeq` = the last `Input` of this connection used for your tank; 65,535 before the first one (§8.1) |
| `0x44` | **Pong** | `u32 clientTime` | answer to `Ping`, in the next tick packet |
| `0x45` | **Notice** | `u8 kind`, `u16 seconds` | everyone. Kind 1 = the server stops in `seconds`. The client shows its own text |
| `0x46` | **ViewReset** | — | you: forget the roster and all tanks, shapes, gems, mines, bullets and drones of the view. `RosterAdd` of every tank and the full view follow in the same packet (D128) |
| `0x47` | **Walls** | `u8 cellSize` (u), `u8 cols`, `u8 rows`, ⌈cols × rows / 8⌉ bytes: bit i % 8 of byte i / 8 is 1 if cell i = row × cols + col is a wall; rows from the top of the map (+z) down, each from the left (−x); the grid covers the whole map | Maze only (mode 5, `game-modes.md` §11, D177): you, in the Welcome packet right after `Welcome`. Walls never change in a room. Tanks are pushed out of them (`movement-and-physics.md` §10, rule 19), shots end at them |
| `0x48` | **RosterAdd** | `vu n`, n × {`vu size`, `u8 tankId`, `u32 accountId` (0 = bot), `str nickname`, `u16 tag`, `u8 flags` (bit 0 = bot, bit 1 = dominator: flags 3, `game-modes.md` §8), `u8 team` (0 = none), `u8 stars`, `str avatar`, `str cannonShape`, `str skin`, `str guildTag`} | everyone in the room, when a tank joins. Looks are item codes; empty = the standard look. `guildTag` (step 3e, D155): shown as `[TAG]`, empty without a guild and for bots; it stays until the tank leaves |
| `0x49` | **RosterRemove** | `vu n`, n × `u8 tankId` | everyone, when a tank leaves the room. Always last in the packet (§7) |
| `0x4A` | **Leaderboard** | `u8 n` (≤ 10), n × {`u8 tankId`, `vu score`}, `u8 myRank` (0 = dead), `vu myScore` | everyone, once per second. Bots are included |
| `0x73` | **ModeState** | `u8 phase` (0 `WAITING`, 1 `RUNNING`, 2 `INTERMISSION`, 3 `WARMUP`, 4 `OVERTIME`), `u16 secondsLeft` (to the time limit; in overtime to its end; in the warm-up to the start; in the intermission to the next match or, in a guild match, to the end of the room; 0 while waiting), `u8 minHumans`, `u8 lastWinner` (team of the last match; 0 = a draw, no winner, no match yet), `u8 n`, n × {`u8 team`, `u8 humans` (connected), `u16 score` (Domination and Guild War by `DOMINATION`: dominators held; Guild War: kills; Guild Clash: points)}, the teams in order (Guild Clash: only the sides of the match, 3 or 4), `u8 m`, m × {`u8 tankId`, `u8 team`} (the dominators and who holds each, 0 = neutral; Guild Clash: the centre; Guild War by `DOMINATION`: three, D183; m = 0 in other modes), `u16 goal` (the score that wins: Guild War the kills, 5 v 5: 30; Guild Clash 100 points; 0 in Domination and Guild War by `DOMINATION`) | match rooms only (Domination, D171; Guild War, D174; Guild Clash, D178), everyone: in the Welcome packet and in every tick in which it changed, so every second while a clock runs |
| `0x4B` | **TankDeath** | `u8 victimId`, `u8 killerKind` (0 none, 1 tank, 2 shape, 3 base, 4 mine), `u8 killerTankId` | everyone in the room (kill feed) |
| `0x74` | **Chat** | `u8 tankId`, `u8 channel` (0 room, 1 team), `u16 phraseId` | a `QuickChat`: room channel to everyone, team channel only to the speaker's team (the speaker too) |
| `0x75` | **TankEmote** | `u8 tankId`, `u16 emoteId` | an `Emote`, to everyone in the room (the sender too) |
| `0x76` | **GuildOrder** | `u8 tankId`, `u8 commandId`, `u8 flags` (bit 0 = with a point), `pos point` | a `GuildCommand`, to the players of the sender's guild on the sender's team (the sender too). The client shows the command's text over the tank, and with a point a mark on the map and the minimap |
| `0x77` | **TeamChange** | `vu n`, n × {`u8 tankId`, `u8 team`} | Tag (`game-modes.md` §10, D176): tanks that are on another team now, your own too: a tank killed by the other team (in the tick of its `TankDeath`), or the teams dealt again when a match starts. To everyone in the room. The roster of a `Welcome` or `ViewReset` has the teams of now |

The roster goes to everyone, because the leaderboard shows names of tanks that you don't see. **The kill** belongs to the tank
whose bullet, drone or body did the damage that killed; it gets the kill exp and counts the kill. A tank killed by a shape or by an
enemy base (killerKind 3, 2 Teams) has no killer. A mine's kill (killerKind 4) names the mine's owner; like a bullet, it gives the
kill exp only if the owner is still alive in the life that dropped the mine. The game-server knows no blocks: the client hides
`Chat`, `TankEmote` and `GuildOrder` of players it blocked (`lobby.md` §9).

### 5.2 Your own tank

| Type | Name | Body | When |
|---|---|---|---|
| `0x50` | **SelfMotion** | `f32 x`, `f32 z`, `f32 vx`, `f32 vz`, `u16 fireClock` | every tick while alive: the state after the input `ackSeq` (§8). `fireClock` = ms collected toward the next volley (or drone), rounded down. It stops at the reload time while the tank doesn't fire, so the first shot comes at once |
| `0x51` | **SelfState** | `u16 mask`, then the fields of §6.2 | on every change |
| `0x52` | **LifeStart** | `u8 startLevel` | your tank is alive: after `Respawn`, and in the `Welcome` packet if the tank is alive |
| `0x53` | **LifeEnd** | `u8 reason`, `u8 killerKind`, `u8 killerTankId`, `vu score`, `vu earned`, `u16 kills`, `u16 botKills`, `u16 shapes`, `u16 gems`, `u32 activeSeconds`, `u8 maxLevel`, `u8 respawnLevel`, `u8 respawnSeconds` (after so many seconds `Respawn` starts the next life: what is left of the delay, also in the Welcome after a reconnect; Guild War up to 5, else 0; 0 at a match end) | your life ended. The numbers are those of the result (`realtime-and-rooms.md` §9) |
| `0x54` | **SelfVolley** | `u16 seq`, `u16 firstBulletId`, `pos origin`, `ang16 aim`, `speed16 speed` | your tank fired in the step of input `seq`. Like `Volley` (§5.3) |

`score` = battle exp at the end of the life, as shown on the screen. `earned` = exp gained in this life (score minus the start exp).

Your own tank is never in `TankEnter`, `TankUpdate` or `TankLeave`: the `Self…` messages describe it. Its drones come in `Drones`
with your own tank id: with positions at `LifeStart`, then on every change.

### 5.3 What you see (view)

| Type | Name | Body | When |
|---|---|---|---|
| `0x58` | **TankEnter** | `vu n`, n × {`vu size`, `u8 id`, `pos`, `ang8 aim`, `u8 classId`, `u8 level`, `frac8 health`, `u8 flags`} | a tank comes into your view, or spawns there. Flags: bit 0 protected, bit 1 firing, bit 2 camouflaged (a teammate's, or seen with a Detection Scope) |
| `0x59` | **TankUpdate** | `vu n`, n × {`u8 id`, `u8 mask`, fields of §6.1} | every tick, only tanks that changed |
| `0x5A` | **TankLeave** | `vu n`, n × `u8 id` | out of view, dead, or left the room |
| `0x5B` | **Drones** | `u8 tankId`, `u16 alive` (bit i = place i on the ring), `speed16 speed`, `u8 n`, n × {`i8 dx`, `i8 dz`} | drone tanks only (D90), your own included: on enter with the positions of the living drones (unit 1/4 u, relative to the tank, in bit order); on a change of `alive` or speed with n = 0 |
| `0x60` | **Volley** | `u8 tankId`, `u8 classId`, `u8 level`, `u16 firstBulletId`, `pos origin`, `ang16 aim`, `speed16 speed` | a tank fired. One bullet per barrel, in barrel order, ids `firstBulletId + i`. Class and level give the barrels, the bullet size and the range, also for a shooter outside your view. The volley starts at the tick of the packet (§8.3) |
| `0x61` | **BulletEnd** | `vu n`, n × `u16 bulletId` | bullets that ended **by a hit**, or at the border of a base (2 Teams). Ends by lifetime or range aren't sent: the client knows them. Unknown ids are ignored |
| `0x68` | **ShapeEnter** | `vu n`, n × {`u16 id`, `u8 type` (0 cube, 1 pyramid, 2 icosphere), `pos`, `frac8 health`} | a shape comes into view or appears |
| `0x69` | **ShapeHealth** | `vu n`, n × {`u16 id`, `frac8 health`} | a shape in view was hit |
| `0x6A` | **ShapeLeave** | `vu n`, n × {`u16 id`, `u8 destroyedBy`} | out of view (0) or destroyed by that tank |
| `0x6B` | **GemEnter** | `vu n`, n × {`u8 id`, `pos`} | a gem comes into view or appears |
| `0x6C` | **GemLeave** | `vu n`, n × {`u8 id`, `u8 takenBy`} | out of view (0) or taken by that tank |
| `0x70` | **MineEnter** | `vu n`, n × {`u16 id`, `u8 ownerTankId`, `pos`, `u8 armIn` (ticks until armed, 0 = armed)} | a mine comes into view or is dropped there: only your own, a teammate's, or an enemy's within the range of your Detection Scope (§9) |
| `0x71` | **MineLeave** | `vu n`, n × `u16 id` | out of view, ran out, exploded, or no longer seen |
| `0x72` | **MineBlast** | `u8 ownerTankId`, `pos` | a mine exploded there; also when you never saw the mine. Its damage comes in `TankUpdate` and `SelfState` |
| `0x78`–`0x7F` | reserved | | (`0x73`–`0x77` are in §5.1) |

## 6. Field masks

### 6.1 `TankUpdate`

Fields follow the mask in bit order. A position is a **delta against the last position sent to you** for this tank (TankEnter or the
last update), not against the server's last tick, and it's taken between the rounded values (1/64 u). So positions left out (§9)
never break the deltas, and rounding errors never add up.

| Bit | Field | Encoding |
|---|---|---|
| 0 | position, small move | `i8 dx`, `i8 dz`, unit 1/64 u (up to ±1.98 u) |
| 1 | position, large move | `pos` (absolute). Bits 0 and 1 are never set together |
| 2 | aim | `ang8` |
| 3 | health | `frac8` |
| 4 | level | `u8` |
| 5 | class | `u8 classId` |
| 6 | flags | `u8`: bit 0 protected, bit 1 firing, bit 2 camouflaged |
| 7 | extension | `vu size`, then fields of later versions. Not used in version 1; a client skips what it doesn't know |

A moving tank costs 6 bytes per tick: id, mask, dx, dz, aim. The firing flag tells the client where the drones fly.

### 6.2 `SelfState`

| Bit | Field | Encoding |
|---|---|---|
| 0 | health | `u16 health` (rounded up), `u16 maxHealth` |
| 1 | exp | `vu exp` (whole), `u8 level` |
| 2 | skill points | `u8 unspent`, 8 × `u8` points per stat |
| 3 | class | `u8 classId` |
| 4 | buff | `u8 buffId` (255 = none), `u8 canChooseBuff` (0/1) |
| 5 | class choice | `u8 n`, n × `u8 classId`: children of your class that you may choose **now** (level reached, unlocked on the account) |
| 6 | stats | 8 × `f32`: the final values (class, points, level, cannon bonus, buff), then `f32 speedLimit`, `f32 scale` |
| 7 | flags | `u8`: bit 0 protected, bit 1 idle (time doesn't count, §8.1) |
| 8 | equipment | `u8 n`, n × {`u8 item`, `u8 left`, `u8 flags`, `u16 readyIn`, `u16 activeFor`}: the items of the ticket, in item order. `left` = uses left in this visit; flags bit 0 = blocked (can't be used now for another reason than the cooldown: Level Up in this life or at its level cap, 2 mines out); `readyIn` = ticks until the cooldown ends; `activeFor` = ticks until the effect ends (Camouflage Net, Detection Scope), 0 = none |

The final stats include the persistent bonus of the account, which only the server knows. The client needs them for its prediction
(Movement Speed, Reload, the speed limit) and for the HUD. `Welcome` is followed by a `SelfState` with all bits set; bit 8 only if the
ticket had equipment. Bit 8 comes again when a use, a flag, the end of a cooldown or the end of an effect changes, not while they
only count down: the client counts the ticks itself. Bits 9–15 are free for later fields (§3.6).

## 7. Order inside a packet

The server writes the messages in this order, so a client can handle them one by one:

| # | Messages |
|---|---|
| 1 | `Tick` (always first), `Pong`, `Notice`; in a Welcome packet `Welcome`, then `Walls` (Maze) |
| 2 | `ViewReset` |
| 3 | `RosterAdd` |
| 4 | `TankLeave`, `ShapeLeave`, `GemLeave`, `MineLeave`. A leave always comes before an enter that reuses the id |
| 5 | `TankEnter`, `Drones` (with positions), `ShapeEnter`, `GemEnter`, `MineEnter` |
| 6 | `TankUpdate`, `ShapeHealth`, `Drones` (changes) |
| 7 | `Volley`, `BulletEnd`, `MineBlast`, `TankDeath`, `TeamChange`, then `Chat`, `TankEmote`, `GuildOrder` |
| 8 | `SelfMotion`, `SelfState`, `SelfVolley`, `LifeEnd`, `LifeStart` |
| 9 | `Leaderboard`, `ModeState` (after the roster: its dominators are known) |
| 10 | `RosterRemove`: last, so a bot that dies and leaves in the same tick still has its name in `TankDeath` |

**Welcome packet**: `Welcome`, `Walls` (Maze), `ViewReset`, `RosterAdd` (all tanks), the full view (enters, `Drones` of your own
tank too), `SelfState` (all bits), then `SelfMotion` and `LifeStart` if your tank is alive, or `LifeEnd` again if it is dead and
waits for `Respawn` (a takeover after a death), then `ModeState` in a match room. It replaces the first tick packet. **It can come
again on the same connection** after an error inside the room (a tick that failed, so its events were lost): the client starts
over with it, like after a new connection, but keeps the numbers of its `Input` (D128).

## 8. Timing, input and prediction

### 8.1 Rules of the server

1. **One input per tick.** Every tick, the server takes **at most one `Input`** per tank from the tank's buffer, the oldest first.
   So a client can't move faster by sending more inputs. The buffer keeps 4 inputs (200 ms); a fifth one pushes out the oldest.
2. **The buffer stays short.** If it holds 2 or more inputs for 20 ticks in a row (1 s), the oldest one is dropped. So the delay
   that a network hiccup leaves behind is gone after about a second.
3. **Empty buffer**: the last input is used again for at most 3 ticks (150 ms), so a short hiccup doesn't stop the tank. After that
   the tank gets a still input: no move, no fire, the same aim.
4. **A fresh start**: a new connection and a new life (`LifeStart`) empty the buffer. A new connection starts `seq` at 0, and until
   its first input is used, `Tick.ackSeq` = 65,535. So a takeover never mixes the numbers of two phones, and a "fire" pressed on the
   death screen doesn't end the spawn protection.
5. `Tick.ackSeq` = the `seq` of the newest input used (a repeated or still input keeps the number). `SelfMotion` = the state of your
   tank after this tick.
6. Commands (`AddStat`, `ChooseClass`, `ChooseBuff`, `Respawn`, `UseItem`, `Leave`) are applied at the start of the next tick, in the
   order they arrived.
7. **Idle**: if move, aim and fire don't change for 60 s, the time stops counting as active time (exp per minute, quests) and
   `SelfState.flags.idle` is set. After 5 minutes idle the server sends `Kick IDLE`. A dead player who doesn't respawn is kicked
   after 2 minutes.
8. `seq` and `lastTick` wrap at 65,536. They are compared like RFC 1982: a − b as a signed 16-bit number. The client compares
   `ackSeq` with its stored steps, the server compares `lastTick` with its tick. The server doesn't sort or refuse inputs by `seq`:
   TCP keeps the order, and the number only goes back in `ackSeq`.

### 8.2 What the client does (recommended)

1. **Step** at 20 Hz with a fixed step of 50 ms, driven by real time (an accumulator), not by the frame count. In each step: read the
   sticks → make an `Input` with `seq + 1` → send it → move your predicted tank with the same code as the server
   (`movement-and-physics.md` §10, rules 1 and 10) → store `(seq, input, state)`. After a pause (app in the background, a long
   frame) the client doesn't make up the lost time: at most 2 steps per frame, the rest is dropped.
2. **Correct** on every `SelfMotion`: take the server state, drop the stored steps up to `ackSeq` (65,535: none yet), run the newer
   stored inputs again. Show the difference smoothly: under 2 u blend it in over 0.1 s, otherwise jump.
3. **Other tanks** are drawn **100 ms behind** (2 ticks), between the last two positions received. If a packet is late, move on for at
   most one more tick, then wait.
4. **Your turret** follows the stick at once; only drawing.
5. **Firing (optional)**: with `fireClock` and the final Reload stat, the client knows in which step the next volley comes. It can
   show its own bullets at once and add the recoil to its prediction. `SelfVolley.seq` says in which step the server fired; the client
   gives its own bullets the server ids, or removes a volley that the server didn't fire.
6. **Clock**: `Tick.tick` × 50 ms is the server time of the room. `Ping`/`Pong` give the round trip time.

### 8.3 Bullets and drones on the client

- A bullet of a `Volley` starts at the time of the packet's tick, at `origin` + the barrel's offset (turned by `aim`, scaled by the
  tank's size), in the direction `aim` + barrel angle. Barrels and size come from the `classId` and `level` of the volley. Its
  distance after t seconds is the formula of `movement-and-physics.md` §3.
- It ends at `BulletEnd`, after 5 s, or at its range: 60 u × the view factor of the class (D62).
- Drones move by the formula of `movement-and-physics.md` §10, rule 12, from the owner's aim and firing flag. The server decides all
  hits (D90).

## 9. What each client receives

| Data | Receivers |
|---|---|
| `RosterAdd`/`Remove`, `Leaderboard`, `TankDeath`, `Notice` | everyone in the room |
| Tanks (`TankEnter`/`Update`/`Leave`, `Drones`) | tanks inside your **view box** around your tank: x ±66 u, z +34 u (up on the screen) and −25 u (down); the camera doesn't turn. A tank leaves the view 6 u farther out. Sniper ×1.08, Hard Scope ×1.17, Elite Sniper ×1.37 (`movement-and-physics.md` §10, rule 6) |
| Shapes and gems | inside the view box. Checked every 4 ticks, because they stand still |
| A camouflaged tank | only to teammates, and to an enemy whose Detection Scope is on and within 45 u of it; to everyone else it leaves the view until the camouflage ends (`economy-and-shop.md` §4.1) |
| Mines (`MineEnter`/`Leave`) | inside the view box: your own, your teammates', and an enemy's within 45 u of you while your Detection Scope is on. Checked every tick |
| `MineBlast` | if the place is inside your view box made larger by the blast radius (4 u) |
| `Volley` | if the shooter is inside your view box made larger by the bullet's range. So a bullet that flies into the screen is always known |
| `BulletEnd` | if the end point is inside your view box made larger by the bullet's range. A client may get the end of a bullet that it never got (fired outside its area): it ignores the id |
| Your own tank | `SelfMotion`, `SelfState`, `SelfVolley`, `LifeStart`, `LifeEnd`, and `Drones` with your tank id; never `TankEnter`/`Update`/`Leave` |

- After your death the view stays at the place of death until `Respawn`.
- There's no full snapshot every few seconds: WebSocket runs over TCP, which loses nothing. If a client still finds an unknown tank,
  shape or gem id, it sends `Resync`.

**Slow connection**: the server measures how far behind a client is: lag = the current tick − `Input.lastTick`. Normal is 2–6 ticks.
`lastTick` counts only after the Welcome packet was sent and only if it isn't older than that packet: an `Input` sent before the
Welcome arrived (with `lastTick` 0, or the number of an earlier connection) says nothing about the lag (D128). The client sends
its `Input` in every step, also on the death screen (§8.2): a client that sends nothing for 10 s counts as slow (D130).
The server's own send buffer isn't a good measure: the operating system and nginx hold several hundred KB before it fills.

| Lag | What the server does |
|---|---|
| over 20 ticks (1 s) | positions and aims (`TankUpdate` bits 0–2, `SelfMotion`) only every 4th tick. Everything else, `Volley` included, every tick. Deltas stay right (§6.1) |
| over 200 ticks (10 s), or more than 256 KB waiting in the server | `Kick SLOW` |

## 10. Limits and codes

| Limit | Value | When exceeded |
|---|---|---|
| Size of the first packet / of later packets from the client | 4 KB / 1 KB | a frame above 4 KB: close with the WebSocket status 1009; a later packet above 1 KB: `Kick PROTOCOL_ERROR` |
| Frames | one whole binary frame per packet | a text frame or a fragment → `Kick PROTOCOL_ERROR` |
| `Input` | 30 per second | extra ones are dropped; more than 40 per second for 5 s → `Kick PROTOCOL_ERROR` |
| Commands (`AddStat`, `ChooseClass`, `ChooseBuff`, `Respawn`, `Resync`, `UseItem`, `QuickChat`, `Emote`, `GuildCommand`) | 10 per second, `Resync` also at most 1 per 5 s, `QuickChat` and `Emote` together at most 5 per 5 s per connection (as in the lobby), `GuildCommand` at most 1 per 3 s | extra ones are dropped. `Leave` is never dropped |
| `Ping` | 2 per second | extra ones are dropped |

| `Refused` code | Name | Meaning |
|---|---|---|
| 1 | `VERSION` | protocol version not supported: the client must be updated |
| 2 | `TICKET_INVALID` | broken or wrong signature |
| 3 | `TICKET_EXPIRED` | older than 30 s: call `/play` again |
| 4 | `TICKET_USED` | a ticket works once |
| 5 | `WRONG_NODE` | the ticket is for another game-server |
| 6 | `ROOM_CLOSED` | the room doesn't exist any more: call `/play` again |
| 7 | `SERVER_STOPPING` | the game-server takes no new players: call `/play` again |

| `Kick` reason | Name | Meaning | The life |
|---|---|---|---|
| 1 | `DUPLICATE` | the account connected again | goes on with the new connection |
| 2 | `IDLE` | 5 min idle, or 2 min dead without respawn | ends with `KICKED` (a dead player only leaves the room) |
| 3 | `PROTOCOL_ERROR` | broken message, wrong order, flooding | as after a lost connection: the tank stays 30 s |
| 4 | `SLOW` | the connection can't take the data (§9) | as after a lost connection: the tank stays 30 s |
| 5 | `ROOM_CLOSED` | the room stopped after an error; or the end screen of a guild match is over (D174) | ends with `ROOM_ERROR`; after a guild match it has ended already (`MATCH_END`) |
| 6 | `SERVER_STOP` | deploy or restart | ends with `DRAIN` |
| 7 | `ADMIN` | an admin removed the player | ends with `KICKED` |
| 8 | `BANNED` | the account was banned | ends with `KICKED` |

Every ending of a life saves its exp and gems (`realtime-and-rooms.md` §9).

After `Refused` the server closes with the WebSocket status **4000 + code**, after `Kick` with **4100 + reason**, after `Leave` with
1000. A client that missed the message can use the status. The client answers the server's Close frame with its own and closes the
connection (as WebSocket libraries do); the server waits up to 3 s for that and then closes it itself. So the inputs that are still on
the way don't make the server's system answer with a TCP reset, which could delete the `Kick` before the client reads it (D135).

`LifeEnd.reason`: 1 `KILLED`, 2 `LEFT`, 3 `DISCONNECTED` (30 s passed), 4 `KICKED`, 5 `DRAIN` (server stop), 6 `ROOM_ERROR`,
7 `MATCH_END` (the match ended; the next life starts with the next match), 8 `MATCH_START` (free play ended, the match starts: a
`LifeStart` follows in the same packet). The same names are in the results (`realtime-and-rooms.md` §9).

**Match rooms** (D171): when a match starts, every tank gets a `LifeStart` at level 1 in its base; a tank that was dead, started in that tick
or waited in the intermission gets only the `LifeStart` (no `LifeEnd`). In the intermission nothing moves and the server ignores
`Respawn`, `AddStat`, `ChooseClass`, `ChooseBuff` and `UseItem`; `Input` is taken but has no effect.

**Guild War rooms** (D174, `game-modes.md` §9): closed, for one guild match. In `WARMUP` (30 s) nothing takes damage and equipment
is blocked (`ItemState` flag); the lives of the warm-up go on into the match. Every life starts at level 15. After the end screen
(`INTERMISSION`) every player gets `Kick` 5 `ROOM_CLOSED` and goes back to the lobby; its life has already ended with `MATCH_END`.
A join of an account that isn't on the lineup gets `Refused` 6 `ROOM_CLOSED`.

## 11. Traffic

Payload per player in a busy FFA room (12 tanks in view, all moving, about 20 visible volleys per second):

| Part | Bytes per tick | Per second |
|---|---|---|
| WebSocket header | 4 | 80 |
| `Tick` | 8 | 160 |
| `SelfMotion` | 20 | 400 |
| `TankUpdate`, 12 tanks × 6 bytes + header | 75 | 1,500 |
| `Volley` (13 bytes + 2 header), about 1 per tick | 15 | 300 |
| Shapes, gems, `BulletEnd`, `SelfState`, `Leaderboard` | about 20 | 400 |
| **Down, payload** | **about 140** | **about 2.8 KB/s** |
| Down, with TCP/IP headers (20 packets × 40 bytes) | | about 3.6 KB/s |
| Up: `Input` 11 bytes + 6 bytes WebSocket header, 20 per second | | 0.34 KB/s payload, about 1.1 KB/s with headers |

A quiet room costs about 1 KB/s. 2,000 players in busy rooms: about 7 MB/s, 58 Mbit/s. The old SFS2X protocol sent about 100 bytes
for one position of one tank (`realtime-and-rooms.md` §2).

## 12. Test vectors

[`protocol-vectors.json`](protocol-vectors.json) has every message type as fields and as bytes (hex), several cases of some types
(masks, empty lists, a dead player), and two whole packets in the order of §7: the `Welcome` packet and a busy tick. The client's
decoder and encoder must give the same bytes. The Java code writes the file (`ProtocolVectors` in the tests of `tanio-game`), and
`ProtocolVectorsTest` fails while the file differs from the code. So a change of the protocol is always a visible change of this
file. To write it again on purpose: `mvn test -pl tanio-game -Dtest=ProtocolVectorsTest -Dtanio.vectors.write=true`, or run
`ProtocolVectors` in Eclipse.

`fields` uses the names of this page with the values on the wire. Two names differ: `shapeType` is `type` of `ShapeEnter`, and
`mask` is written for `SelfState` and the items of `TankUpdate` although the code computes it from the fields that are present.

Example, an `Input` with seq 258, last tick 1,000, moving right at full strength, aim 90°, firing:

```
03 09  02 01  E8 03  7F  00  00 40  01
│  │   │      │      │   │   │      └ buttons: fire
│  │   │      │      │   │   └ aim 0x4000 = 16384 = 90°
│  │   │      │      │   └ moveZ 0
│  │   │      │      └ moveX 127 = full strength to the right
│  │   │      └ lastTick 0x03E8 = 1000
│  │   └ seq 0x0102 = 258
│  └ length 9
└ type Input
```
