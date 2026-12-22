# Lobby (Social, Presence, Matchmaking)

Status: **DESIGN v3.7** (2026-12-22, R31, R33). Service: `lobby-service` (`services.md`). Implements D22, D26, D27, D40–D42, D44, D52,
D111, D115, D116, D131, D132, D135. Phase 2 builds only the matchmaking of §4.1–§4.4 and the list of §5: **built in step 2d** (D131,
D132), changed after the load test (D135). The rest comes in Phase 3.

## 1. What the lobby does

| Feature | Details |
|---|---|
| **Presence** | ONLINE (in lobby) · IN_QUEUE (mode) · IN_GAME (mode, roomId, node) · AWAY · OFFLINE, plus last seen. Pushed to friends and party members on change |
| **Login activity** | identity-service records every login attempt (`login_history`); lobby records every online period (`presence_session`: connect/disconnect time, IP, client version, disconnect reason) |
| **Friends** | request / accept / decline / remove / block; list shows live presence |
| **Party** (temporary) | up to 4 members, with a leader; invite / join / leave / kick / transfer; queue together; same team in team modes. In FFA: same room, but no protection from each other. Memory only; gone on logout (D52) |
| **Guild** (persisted) | `guild.md`: roles, join requests, invites, treasury, guild channel, leader broadcasts. REST + pushes over this socket |
| **Guild squads, challenges, contests** | `guild-battles.md`: 5 or 10 members form a squad for a guild vs guild match. Squads are memory only; scheduled matches and contests are stored |
| **Quick chat** | **predefined phrases** only, by id: no free text, so no moderation needed. Channels: friend (direct), party, guild, in-game room/team (sent via game-server) |
| **Emoticons** | by id; same channels as quick chat; shown above the tank in game |
| **Notifications** | friend request, party invite, guild invite/request/accepted/kicked, guild payout, squad opened, guild challenge, contest registration and match start, friend online, match found, reward box available, news posted, account warning |
| **Matchmaking** | queues per mode, party-aware placement, room reservation, join tickets |

Catalogs of phrases and emoticons (id, key, localized text/sprite name, enabled) are stored in MySQL
and sent to the client on connect (or cached with a version number).

## 2. Connection

1. The client logs in over HTTP (identity-service) and gets an access JWT.
2. It opens `ws://<ip>/ws/lobby?access_token=<jwt>`. (Unity's WebSocket clients can't always set
   headers, so the token goes in the query string. nginx must not log query strings for this location.)
3. The lobby verifies the JWT (RS256 public key) and the account status. If the same account
   already has a connection, the **old connection is closed** (one session per account).
4. The lobby sends a `hello` message with the profile summary, friends + presence, the party (if
   it still exists), the enabled modes, and catalog versions.
5. Heartbeat: the client pings every 15 s. 45 s without traffic → disconnect → presence OFFLINE
   (unless the player is IN_GAME, in which case the game-server's presence wins).

## 3. Message format (JSON text frames, low volume)

```json
{ "t": "chat.quick", "rid": 17, "d": { "to": "party", "phraseId": 12 } }
```

`t` = type, `rid` = request id (the response echoes it), `d` = data. Server pushes have no `rid`.

| Client → lobby | Server → client |
|---|---|
| `presence.set {status: AWAY\|ONLINE}` | `presence.changed {accountId, status, mode?, roomId?}` |
| `friend.request {nickname#tag}` / `friend.respond {requestId, accept}` / `friend.remove` / `friend.block` | `friend.requested`, `friend.added`, `friend.removed` |
| `party.invite {accountId}` / `party.respond` / `party.leave` / `party.kick` / `party.promote` | `party.updated {members, leader, ready}` |
| `party.ready {ready}` | |
| `chat.quick {to: friend:<id>\|party\|guild, phraseId}` | `chat.quick {from, channel, phraseId}` |
| `guild.broadcast {phraseId\|emoteId}` (leader/vice) | `guild.broadcast {from, phraseId\|emoteId}`, `guild.updated {…}` |
| `squad.open {mode, format, rules, challengeId?}` (leader/vice) / `squad.join` / `squad.leave` / `squad.ready {ready}` | `squad.updated {mode, format, members, starters, ready}` |
| `squad.pick {accountIds}` / `squad.queue` / `squad.close` (the opener) | `challenge.updated {…}`, `contest.updated {…}` |
| `emote.send {to, emoteId}` | `emote {from, channel, emoteId}` |
| `queue.join {mode}` (leader only for parties) / `queue.leave` | `queue.status {mode, position?, estimatedWaitSec}` |
| | `match.found {mode, wsUrl, ticket, expiresAt}` |
| `ping` | `pong`, `notify {kind, data}`, `error {code, rid}` |

Rate limits per connection: 5 chat/emote messages per 5 s, 20 requests per second overall, 50
pending friend requests at most. Blocked users' messages are dropped silently.

## 4. Matchmaking

```
queue.join(mode) → MatchQueue[mode] (party = one unit with size k)
Matcher tick (every 500 ms):
  for each unit (oldest first):
    room = pick room on any game node: same mode, free seats ≥ k (team modes: one team with ≥ k free seats),
           pick by the room rules below → otherwise ask the least-loaded node to create one
    POST game-server /internal/reservations {mode, roomId?, accountIds, team?} → seats held for 30 s
    for each member: battle-profile (player-service) → ticket (signed, 30 s) → push match.found
```

- **Join ticket**: §4.2. The game-server checks signature, node, room, expiry and single use; it needs no database on join.
- **Room rules** (D44): full rooms first, similar levels second. Rooms with fewer than 12 humans are filled first, the fullest one
  before the others. If all rooms have 12 or more, take the one whose average player level is nearest. So levels only
  matter when there are enough players. Bots don't count as players and never take a seat from a human.
- **Soft cap**: the lobby places players into a room only up to 18 humans (FFA, `modes/ffa.json`). The last 2 of the 20 seats are
  for joining a friend (Phase 3).
- FFA-like modes don't need waiting: a player is placed at once (§4.1).
- Tag and Domination start with 12 players, or with 8 after 60 s of waiting. Others can join while the match runs.
- Team modes are balanced by team size first, then by the sum of player levels. A party (e.g.
  guild members queueing together) always lands on one team.
- **One tank per account** (D115): a player who still has a tank in a game, or a ticket that wasn't used yet, gets a ticket for the
  same node and room, and the new connection takes the tank over. So equipment counts and rewards can't be used twice. The same rule
  brings a player who dropped out of a guild match back into it.
- Guild squads use their own queues and closed rooms (`guild-battles.md` §4).
- After death the client chooses Respawn (same room, handled in game) or Leave (back to the lobby).

### 4.1 Built first (Phase 2): `POST /api/v1/play`

Phase 2 needs tickets before the lobby socket exists (D111). A player alone in an endless mode never waits, so one REST call is
enough. The lobby socket, parties and the queues of match modes come in Phase 3 and use the same `Matchmaker`.

| # | Step | Refused with |
|---|---|---|
| 1 | body `{mode, gameDataVersion}`. At most one call per 2 s per account, and never two at the same time (a call may take longer than 2 s); the mode is a known mode; the lobby hasn't heard of a ban (§4.4) | 429 `PLAY_TOO_OFTEN`, 400 `VALIDATION_FAILED`, 403 `AUTH_BANNED` |
| 1a | an account without a place (step 3) needs steps 4 and 5 to find at least one target, already here, without asking player-service: when every room is full, each waiting phone asks again every few seconds, and the load test showed that these calls kept player-service and MySQL busy (D135). The level only orders the rooms, so the answer is the same for every level | 409 `PLAY_MODE_CLOSED`, 503 `PLAY_NO_ROOM`, 409 `PLAY_GAME_DATA_MISMATCH` |
| 2 | `GET <player>/internal/players/{id}/battle-profile` (§4.2). The player is created if it doesn't exist yet. First, so a banned account gets nothing, not even its own room. A profile without a nickname or without 8 bonus values is a bug: logged, no ticket | 403 `AUTH_BANNED`, 503 `PLAY_UNAVAILABLE` |
| 3 | the account has a tank in a game (§5), or a ticket of the last 40 s → a reservation in that room, if its node is up. The node needs no free seat for it and takes it also while draining or with the mode switched off. Another game data version, a refusal or a failed call → first `POST /internal/kick` with `DUPLICATE` on that node (the old tank ends, its tickets are void), then step 4 | 503 `PLAY_UNAVAILABLE` (the kick failed) |
| 4 | the mode is switched on (`mode.<MODE>.enabled`) | 409 `PLAY_MODE_CLOSED` |
| 5 | choose rooms by the rules above (in detail: §4.4) from the node status (§4.3) plus the seats this lobby reserved in the last 3 s. Then a new room on the node with the fewest players | 503 `PLAY_NO_ROOM` (no node is up), 409 `PLAY_GAME_DATA_MISMATCH` (no node has this version) |
| 6 | `POST /internal/reservations`. Any refusal or failed call → the next room of step 5, at most 3 tries | 503 `PLAY_NO_ROOM` |
| 7 | sign the ticket. Remember account → node and room until the node lists the account (§5), at most 40 s | |

Steps 3 and 7 make "one tank per account" hold across nodes (D132): the game-server only sees its own tanks, and the list of §5 is
up to a second late. So the lobby remembers the tickets it signed, a player goes back to its own room, and a player who can't go
back loses the old place before it gets a new one. One call at a time per account keeps two calls from racing past each other. The
polls of §5 kick what still slips through. The lobby runs as one instance (`architecture.md` §5), so this memory is enough.

Answer 200:

```json
{"mode":"FFA","wsPath":"/ws/game/1","ticket":"eyJhbGciOiJIUzI1NiJ9…","expiresAt":"2026-12-22T10:00:30Z"}
```

The client builds the address from its server address and `wsPath`, so no IP address is in the settings. Then it follows
`game-protocol.md` §2. A ticket that wasn't used in time: call `/play` again.

### 4.2 Battle profile and ticket

`GET /internal/players/{id}/battle-profile` (player-service, module `me`) collects what the game-server needs:

```json
{"accountId":42,"nickname":"Hero","tag":1234,"level":31,"vipLevel":1,"stars":1,
 "bonusPct":[6.0,0.0,2.0,4.0,6.0,4.0,2.0,0.0],"classes":["SimpleCanon","DoubleCanon","FlankCanon","MachineGun","Sniper","Hunter"],
 "look":{"avatar":"","cannonShape":"","skin":"SKIN_Tiger"},"profileVersion":17}
```

- `bonusPct` = feature bonus + VIP bonus per stat, already cut at `bonus.cap-pct` (`progression.md` §4.2). The game-server only
  multiplies; it knows no persistent rules.
- `classes`: all classes unlocked on the account, the five free ones included.

The **join ticket** is a JWT signed with HS256 (`tanio.game.ticket-secret`, shared by lobby and game-servers), valid **30 s**, the same
time the seat is held. The class `JoinTicket` in `tanio-game` signs and checks it, so both sides use one format.

| Claim | Content |
|---|---|
| `jti`, `sub`, `iat`, `exp` | ticket id (single use), account id, times |
| `node`, `room`, `mode` | where it's valid |
| `nick`, `tag`, `lvl`, `vip`, `stars` | name and badges for the roster |
| `bonus` | the 8 numbers of `bonusPct` |
| `cls` | unlocked classes as a 32-bit mask by class id (`game-protocol.md` §3.5) |
| `look` | avatar, cannon shape, skin |
| later | `team`, `party`, guild id, role and tag (Phase 3–4), equipment slots with counts (Phase 3) |

A ticket is about 600 bytes.

### 4.3 What the lobby knows about the game-servers

- The nodes are in the settings file: `tanio.game.nodes` with `id` and the internal `url`; the WebSocket path is `/ws/game/<id>`.
  More settings: `poll-every` 1 s, `poll-timeout` 0.5 s, `down-after` 3, `reserve-timeout` 4 s (a reservation waits for a tick).
- **Status and sessions**: the lobby asks every node `GET /internal/status` and `GET /internal/sessions` every second
  (`realtime-and-rooms.md` §10), one thread per node. After 3 failures in a row the node counts as down: no placements there, and
  its players and tickets are removed from the list of §5. Its last status stays visible for the admin.
- **Switches** (D116, D131): `mode.<MODE>.enabled` (one row per mode), `bots.enabled` (0 or 1) and `bots.fill-to` (above 20 counts
  as 20) are numbers in this service's `setting` table, changed by the admin API. The status of a node contains the switches it has
  (D124); if they differ, the lobby sends them (`PUT /internal/switches`). A new or restarted node gets them within a second.
- **Players online**: one row per node that is up and minute in `ccu_history`, from the status, kept 400 days.
- A node that is draining, whose workers are all slow (tick p99 above 40 ms), whose I/O is more than 200 ms behind (D135), or that
  doesn't list the mode in `playable` (the modes it can run) gets no new players.
- **Game data version**: the status shows it. During a release the nodes are updated one after the other, so old and new clients
  each find a node with their version (`realtime-and-rooms.md` §7).

### 4.4 Room choice in detail, ban and kick

| Rule | Detail |
|---|---|
| Nodes | up, the client's game data version, `OPEN`, the mode in `playable`, at least one worker at or below 40 ms, the I/O at most 200 ms behind (`ioDelayMs` in the status, `realtime-and-rooms.md` §5.2; 0 from an older node, D135) |
| Taken seats of a room | humans + held seats (status) + reservations of this lobby in the last 3 s (the status shows them up to 2 s later). Only rooms below the soft cap |
| Order of rooms | below 12 taken: the fullest first. Then the rooms with 12 or more: the nearest average level first. Ties: node id, room id |
| New rooms | after the rooms, on every usable node that hasn't opened all its rooms (`maxRooms` in the status; 0 from an older node: it may): the fewest players (plus recent reservations) first, then the fewest rooms. A node with all its rooms would only refuse (D135) |
| Tries | at most 3 reservations; a refusal (`ROOM_FULL`, `ROOM_GONE`, …) or a failed call tries the next target |
| Ban | identity sends `AccountStatusChanged` to the lobby too (D132). `BANNED` → the lobby remembers the account (memory only) and sends `POST /internal/kick` with `BANNED` to every node that is up; `DELETED` the same with `ADMIN`. A kick also voids the account's tickets for that node. From then on `/play` answers 403 at once, also before player-service has the ban, and every poll kicks the account wherever a node lists it, so a node that didn't answer kicks it a second later. `ACTIVE` (the ban ended) → forgotten. After a lobby restart player-service refuses the battle profile |
| Kick by an admin | also asks every node that is up; written into the audit (`PLAYER_KICK`) |

## 5. Presence while in a game

The lobby asks every node for its sessions every second (§4.3; D131: the game-server never calls the lobby). It keeps them in memory
(`InGameDirectory`): who has a tank where, connected or waiting for its player.

- A node's newest list replaces its old one. If two nodes list one account (its old tank waits on one, it plays on the other), a
  fresh ticket for another node wins (the player is on the way there), otherwise the connected tank, otherwise the one seen first.
  The poll of the losing node kicks its tank there with `DUPLICATE` (D132).
- A ticket for the room where the account has its tank is noted on its row. If the tank leaves while that ticket is valid, the row
  becomes a ticket row, so the next `/play` doesn't send the player elsewhere while the old ticket could still be used.
- Phase 2 uses the list, together with the tickets not used yet (§4.1, step 7), for "one tank per account" and for the admin's list
  of players online. Each poll also kicks every account it lists that is banned or deleted (§4.4).
- From Phase 3 it also sets presence: IN_GAME, then back to ONLINE (if the lobby socket is still connected) or OFFLINE. The client
  keeps the lobby socket open during matches so it can still receive friend and party messages.
- After a lobby restart the first poll fills the list again. A node that is down has no players.

## 6. Data (`tanio_social`)

`player_card` (copy of nickname, avatar, level; filled by events) · `friendship` (two rows per friendship, at most 200 friends) ·
`friend_request` · `block` · `presence_session` · `ccu_history` · `chat_phrase` · `emoticon` · `guild_command` · guild tables
(`guild.md` §6) · guild match and contest tables (`guild-battles.md` §9) ·
`setting` (`mode.<MODE>.enabled`, `bots.enabled`, `bots.fill-to`, opening hours) · `outbox` /
`processed_event`. All columns: `database-schema.md` §6.

Parties, guild squads, queues and live presence are **memory only** (D3). After a lobby restart, clients
reconnect; parties are recreated by the client from the last party state it received, or rebuilt
by re-inviting.
