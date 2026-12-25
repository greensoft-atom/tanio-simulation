# Client ↔ Server Protocol (reverse-engineered from the mobile client)

Status: **CONFIRMED, LEGACY REFERENCE**. This describes the *original* client's SmartFoxServer 2X
protocol. Under D1/D2 (`decisions.md`) it is **not** implemented. Our own protocol replaces it
(`realtime-and-rooms.md`). Keep this as the reference for game rules, message meanings and constants.
Everything here comes from the decompiled client in `docs/mobile-client/assetripper/`, unless a
line is marked *(inferred)*.
Source files are in `Scripts/Assembly-CSharp/` unless another path is given.

## 1. Transport and framework

| Item | Value | Source |
|---|---|---|
| Client network library | SmartFoxServer 2X C# client API **1.6.6** | `Scripts/SmartFox2X/Sfs2X/SmartFox.cs` |
| Transport | SFS2X binary protocol over **TCP**, plus SFS2X **UDP** for position updates | `ConnectionScreen.cs`, `MultiplayerController.cs` |
| Encryption | Not used (the client never calls `InitCrypto`) | `ConnectionScreen.cs` |
| Zone | `Diep` | `ConnectionScreen.zoneName` |
| Login | `LoginRequest("", "", "Diep")`: anonymous guest, no password | `ConnectionScreen.OnConnection` |
| Room group | `default` | `ConnectionScreen.OnValidated` |
| Special room | `TestRoom` (debug only, normal clients never pick it) | `ConnectionScreen.OnValidated` |
| Lag monitor | Enabled in game (`EnableLagMonitor(true)`). The server must answer PingPong (request type 29) | `MessageHandler.Begin` |
| Client version | `1007` (serialized in `MainScene.unity`) | `ConnectionScreen.version` |
| Default region | set at the first start: `EU` for Google Play, `USA` for Amazon and iOS | `Ui_Manager.InitRegion` |
| In version 1.5.0 | **online mode is hidden**: the button is inactive and no script turns it on | `MainScene.unity`, `client-code-flows.md` §1 |
| Map (multiplayer) | `floorSize: 400`, so the playable area is about x,z ∈ [-200, 200]. Spawn bounds are ±199 | `MultiplayerScene.unity`, `GameValues_Manager.cs` |

### Hard-coded server endpoints (original, now offline)

| Name | TCP | UDP |
|---|---|---|
| USA | `node17073-rappidstudios-usa.mircloud.us:11043` | same host `:11044` |
| EU | `node17200-rappidstudios-eu.mircloud.host:11018` | same host `:11024` |
| TEST | `node17477-rappidstudios-test2.mircloud.host:11045` | same host `:11036` |
| LOCAL | `127.0.0.1:9933` | `127.0.0.1:9933` |

Source: `ServerInfo.cs`. **An unmodified client can't reach a new server.** Our client is rebuilt (D2).

### SFS2X wire format (what a compatible server must implement)

- Each message is an SFSObject `{ c: byte controllerId, a: short actionId, p: SFSObject params }`.
  Controller 0 is the system controller. Controller 1 is the extension controller.
  Source: `Core/SFSProtocolCodec.cs`.
- TCP packet = 1 header byte + 2-byte length (4-byte length if the "big size" bit is set) + payload.
  Header bits: `0x80` binary, `0x40` encrypted, `0x20` compressed (zlib), `0x08` big-size.
  Source: `Core/SFSIOHandler.cs`, `Core/PacketHeader.cs`.
- Data types are SFSDataType 0–19 (NULL, BOOL, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, UTF_STRING,
  the array types, SFS_ARRAY, SFS_OBJECT, CLASS). This game only uses INT, FLOAT, BOOL and UTF_STRING
  in its extension params.
- UDP datagram = header byte + length + SFSObject `{ c:1, h:1, i: long packetId, u: int userId, ... }`.
  UDP init is a handshake through the UDP channel. Source: `Bitswarm/UDPManager.cs`.
- System requests this client uses: Handshake (0), Login (1), JoinRoom (4), CallExtension (13),
  PingPong (29), plus UDP init and disconnect. Events it listens for: CONNECTION, LOGIN, LOGIN_ERROR,
  ROOM_JOIN, ROOM_JOIN_ERROR, UDP_INIT, EXTENSION_RESPONSE, USER_EXIT_ROOM, CONNECTION_LOST, PING_PONG.
  It doesn't use room variables, user variables, public messages or the buddy list.

## 2. Connection flow

```
Client                                         Server
  | TCP connect                                  |
  | Handshake (api 1.6.6)  ───────────────────▶  |
  | ◀───────────────────── Handshake ok (session token, compression threshold)
  | Login(user="", pass="", zone="Diep") ──────▶ |  guest user created, userId assigned
  | ◀───────────────────── Login ok (user, room list incl. group "default")
  | ext CLIENT.VALIDATE {STORE, VERSION} ──────▶ |  zone-level extension request (no room)
  | ◀──── ext SERVER.ALLOW.CONNECTION {ERROR.CODE}
  |        -1 = ok, 0 = server down/maintenance (popup), 1 = update required (popup)
  | UDP init on the region's UDP host:port ────▶ |
  | JoinRoom(<first room in "default" with UserCount < MaxUsers and name != "TestRoom">)
  | ◀───────────────────── ROOM_JOIN (+ UDP_INIT ok) → client loads MultiplayerScene
  | ext CLIENT.UPGRADE, CLIENT.RESPAWN ────────▶ |  sent by the start code, before JOINED
  | ext CLIENT.JOINED {...} ───────────────────▶ |  room-level extension request
  | ◀──── initial world: SERVER.SPAWN.SHAPE ×N, SERVER.SPAWN.DIAMONDS ×N,
  |        SERVER.USER.JOINED ×(each existing player)                     (inferred)
  |  ... gameplay ...
```

Failure popups on the client: connection fail (1), no free room in the list (2), login error (3),
join-room error (4), UDP init failure (5). **UDP is required**: if UDP init fails, the client gives up.

`STORE` is one of `google`, `amazon`, `apple`. `VERSION` is a string (`"1007"`).

On `CONNECTION_LOST`, or when the app is paused or quit, the client goes back to the main menu.
**The client never reconnects on its own.**

## 3. Extension commands, client → server

Room-scoped (sent with `NetworkUtils.connectedRoom`), except `CLIENT.VALIDATE`. All TCP except
`CLIENT.UPDATE_PLAYER_POSITION` (UDP).

| Command | Params (type) | When sent | Rate |
|---|---|---|---|
| `CLIENT.VALIDATE` | STORE (utf), VERSION (utf) | after login | once |
| `CLIENT.JOINED` | NAME (utf), POSX, POSZ, ROTY (float), EXP (int), UPGRADE.NAME (utf), BUFF.ID (int, -1 = none), BODY.NAME (utf), STARS (int) | scene start | once per room join |
| `CLIENT.UPDATE_PLAYER_POSITION` **(UDP)** | POSX, POSZ, ROTY (float) | every frame, throttled | ≤ 10/s |
| `CLIENT.UPDATE_PLAYER_INFO` | HEALTH.PERCENT (float), EXP (int), IS.PROTECTED (bool) | every frame, throttled | ≤ 10/s |
| `CLIENT.SPAWN_BULLET` | BULLET.ID (int), POSX, POSZ, ROTY, SPEED, SCALE, PENETRATION (float) | each shot | depends on reload stat |
| `CLIENT.DISABLE_BULLET` | BULLET.ID | own bullet expired or absorbed | |
| `CLIENT.BULLET_HIT_BULLET` | BULLET.ID (other's bullet or mob), BULLET.B.ID (own) | own bullet touched a remote bullet/mob | |
| `CLIENT.SHOOT_ENEMY` | ENEMY.ID, DAMAGE (float), BULLET.ID, DIR.X, DIR.Z | own bullet hit a remote player | |
| `CLIENT.CRASH_ENEMY` | ENEMY.ID, DAMAGE (body damage), DIR.X, DIR.Z | body collided with a remote player | |
| `CLIENT.HIT_SHAPE` | SHAPE.ID, DAMAGE, BULLET.ID (-1 = body hit) | own bullet or body hit a shape | |
| `CLIENT.HIT_DIAMOND` | DIAMOND.ID | own bullet or body touched a diamond | |
| `CLIENT.DIED` | ENEMY.ID (killer: player id, -1 = shape crash, 0 = other), EXP (exp to award the killer) | the local player's HP reached 0 | |
| `CLIENT.RESPAWN` | POSX, POSZ, ROTY, EXP, UPGRADE.NAME, BUFF.ID | revive (rewarded ad) or restart | |
| `CLIENT.UPGRADE` | UPGRADE.NAME | tank class change | |
| `CLIENT.BUFF` | BUFF.ID | buff picked | |
| `CLIENT.SPAWN_MOB` | MOB.ID, MOB.TYPE (0 triangle, 1 square), POSX, POSZ, PENETRATION | drone-class tanks | |
| `CLIENT.UPDATE_MOB_TARGET` | POSX, POSZ, SPEED | drone target, throttled | ≤ ~16/s |
| `CLIENT.STOP_SHOOTING_MOBS` | (none) | drones idle | |

Constants defined in `DataTypes.cs` but never sent: `CLIENT.NAME`, `CLIENT.BODY`.

## 4. Extension responses, server → client

The handler is `MessageHandler.HandleMessage`. "Self-filtered" means the client ignores the message
when the id field equals its own user id, so broadcasting to the sender is harmless but wastes bandwidth.

| Command | Params | Client reaction | Self-filtered |
|---|---|---|---|
| `SERVER.ALLOW.CONNECTION` | ERROR.CODE (int) | see §2 | n/a |
| `SERVER.USER.JOINED` | ENEMY.ID, NAME, POSX, POSZ, ROTY, HEALTH.PERCENT, EXP, IS.PROTECTED, UPGRADE.NAME, BUFF.ID, BODY.NAME, STARS | instantiate remote tank. If HEALTH.PERCENT == 0, show it as dead | yes |
| `SERVER.UPDATE.ENEMIE_POSITION` | ENEMY.ID, POSX, POSZ, ROTY | interpolate | yes |
| `SERVER.UPDATE.ENEMIE_INFO` | ENEMY.ID, HEALTH.PERCENT, EXP, IS.PROTECTED | update health bar, leaderboard and shield | yes |
| `SERVER.SPAWN.BULLET` | OWNER.ID, BULLET.ID, POSX, POSZ, ROTY, SPEED, SCALE | spawn a cosmetic remote bullet | yes |
| `SERVER.DISABLE.BULLET` | BULLET.ID | despawn the bullet | no |
| `SERVER.RECEIVE.DAMAGE` | SENDER.ID, RECEIVER.ID, DAMAGE, DIR.X, DIR.Z | receiver: apply damage locally; if dead → sends `CLIENT.DIED`. Others: hit flash | no |
| `SERVER.ENEMY.DIED` | ENEMY.ID (dead), OWNER.ID (killer, ignored by the client) | play death | no |
| `SERVER.ENEMY.RESPAWN` | ENEMY.ID, POSX, POSZ, ROTY, EXP, UPGRADE.NAME, BUFF.ID | re-activate remote tank | yes |
| `SERVER.ENEMY.UPGRADE` | ENEMY.ID, UPGRADE.NAME | change remote tank model | yes |
| `SERVER.ENEMY.BUFF` | ENEMY.ID, BUFF.ID | apply visual buff | yes |
| `SERVER.ENEMY.SPAWN.MOB` | ENEMY.ID, MOB.ID, MOB.TYPE, POSX, POSZ | spawn remote drone | yes |
| `SERVER.ENEMY.UPDATE.MOB.TARGET` | ENEMY.ID, POSX, POSZ, SPEED | steer remote drones | yes |
| `SERVER.ENEMY.STOP.SHOOTING.MOBS` | ENEMY.ID | drones idle | yes |
| `SERVER.USER.EARN.EXP` | EXP | add exp locally (shape kill, player kill) | n/a (unicast) |
| `SERVER.SPAWN.SHAPE` | SHAPE.ID, SHAPE.TYPE (0 cube, 1 pyramid, 2 icosphere), POSX, POSZ | create a shape | n/a |
| `SERVER.CHANGE.SHAPE` | SHAPE.ID, POSX, POSZ | shape destroyed → moved to a new position with full HP | n/a |
| `SERVER.CHANGE.SHAPE.HEALTH` | SHAPE.ID, HEALTH.PERCENT | update the health bar | n/a |
| `SERVER.SPAWN.DIAMONDS` | DIAMOND.ID, POSX, POSZ | create a diamond | n/a |
| `SERVER.CHANGE.DIAMOND` | DIAMOND.ID, POSX, POSZ | diamond collected → moved | n/a |
| `SERVER.USER.GOT.DIAMOND` | (none) | +1 diamond (currency) in this session | n/a (unicast) |

Player leave is detected through the SFS system event **USER_EXIT_ROOM**, not through an extension
command. `SERVER.USER.LEFT` and `SERVER.PLAYER.ID` are defined in `DataTypes.cs` but never handled.

The original server had no other server→client messages: no chat, no global leaderboard, no account data.

## 5. Game rules the server must own

From `ShapeTakeDamage.cs` and `ServerTest.cs` (the developers' local server mock):

| Shape | SHAPE.TYPE | HP | EXP on kill | Spawn probability |
|---|---|---|---|---|
| Cube | 0 | 10 | 10 | 0.60 |
| Pyramid | 1 | 20 | 25 | 0.25 |
| IcoSphere | 2 | 100 | 150 | 0.15 |

- A destroyed shape is reset to full HP and moved to a free spawn position (`ExchangePosition`).
- Spawn positions keep a minimum distance (`distance = 3` in the mock).
- Diamonds are moved to a new free position when collected.
- Kill exp: the victim computes `(victimExp + 10) * 0.25` and sends it in `CLIENT.DIED`
  (`MultiplayerController.Receive_ReceiveDamage`, `StatsManager.TakeDamage`).
- Max level is 70 (`UpgradeManager.cs`).
- *(inferred)* The original number of shapes and diamonds per room and the room capacity were set
  on the server and aren't in the client. The mock used 10 shapes and 3 diamonds on a ±19 map;
  single-player uses 1,000 shapes and 100 diamonds on a 500 × 500 map (`MainScene`).

## 6. Client authority model

The client is **largely authoritative**. The original server mostly relayed:

- Each client computes the damage it deals (`DAMAGE` param) and applies the damage it receives.
- Each client decides its own death (`CLIENT.DIED`) and the exp the killer gets.
- Online, the shooter's client doesn't count penetration. The bullet flies on until `SERVER.DISABLE.BULLET` arrives, so
  the server must have counted it *(inferred)*. All hit flows: `client-code-flows.md` §7.
- Positions, health and exp come from the client.
- The server owns only shapes (HP, positions), diamonds (positions) and room membership.

An unmodified client can't be made fully server-authoritative. The server can still validate,
clamp and rate-limit (see `architecture.md` §4 and `realtime-and-rooms.md` §6).

## 7. Client quirks the server must work around

1. **Bullet/mob ID overflow and collision.** `GameController.GetNextBulletID()` returns
   `Convert.ToInt32($"{localPlayerID}{counter}")`.
   - Collision: user 1 with counter 23 and user 12 with counter 3 both give `123`.
   - Overflow: once the concatenated number passes `Int32.MaxValue` (e.g. user 215 with a 7-digit
     counter), `Convert.ToInt32` throws inside the client.

   Mitigation (server side): allocate user ids with a **fixed digit count** (e.g. 100–999). Then
   the prefix is unambiguous, and the counter can reach 999,999 for every id (≥ 10,000,000 for ids ≤ 214)
   before overflow. The counter resets on every scene load.
2. **Room choice race.** The client picks the first non-full room from the room list it got at
   login time. If that room fills before its JoinRoom arrives, it shows error popup (4).
   Mitigation: the server places the user in another room instead of returning an error. The
   client reads the room from the ROOM_JOIN event, so this is transparent to it.
3. **No reconnect.** Any disconnect drops the player to the menu and they lose progress. Server
   restarts must therefore be graceful (drain) and rare.
4. **Names.** Login username is empty; the display name comes in `CLIENT.JOINED.NAME`. The default
   name is `War.io`. The input field allows 16 characters; the content isn't checked.
5. **No identity.** No device id or account. The only identifiers are the SFS session, the IP, and
   the self-chosen name.
