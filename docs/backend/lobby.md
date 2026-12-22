# Lobby (Social, Presence, Matchmaking)

Status: **DESIGN v3.4** (2026-12-22, R31, R33). Service: `lobby-service` (`services.md`). Implements D22, D26, D27, D40–D42, D44, D52,
D111, D115, D116. Phase 2 builds only the matchmaking of §4.1–§4.3 and the list of §5; the rest comes in Phase 3.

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
| 1 | body `{mode, gameDataVersion}`. At most one call per 2 s per account; the mode exists and is switched on (`mode.<MODE>.enabled`) | 429 `PLAY_TOO_OFTEN`, 400 `VALIDATION_FAILED`, 409 `PLAY_MODE_CLOSED` |
| 2 | the account has a tank in a game (§5), or a ticket of the last 40 s that wasn't used yet → that node and room. The game-server needs no free seat for it. If the room is gone (409 `ROOM_GONE`), go on with step 3 | |
| 3 | otherwise choose a room by the rules above, only on nodes with the client's `gameDataVersion`, from the node status (§4.3) plus the seats this lobby reserved since then. No room with a free seat → a new room on the node with the fewest players | 409 `PLAY_GAME_DATA_MISMATCH` (no node has this version) |
| 4 | `POST /internal/reservations` on that node. 409 → the next room of step 3, at most 3 tries | 503 `PLAY_NO_ROOM` |
| 5 | `GET <player>/internal/players/{id}/battle-profile` (§4.2). The player is created if it doesn't exist yet | 403 `AUTH_BANNED`, 503 `PLAY_UNAVAILABLE` |
| 6 | sign the ticket. Remember account → node and room until the presence of the account arrives (§5), at most 40 s | |

Step 2 is what makes "one tank per account" hold across nodes: the game-server only sees its own tanks, and presence comes up to a
second late, so without the remembered tickets two quick calls could get tickets for two nodes. The lobby runs as one instance
(`architecture.md` §5), so this memory is enough.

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

- The nodes are in the settings file: `tanio.game.nodes` with id, internal address and WebSocket path.
- **Status**: the lobby asks every node `GET /internal/status` every second (`realtime-and-rooms.md` §10), with a timeout of 0.5 s.
  After 3 failures in a row the node counts as down: no placements there, and its players are removed from the list of §5.
- **Switches** (D116): `mode.FFA.enabled`, `bots.enabled` and `bots.fill-to` are numbers in this service's `setting` table, changed
  by the admin API. The status of a node contains the switches it has (D124); if they differ, the lobby sends them
  (`PUT /internal/switches`). A new or restarted node gets them within a second.
- **Players online**: one row per node and minute in `ccu_history`, from the status.
- A node that is draining or whose worker is slow (tick p99 above 40 ms) gets no new players.
- **Game data version**: the status shows it. During a release the nodes are updated one after the other, so old and new clients
  each find a node with their version (`realtime-and-rooms.md` §7).

## 5. Presence while in a game

The game-server reports `ENTERED` and `LEFT` (account, node, room, mode) to the lobby, every second in one call
(`realtime-and-rooms.md` §10). The lobby keeps them in memory (`InGameDirectory`): who has a tank where.

- Phase 2 uses the list, together with the tickets not used yet (§4.1, step 6), for "one tank per account" and for the admin's list
  of players online.
- From Phase 3 it also sets presence: IN_GAME, then back to ONLINE (if the lobby socket is still connected) or OFFLINE. The client
  keeps the lobby socket open during matches so it can still receive friend and party messages.
- After a lobby restart the list is rebuilt from `GET /internal/sessions` of every node. A node that is down has no players.

## 6. Data (`tanio_social`)

`player_card` (copy of nickname, avatar, level; filled by events) · `friendship` (two rows per friendship, at most 200 friends) ·
`friend_request` · `block` · `presence_session` · `ccu_history` · `chat_phrase` · `emoticon` · `guild_command` · guild tables
(`guild.md` §6) · guild match and contest tables (`guild-battles.md` §9) ·
`setting` (`mode.<MODE>.enabled`, `bots.enabled`, `bots.fill-to`, opening hours) · `outbox` /
`processed_event`. All columns: `database-schema.md` §6.

Parties, guild squads, queues and live presence are **memory only** (D3). After a lobby restart, clients
reconnect; parties are recreated by the client from the last party state it received, or rebuilt
by re-inviting.
