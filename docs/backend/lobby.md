# Lobby (Social, Presence, Matchmaking)

Status: **v4.3** (2026-12-25, R31, R33, R35, R43: checked against the code). Service: `lobby-service` (`services.md`). Implements
D22, D26, D27, D40–D42, D44, D52, D111, D115, D116, D131, D132, D135–D141, D146–D149, D154–D156. Phase 2 built the matchmaking of
§4.1–§4.4 and the list of §5 (step 2d, D131, D132), changed after the load test (D135). Phase 3 built the socket, presence, friends,
chat and the party (§2, §3, §7–§10; steps 3a and 3b, D146–D149) and the guilds (`guild.md` §7, step 3e, D154, D155). Phase 4 built
the guild squads and their queues (§11; steps 4g and 4h, D175, D179), Phase 5 the challenges at a time and the tournament squads
with their notifications (§3, §11; D183, D186), Phase 6 the room reserve (§4.4, D188). The waiting queue of §4 was not built: Tag
and Domination are match rooms that a player joins with `/play` (`game-modes.md` §8).

## 1. What the lobby does

| Feature | Details |
|---|---|
| **Presence** | ONLINE (in lobby) · AWAY · IN_GAME (mode) · OFFLINE (§7); no IN_QUEUE, as there is no waiting queue (§4). Pushed to friends and party members on change; guild members see it in `GET /social/guild` (D154) |
| **Login activity** | identity-service records every login attempt (`login_history`); lobby records every online period (`presence_session`: connect/disconnect time, IP, client version, disconnect reason) |
| **Friends** | request / accept / decline / remove / block; list shows live presence |
| **Party** (temporary) | up to 4 members, with a leader; invite / join / leave / kick / transfer; play together; same team in team modes. In FFA: same room, but no protection from each other. Memory only; gone on logout (D52, §10) |
| **Guild** (persisted) | `guild.md`: roles, join requests, invites, treasury, guild channel, leader broadcasts. REST + pushes over this socket |
| **Guild squads, challenges, contests** | `guild-battles.md`: 5 or 10 members form a squad for a guild vs guild match. Squads are memory only; scheduled matches and contests are stored |
| **Quick chat** | **predefined phrases** only, by id: no free text, so no moderation needed. Channels: friend (direct), party, guild, in-game room/team (sent via game-server) |
| **Emoticons** | by id; same channels as quick chat; shown above the tank in game |
| **Notifications** | Phase 3: friend request, party invite, guild invite/request/accepted/kicked, friend online (as `presence`), match found, notices of an admin. Phases 4–5: squads (as `squad`), guild challenges, the contest prize and the start of a tournament game (§3). Later: guild payout, reward box available, news posted, account warning |
| **Matchmaking** | room reservation and join tickets (§4.1, Phase 2); party placement and joining a friend (§10, Phase 3); match modes through `/play` too, and the guild squads' own queues (§4, §11, Phase 4) |

Catalogs of phrases and emoticons (id, key, localized text/sprite name, enabled) are stored in MySQL; the client loads them with
`GET /social/catalog` and loads them again when `hello` shows a new version (§9).

## 2. Connection (Phase 3, D137)

| # | Step |
|---|---|
| 1 | The client logs in over HTTP (identity-service) and gets an access JWT (30 min) |
| 2 | It opens `wss://<host>/ws/lobby?access_token=<jwt>&game_data=<version>&client=<app version>` (`client` is optional and only stored in `presence_session`; without `game_data` the handshake answers 400). Unity's WebSocket clients can't always set headers, so the token is in the query string; nginx doesn't log the query string of this location. nginx passes it to lobby-service: Spring WebSocket on its Tomcat, no other process |
| 3 | The handshake checks the JWT like every REST call (RS256 public key, expiry) and that the player card isn't hidden (banned or deleted). Refused with HTTP 401 or 403 before the upgrade |
| 4 | One socket per account: an older socket of the same account is closed with 4409. Its end changes nothing else: presence, party and the `presence_session` of the new socket go on |
| 5 | The lobby sends `hello` (§3); from then on it pushes. Pushes that come during the connect wait and follow `hello`, so nothing overtakes it |
| 6 | The socket lives longer than one access token: after each refresh the client sends `auth {accessToken}` of the same account. A socket whose newest token expired more than 60 s ago is closed with 4401. So a logout or a ban works within 31 minutes, as on REST; a ban that reaches the lobby (`AccountStatusChanged`) closes it at once with 4403 |
| 7 | Heartbeat: `ping` every 15 s; 45 s without any message closes the socket with 4408 |
| 8 | After a socket closed, presence turns OFFLINE only after 10 s without a new socket of the account (§7), and the party keeps the place for 60 s (§10). So a phone that changes networks doesn't flicker for its friends |

| Close code | Meaning | The client |
|---|---|---|
| 4400 | a message that can't be read, or more than 4 KB | reports a bug, reconnects |
| 1009 | a frame over 8 KB: Tomcat closes it before the lobby reads it | reports a bug, reconnects |
| 1003 | a binary frame: the lobby takes only text | reports a bug, reconnects |
| 4401 | the token expired | refreshes, reconnects |
| 4403 | banned or deleted | goes to the login |
| 4408 | 45 s silence | reconnects |
| 4409 | another socket of this account | doesn't reconnect by itself (another phone took over) |
| 4410 | closed by an admin | reconnects after a minute |
| 4429 | more than 20 messages in a second | reconnects after a few seconds |
| 1001 | the lobby stops (restart, release) | reconnects after 2–5 s |
| 1008 | the phone doesn't take its data (256 KB or 10 s unsent, or one send blocked 5 s) | reconnects after a few seconds |
| 1011 | a fault of the lobby, for example the database didn't answer (the handshake answers 503 then) | reconnects after a few seconds |

Limits per socket: a text frame up to 4 KB, 20 messages per second, and at most 256 KB or 10 s of data that couldn't be sent (a
slow phone is closed with 1008 instead of filling the memory).

## 3. Messages (Phase 3, D137)

```json
{ "t": "chat.quick", "rid": 17, "d": { "to": "party", "phraseId": 12 } }
```

`t` = type, `rid` = request id, `d` = data. A message with a `rid` gets `ok {rid, d?}` or `error {rid, d: {code, message}}`, with the
codes of the REST API (`http-api.md`). An unknown `t`, a missing or wrong field (an id that isn't a number above 0, a `to` that
isn't `party`, `guild` or `friend:<id>`) gets `error` with `VALIDATION_FAILED`. Pushes have no `rid`.

**What is stored goes over REST, what lives only in memory goes over the socket** (D137). Friends, requests, blocks, search, the
catalog and guilds are REST calls under `/api/v1/social/**` (validated, idempotent, in Swagger, `http-api.md`). Presence, chat,
emotes and the party are socket messages. A change made over REST is pushed over the socket too, also to the other side.

| Client → lobby | Purpose |
|---|---|
| `auth {accessToken}` | the renewed token (§2, step 6) |
| `ping` | answered with `pong` |
| `presence.set {status}` | `AWAY` when the app goes to the background, `ONLINE` when it's back (§7) |
| `chat.quick {to, phraseId}` · `emote.send {to, emoteId}` | `to` = `friend:<accountId>`, `party` or `guild` (§9) |
| `party.invite {accountId}` · `party.accept {inviteId}` · `party.decline {inviteId}` · `party.leave` · `party.kick {accountId}` · `party.promote {accountId}` | §10 |
| `party.play {mode}` | the leader: the whole party plays (§10) |
| `guild.broadcast {phraseId}` or `{emoteId}` | leader and vices, step 3e (`guild.md` §4) |
| `squad.open {size}` · `squad.join` · `squad.leave` · `squad.kick {accountId}` · `squad.ready {ready}` · `squad.close` | Guild War and Guild Clash squads, steps 4g and 4h (§11) |
| `squad.queue {mode?}` · `squad.unqueue` · `squad.accept {challengeId}` | the opener: the ranked queue or the clash queue, or a challenge to my guild (§11) |

| Lobby → client | When |
|---|---|
| `hello {me, friends, requests, party?, guild?, modes, catalogVersion, serverTime, squad?}` | after the connect: own card, friends `[{card, presence}]`, open requests `{incoming, outgoing}` (as `friend.request`), the open modes, the party if it still exists (as `party`), the own guild `{guildId, tag, role}` (3e; the rest with `GET /social/guild`), the catalog version (§9), the squad of my guild (4g, as `squad`) |
| `presence {accountId, status, mode?, roomId?}` | a friend or party member changed (§7) |
| `friend.request {id, card, createdAt}` (the sender's card) · `friend.added {card, presence}` · `friend.removed {accountId}` · `friend.request.gone {id}` | §8 |
| `chat.quick {from, channel, phraseId}` · `emote {from, channel, emoteId}` | §9 |
| `party.invited {inviteId, from, members, expiresAt}` (`from` and `members` are cards) · `party {partyId, leader, members, createdAt}` (`members` = `[{card, presence}]`, in the order they joined) · `party.gone {partyId, reason}` (`LEFT`, `KICKED`, `OFFLINE`, `ENDED`, `BROKEN`) | §10 |
| `match.found {mode, wsPath, ticket, expiresAt}` | after `party.play`, to each member, before the leader's `ok` (§10); to each starter of a guild match (§11) |
| `squad {squadId, guildId, opener, size, state, mode?, members, queuedAt?, guildMatchId?, createdAt, tournament?}` · `squad.gone {squadId, reason}` · `squad.closed {squadId, guildId}` · `squad.failed {code, message, accountIds}` | §11 |
| `guild.updated {guildId}` · `guild.broadcast {from, phraseId?, emoteId?}` | step 3e: something of my guild changed, or I joined or left one (the client loads `GET /social/guild` again) · a broadcast of the leader or a vice (`guild.md` §4) |
| `notify {kind, data}` | `NOTICE {text}` from an admin to everybody online (3a); 3e: `GUILD_INVITE {inviteId, guild, invitedBy}` (cards) to the invited player, `GUILD_REQUEST {requestId, guildId, card}` to leader and vices without a block with the player (once an hour for the same request), `GUILD_ACCEPTED {guildId}` to the accepted player, `GUILD_KICKED {guildId}` to the kicked one; 4g: `GUILD_CHALLENGE` (the challenge, as `GET /social/guild/challenges`) to the leader and vices of the challenged guild, `GUILD_CHALLENGE_DECLINED` to who challenged; 5c (D183): `GUILD_CHALLENGE_AGREED` to the leader and vices of who challenged, `GUILD_CHALLENGE_CANCELLED` (taken back, called off, or a guild disbanded) to those of the other guild, after the reminder to every member of both, `GUILD_CHALLENGE_SOON` to every member of both guilds 5 min before the time; 5d (D184): `CONTEST_PRIZE {contestId, name, place, treasuryBlue, box}` to the members of an active guild when its contest prize is paid; 5f (D186): `CONTEST_MATCH_SOON {contestId, name, round, slot, gameNo, finalSlot, startsAt, opponent}` (the other guild's badge) to the roster of each guild when its tournament squad opens, 3 min before the game. More kinds later (§1) |
| `pong` | answer to `ping` |

## 4. Matchmaking

Every mode places at once: one player with `/play` (§4.1), a party with `party.play` (§10), also the match modes Tag and
Domination. The waiting queue below was the plan for the match modes and is **not built**: a match room takes players at any time
and starts a match when each team has enough humans (D163, `game-modes.md` §8). Guild squads have their own queues (§11).

```
queue.join(mode) → MatchQueue[mode] (party = one unit with size k)
Matcher tick (every 500 ms):
  for each unit (oldest first):
    room = pick room on any game node: same mode, free seats ≥ k (team modes: one team with ≥ k free seats),
           pick by the room rules below → otherwise ask the least-loaded node to create one
    POST game-server /internal/reservations {mode, roomId?, accountIds, withAccount?} → seats held for 30 s, team chosen there
    for each member: battle-profile (player-service) → ticket (signed, 30 s) → push match.found
```

- **Join ticket**: §4.2. The game-server checks signature, node, room, expiry and single use; it needs no database on join.
- **Room rules** (D44): full rooms first, similar levels second. Rooms with fewer than 12 humans are filled first, the fullest one
  before the others. If all rooms have 12 or more, take the one whose average player level is nearest. So levels only
  matter when there are enough players. Bots don't count as players and never take a seat from a human.
- **Soft cap**: the lobby places players into a room only up to 18 humans (FFA, `modes/ffa.json`; 2 Teams: 9 per team). The last 2
  of the 20 seats are for joining a friend (§10).
- No player waits in a queue: a player is placed at once (§4.1). Only guild squads queue (§11).
- Tag and Domination: a match starts when each team has 3 humans (`minHumans` of the mode file); players join at any time, and
  in the intermission they wait for the next match (D163).
- Team modes are balanced by team size first, then by the sum of player levels. A party (e.g.
  guild members playing together) always lands on one team.
- **One tank per account** (D115): a player who still has a tank in a game, or a ticket that wasn't used yet, gets a ticket for the
  same node and room, and the new connection takes the tank over. So equipment counts and rewards can't be used twice. The same rule
  brings a player who dropped out of a guild match back into it.
- Guild squads use their own queues and closed rooms (`guild-battles.md` §4).
- After death the client chooses Respawn (same room, handled in game) or Leave (back to the lobby).

### 4.1 Built first (Phase 2): `POST /api/v1/play`

Phase 2 needs tickets before the lobby socket exists (D111). A player alone in an endless mode never waits, so one REST call is
enough. Phase 3 adds `friendId` (joining a friend, §10), the equipment counts in the battle profile (step 3d, D143) and `party.play`
(§10), which runs the same steps for k accounts.

| # | Step | Refused with |
|---|---|---|
| 1 | body `{mode, gameDataVersion, friendId?}` (`friendId`: §10). At most one call per 2 s per account, and never two at the same time (a call may take longer than 2 s); the mode is a known mode and not a guild mode (a Guild War room is closed: only guild matches, D174; the way back of step 3 still works); the lobby hasn't heard of a ban (§4.4) | 429 `PLAY_TOO_OFTEN`, 400 `VALIDATION_FAILED`, 409 `PLAY_MODE_CLOSED`, 403 `AUTH_BANNED` |
| 1a | an account without a place (step 3) needs steps 4 and 5 to find at least one target, already here, without asking player-service: when every room is full, each waiting phone asks again every few seconds, and the load test showed that these calls kept player-service and MySQL busy (D135). The level only orders the rooms, so the answer is the same for every level | 409 `PLAY_MODE_CLOSED`, 503 `PLAY_NO_ROOM`, 409 `PLAY_GAME_DATA_MISMATCH` |
| 2 | `GET <player>/internal/players/{id}/battle-profile` (§4.2). The player is created if it doesn't exist yet. First, so a banned account gets nothing, not even its own room. A profile without a nickname or without 8 bonus values is a bug: logged, no ticket | 403 `AUTH_BANNED`, 503 `PLAY_UNAVAILABLE` |
| 3 | the account has a tank in a game (§5), or a ticket of the last 40 s → a reservation in that room, if its node is up. The node needs no free seat for it and takes it also while draining or with the mode switched off. Another game data version, a refusal or a failed call → first `POST /internal/kick` with `DUPLICATE` on that node (the old tank ends, its tickets are void), then step 4. With `friendId` the seat in the friend's room is reserved first (steps 5 and 6), and only then the own place is given up this way (§10) | 503 `PLAY_UNAVAILABLE` (the kick failed) |
| 4 | the mode is switched on (`mode.<MODE>.enabled`) | 409 `PLAY_MODE_CLOSED` |
| 5 | choose rooms by the rules above (in detail: §4.4) from the node status (§4.3) plus the seats this lobby reserved in the last 3 s. Then a new room on the node with the fewest players | 503 `PLAY_NO_ROOM` (no node is up), 409 `PLAY_GAME_DATA_MISMATCH` (no node has this version) |
| 6 | `POST /internal/reservations`. Any refusal or failed call → the next room of step 5, at most 3 tries | 503 `PLAY_NO_ROOM` |
| 7 | sign the ticket. Its issue time is after the second of the last kick the lobby sent for the account, because a node refuses tickets of the kick's second (D132, D149). Remember account → node and room until the node lists the account (§5), at most 40 s | |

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
 "look":{"avatar":"","cannonShape":"","skin":"SKIN_Tiger"},"profileVersion":17,"equipment":{"MINE":7,"LEVEL_UP":1}}
```

- `bonusPct` = feature bonus + VIP bonus per stat, already cut at `bonus.cap-pct` (`progression.md` §4.2). The game-server only
  multiplies; it knows no persistent rules.
- `classes`: all classes unlocked on the account, the five free ones included.
- `equipment`: item code → owned, for the filled equipment slots in slot order; used-up slots are left out (step 3d, D143). The lobby
  cuts each count at the per-match limit of its game data and leaves out codes it doesn't know (`economy-and-shop.md` §4.1).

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
| `items` | equipment for the visit: item code → uses, at most the per-match limit (step 3d, D143). Missing in tickets of an older lobby = none |
| `guild`, `gtag` | guild id and tag (step 3e, D155); missing without a guild or from an older lobby |
| `grole` | the role in the guild: `LEADER`, `VICE` or `MEMBER` (step 4f, D173); leader and vice may give battle commands (`guild.md` §4). Missing without a guild or from an older lobby: no commands |
| — | no team: the game-server chooses it at the reservation (`game-modes.md` §6) |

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
| Taken seats of a room | humans + held seats (status) + reservations of this lobby in the last 3 s (the status shows them up to 2 s later). Only rooms below the soft cap; in a team mode also only rooms where one team has the k seats below its soft cap (9 in 2 Teams, 5 in 4 Teams; `teams` in the status; the game-server still decides, D150) |
| Order of rooms | below 12 taken: the fullest first. Then the rooms with 12 or more: the nearest average level first. Ties: node id, room id |
| New rooms | after the rooms, on every usable node that hasn't opened all its rooms (`maxRooms` in the status; 0 from an older node: it may): the fewest players (plus recent reservations) first, then the fewest rooms. A node with all its rooms would only refuse (D135) |
| Room reserve | (step 6a, D188) while the free rooms of the nodes that play Guild War (of the client's game data version) are no more than the rooms held for tournament games, only those games open a new room there; the others use rooms with seats, nodes without Guild War, or get `PLAY_NO_ROOM`. The guild queues start only as many groups as there are rooms above the reserve (§11). Details: `guild-battles.md` §5.3 |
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
`setting` (`mode.<MODE>.enabled`, `bots.enabled`, `bots.fill-to`, opening hours, guild and contest numbers: `database-schema.md` §2) ·
`outbox` / `processed_event`. All columns: `database-schema.md` §6.

Parties, guild squads, queues and live presence are **memory only** (D3). After a lobby restart, clients
reconnect; parties are recreated by the client from the last party state it received, or rebuilt
by re-inviting.

## 7. Presence (Phase 3, D138)

| Status | Set by |
|---|---|
| ONLINE | a socket is open, and the player has no tank in a game |
| AWAY | the client with `presence.set`, for example when the app goes to the background. The next `presence.set {ONLINE}` ends it |
| IN_GAME, with mode and room | the node polls list a tank of the account (§5), connected or waiting 30 s for its player, with or without a socket. Friends see the room id (D22), so they can join (§10) |
| OFFLINE | no socket for 10 s and no tank in a game |

- **Who sees it**: friends and members of the same party, pushed; members of the same guild, when they load `GET /social/guild`
  (step 3e, D154: not pushed). Nobody else, and never a blocked player, in both directions. Strangers see no "last seen".
- **Pushes**: `presence` goes to every watcher with a socket. The first change of an account is pushed at once, later ones at most
  once per second (the newest status wins). A node publishes its sessions every second and the lobby polls every second, so a friend
  sees IN_GAME within 3 s, usually 1–2 s.
- **Memory**: one `PresenceBook` (account → socket, status, mode, since), as the lobby runs as one instance. After a lobby restart the
  phones reconnect; open `presence_session` rows are closed with the reason `LOBBY_RESTART`.
- **Stored**: one `presence_session` row per socket (connect, disconnect, IP, client version, reason; kept 90 days), and
  `player_card.last_seen_at` at each connect and when OFFLINE starts (the claim of a guild lead, `guild.md` §7.1).

## 8. Friends, blocks, cards, search (Phase 3, D139)

| Rule | Value |
|---|---|
| Friends | at most 200; a friendship is two rows of `friendship`, written and deleted together |
| Request | by `nickname#tag` or by account id; at most 50 open outgoing requests; open for 30 days. A request to someone who already asked you makes you friends at once |
| Refused | an unknown name or account, or a hidden card: 404 `PLAYER_NOT_FOUND`; yourself: `VALIDATION_FAILED`; already friends: `FRIEND_ALREADY`; blocked in either direction, or the other one has 200 friends: `FRIEND_NOT_POSSIBLE`, one code for both, so a block can't be found out; 200 own friends or 50 open requests: `FRIEND_LIMIT`. Order: friends already → the other one's open request (friends at once, if both have room) → my open request (the same answer) → my limits → block → the other one's limit. So `FRIEND_LIMIT` never depends on a block, and a request can't exist next to a block (the block deleted it) |
| Accept, decline, cancel, remove | accept or decline by the receiver, cancel by the sender, remove by either friend. Each one pushes to both sides. A request that is gone, or whose sender is banned or deleted now: 404 `FRIEND_REQUEST_NOT_FOUND`. Accept checks the limits again |
| Locks | every change between two players locks both cards, the lower account id first: an exception to rule 3 of `database.md` §5, named there. So the limits hold, and two crossing requests become one friendship. A card that hasn't arrived yet is made empty (version 0, not visible) so it can be locked |
| Block | at most 500 (`BLOCK_LIMIT`). Deletes the friendship and the open requests in both directions, and the party invites. Presence is hidden both ways; chat, emotes, invites and requests of a blocked player are dropped without telling it. Two members of one party: §10 |
| Cards | `player_card`: nickname, tag, avatar, level, VIP, guild (3e); filled by `ProfileChanged` (player), which player-service also sends for a new player. There's no production data from before (D133), so nothing else fills it. Hidden cards (banned or deleted) are never shown, with one exception: the own block list, so a block can be lifted |
| Search | `GET /social/players/search?q=`: `Name#0042` exactly, otherwise a nickname prefix of 3 or more characters; at most 20; never hidden cards and never the one who searches. A player who blocked you is found like anybody else; a request to it gets `FRIEND_NOT_POSSIBLE`. So neither the search nor the request shows a block |

## 9. Quick chat, emotes, catalog (Phase 3, D140)

- **Only ids** (D22): no free text between players, so nothing to moderate.
- **Channels** in the lobby: `friend:<accountId>` (friends, both online), `party`, `guild` (step 3e: the members online, without
  players who have a block with the sender either way). In a room: everyone or the own
  team, through the game-server (step 3c, `game-protocol.md`), shown above the tank.
- **Nothing is stored**; only receivers with a socket get it. In the lobby a blocked player never gets a message: a block ends the
  friendship, and two members who block each other aren't in one party any more (§10). The game-server knows no blocks: the roster
  has the account id of every tank (`RosterAdd`), and the client hides what comes from players it blocked (it has the list from
  `GET /social/blocks`).
- **Pushes**: `chat.quick {from, channel, phraseId}` and `emote {from, channel, emoteId}`, `channel` = `friend`, `party` or `guild`;
  never to the sender, who gets `ok`.
- **Guild broadcast** (3e): `guild.broadcast {phraseId}` or `{emoteId}` (exactly one) of the leader or a vice, else
  `GUILD_NOT_ALLOWED`; one per guild in 10 s, else `CHAT_TOO_OFTEN`; it counts in the rate below. Pushed as `guild.broadcast {from,
  phraseId?, emoteId?}` to the members online, without the sender and players with a block either way.
- **Refused** with `VALIDATION_FAILED`: an id that isn't in the catalog (or is switched off), `friend:<id>` of somebody who isn't a
  friend, `party` without a party, `guild` without a guild.
- **Rate**: 5 messages per 5 s per account (a new socket doesn't start again), chat and emotes together, checked first (D190);
  more → `error CHAT_TOO_OFTEN`. A refused message doesn't count.
- **Catalog**: `GET /social/catalog` → `{version, phrases [{id, code, text {en, ko}}], emotes [{id, code, sprite}], commands [{id,
  code, text {en, ko}, needsPing}]}`, only enabled entries, with an ETag. `hello` carries the version (the first 16 hex characters of
  the SHA-256 of the catalog), so the client loads it again only after a change. The lobby reads the tables again every 60 s and at
  once after an admin change. Ids are fixed by hand and never used again. An admin switches entries on and off; texts change with an
  SQL file. Start (`db/seed.sql`): 20 phrases (English and Korean) and 12 emotes (`sprite` = the client's sprite name).
- **Battle commands** (step 4f, D173): the third list, `guild_command`, with the same version and admin switch. Ids 1–255 (one byte
  in the game protocol). `needsPing` = the client asks for a point on the map before it sends the command (`GuildCommand`,
  `game-protocol.md` §4). Start: 10 commands (Attack, Defend, Look here with a point; Follow me, Regroup, Retreat, Capture A–D).

## 10. Party and playing together (Phase 3, D141)

| Rule | Value |
|---|---|
| Size | 2–4 players, memory only (D52); one party per player |
| Invite | the leader (or a player without a party, who becomes the leader) invites a friend or (3e) a guild member who has a socket and isn't in a party, and who has no block with any member, in either direction (a block ends only the friendship of the two, and may be older than the party). The leader gets `ok {inviteId}`, the friend `party.invited {inviteId, from, members, expiresAt}`, valid 60 s; the same invite again gets a new time. An invite belongs to the inviter's party of that moment; the invites of a player without a party belong to the party that the first accepted one creates (the inviter needs a socket then) |
| Accept, decline | `party.accept {inviteId}` joins the party, and leaves a party the player was in before (`party.gone LEFT` there). `PARTY_INVITE_GONE`: the invite ran out or was declined, its party ended, its inviter no longer leads it or joined another party, or a member has a block with the player now. `party.decline` tells the inviter nothing |
| Leave | `party.leave` (also without a party: `ok`), or a socket gone for 60 s. A leader who leaves passes the lead to the member who joined first; with one member left the party ends |
| Kick, promote | the leader; `accountId` must be another member, else `VALIDATION_FAILED` |
| Block | a block between two members: if the one who blocks leads, the other one is kicked; otherwise the one who blocks leaves. Open invites between them are gone |
| Errors | `error` with `PARTY_NOT_LEADER`, `PARTY_FULL` (4), `PARTY_INVITE_GONE`, `PARTY_INVITE_NOT_POSSIBLE` (offline, in another party, not a friend, or blocked: one code, as `FRIEND_NOT_POSSIBLE`), `PARTY_NOT_READY {accountIds}` (`party.play`, below). All with 409 in `http-api.md` |
| Pushes | `party {partyId, leader, members [{card, presence}], createdAt}` to every member after each change; `party.gone {partyId, reason}` to the one who is no longer a member: `LEFT`, `KICKED`, `OFFLINE` (no socket for 60 s), `ENDED` (the last member, when the others are gone), `BROKEN` (an admin). `party.gone` goes before `party`, so a player who moved to another party gets the new one last. Members see each other's `presence`, also when they aren't friends (§7). A socket that comes back within 60 s gets the party in `hello` |
| Play | `party.play {mode}` by the leader, within 1 s. **First, all or nothing**: the lobby takes the play lock of §4.1 step 1 of every member (so no `/play` of a member runs at the same time), and every member must be ready: a socket, **no place** (no tank in a game and no ticket of the last 40 s, §4.1 step 3), the game data version of the leader's socket (from the socket address, §2), no ban the lobby knows of. Otherwise nothing happens and the leader gets `PARTY_NOT_READY` with the account ids. **Then** the battle profile of each member (§4.1 step 2): a member banned meanwhile → `PARTY_NOT_READY` with its id, and nobody plays (D148). **Then** the steps of §4.1 for k accounts: one room with k free seats below the soft cap, chosen by the average level (2 Teams, step 3c: the game-server puts all k on one team, `game-modes.md` §6), one reservation for all, a ticket for each, and `match.found` to each member before the leader's `ok`. Right before the reservation and again before the first ticket the lobby checks that the party is still the same and nobody was banned; otherwise `PARTY_NOT_READY` with those ids, no ticket for anybody, and the held seats run out (D149). A member that missed `match.found` (its socket dropped) calls `/play`: step 3 sends it to the party's room with its ticket of the last 40 s |
| Join a friend | `POST /play {mode, gameDataVersion, friendId}`: a seat in the room where a friend plays this mode now (a friend, or since step 3e a member of the same guild without a block either way). The seat comes first; only then the own place, if it is elsewhere, is given up (§4.1 step 3), so a refusal keeps the own tank (D149). The reservation has `withAccount: friendId`: the game-server takes the joiner up to all 20 seats (the 2 above the soft cap are for this), in 2 Teams on the friend's team up to 10 (a joiner whose tank plays on the other team of that room can't switch: `PLAY_FRIEND_ROOM_FULL`; it leaves first, D151). Refused: the friend plays no game of this mode, isn't a friend, or its tank left the room meanwhile (`FRIEND_GONE` of the game-server) → 409 `PLAY_FRIEND_NOT_IN_GAME`; the room is full, closed, or its node is down or drains → 503 `PLAY_FRIEND_ROOM_FULL`; the friend's node has other game data → 409 `PLAY_GAME_DATA_MISMATCH` |

After a game each member comes back to the lobby alone (Leave); the party is still there, and the leader can play again when all are
back. A party survives a lobby restart only on the phones: they send the invites again.

## 11. Guild War and Guild Clash squads (Phase 4, steps 4g and 4h, D175, D179)

A squad is the list of starters of one guild for a guild match (`guild-battles.md` §3). Like a party it lives only in the lobby's
memory: a lobby restart ends every squad (a match that runs goes on; its starters get back in with `/play`).

| Rule | Value |
|---|---|
| Open | `squad.open {size}` by the leader or a vice: 5 (ranked or a challenge) or 10 (a challenge). One squad per guild (`GUILD_SQUAD_EXISTS`). The opener is a member, and ready from the start |
| Who plays | a member of the guild for `guild.treasury-member-hours` (24 h, `GUILD_WAR_TOO_NEW`), so a guild can't borrow players for one match. Every member of the squad is a starter; at most `size` join (`GUILD_SQUAD_FULL`), and the opener kicks to choose |
| Join, ready | `squad.join` while the squad forms (`GUILD_SQUAD_BUSY` in the queue or at the start, `GUILD_SQUAD_PLAYING` in a match); a squad of another guild that the player is still in is left first. `squad.ready {ready: true\|false}`; not ready takes a queued squad out of the queue |
| Leave | `squad.leave` (also without a squad: `ok`), `squad.kick {accountId}` by the opener, a socket gone for 60 s, or no longer a member of the guild (both checked every second, not while the squad starts or plays: a short failure of the guild directory can't end a match's squad). The opener leaving or `squad.close` ends the squad. Nobody leaves during the second of a start (`GUILD_SQUAD_BUSY`) |
| Queue | `squad.queue {mode?}` by the opener: `GUILD_WAR` (the ranked queue, also without a mode) or `GUILD_CLASH` (else `VALIDATION_FAILED`); a squad of 5, full and everybody ready, `mode.<mode>.enabled` on, in `guild-war.open-hours`, which both queues share (`PLAY_MODE_CLOSED`, `GUILD_WAR_QUEUE_CLOSED`). For the war the guild's rating is read then. A queued squad that queues for the other mode moves; `squad.unqueue`. When its mode goes off or the hours end, a queued squad forms again |
| Matching | every second. War: the longest waiting squad first, another queued squad whose rating is at most 100 away, plus 50 for every 15 s of the longer wait, any after 2 min; Blue = the squad that waited longer. Clash: every 4 squads in the order of their wait, and the 3 left when the first of them has waited 60 s; teams 1–4 in that order, no rating. One squad per guild, so a guild never meets itself. While rooms are held for tournament games (§4.4, D188) the queues start only as many groups as there are free rooms above them; the other squads keep their time in the queue, and a start held back meanwhile goes back to its queue |
| Challenge | `squad.accept {challengeId}` by the opener of the challenged guild: an open challenge to my guild, or an agreed one at a time from 5 min before its time to 10 min after it (`GUILD_CHALLENGE_GONE`, `GUILD_CHALLENGE_NOT_YET`, D183), my squad and the challenger's both full, ready and of its size (`GUILD_SQUAD_NOT_READY`, `GUILD_CHALLENGER_NOT_READY`, `GUILD_SQUAD_SIZE`). Blue = who challenged. The opener's `ok` comes first, then the squads `STARTING` |
| Start | the squads are `STARTING`. On a thread of its own (the socket timer never waits) the lobby takes the play lock of every starter and checks them as `party.play` does (a socket, no place, the game data version of most starters, of two as common the newer; not banned); stores the guild match (every starter still a member for 24 h; no open guild match of either guild, D190; the challenge `ACCEPTED`; a start whose squads formed again meanwhile stops without a match); opens a new closed room with the lineup (and the match's rule set) on a node that plays the mode, at most 3 tries; marks the room in the match (`RESERVED`; a match that an admin ended meanwhile → `GUILD_MATCH_ENDED`); signs a ticket for each (`EQUAL` stats: no bonuses, every class, no items, D183). Then `match.found` to each starter and the squads `PLAYING`. From the tickets on the match is played, whatever fails after that: a starter without its `match.found` gets back in (below). A start that hangs for 2 min: the squads form again; each start has a number, so a start that ends later never changes squads that started anew |
| Failure | `squad.failed {code, message, accountIds}` to each squad, with only its own starters in `accountIds`, then the squads as they are back; the opener stays ready. `GUILD_WAR_NOT_READY`: the named starters aren't ready any more, their squad forms again, the others go back to their own queue with their place (if they were queued; a squad of the clash queue that started a challenge goes back to the clash queue). Any other code (`PLAY_NO_ROOM`, `GUILD_MATCH_ENDED`, …): all the squads form again. A stored match whose starters got no ticket is `VOID` (`NO_ROOM`, else `START_FAILED`), and its challenge is open (or agreed) again |
| The end | the result, the timeout or an admin ends the match: its squads form again, only the opener ready. A squad that plays for 1 h forms again anyway (the end got lost) |
| Tournament | (step 5f part 2, D186, `guild-battles.md` §5.3) the lobby opens a squad for each guild of a tournament game 3 min before it is due, of the tournament's `playersPerSide`, with `opener` 0 and `tournament {contestId, round, slot, gameNo, dueAt}`. A squad of the guild that forms or is queued closes for it (`squad.gone CONTEST`); the check-in already takes it out of the queue. Only the guild's roster players join (`GUILD_SQUAD_ROSTER`); a member leaves, and a leader or a vice kicks (`squad.kick`; the queue, the close and the accept stay refused, `GUILD_SQUAD_NOT_OPENER`). It starts by itself: both squads full and ready, or from 2 min after the due time both with 60 % ready, and then only the ready ones play. A start through `PlayService` as above (`mode.GUILD_WAR.enabled`, mode `GUILD_WAR`); stored only while the game is due (`squad.failed CONTEST_GAME_DECIDED`); a failed start tries again 20 s later. It ends (`squad.gone CONTEST`) at the end of its match, when its game is no longer due, at the tournament's end or cancel, or 20 min after its fewer start without one. A lobby restart opens it again in the next run of the tournaments. The same game at a new time (a replay, a lost start) keeps its squad and members, with the new times |
| Back in | a starter whose app dropped calls `POST /play {mode}` with the mode of its match (`GUILD_WAR` or `GUILD_CLASH`, another mode is `PLAY_MODE_CLOSED`): a ticket for the same room while the match is open (also when the mode was switched off), `PLAY_GUILD_MATCH_OVER` at its end screen or when the room is gone, `PLAY_UNAVAILABLE` (503, try again) when its node doesn't answer |
| Pushes | `squad {squadId, guildId, opener, size, state, mode?, members [{card, ready}], queuedAt?, guildMatchId?, createdAt, tournament?}` to every online member of the guild after each change (`state` = `FORMING`, `QUEUED`, `STARTING` or `PLAYING`; `mode` = the queue or the match, null while it forms); `squad.gone {squadId, reason}` to who is no longer in it: `LEFT`, `KICKED`, `OFFLINE`, `NOT_MEMBER`, `CLOSED` (the opener closed or left it), `BROKEN` (an admin), `CONTEST` (a tournament squad opened, or a tournament squad ended); `squad.closed {squadId, guildId}` to the guild when it ended. `hello` has the squad of my guild. A push that fails (the cards come from MySQL) is only logged: the squad changed anyway, and a start goes on (D190) |
