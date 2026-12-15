# Lobby (Social, Presence, Matchmaking)

Status: **DESIGN v3.2**. Service: `lobby-service` (`services.md`). Implements D22, D26, D27, D40–D42, D44, D52.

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
    POST game-server /internal/rooms/reserve {mode, roomId?, accounts[], team?} → seats reserved for 30 s
    for each member: battle-profile (player-service) → ticket (signed, 60 s) → push match.found
```

- **Join ticket** = a compact JWT (HS256, key shared by lobby and game-servers) with claims:
  accountId, nickname, node, roomId, team, guildId + guildRole + guild tag, battle-profile
  (player level, grade, feature levels, unlocked tank classes, VIP bonus, avatar, cannon shape,
  equipment slots with counts), ticketId, exp. The game-server checks the signature, node, expiry and
  single use. It needs no DB access on join.
- **Room rules** (D44): full rooms first, similar levels second. Rooms with fewer than 12 humans are filled first, the fullest one
  before the others. If all rooms have 12 or more, take the one whose average player level is nearest. So levels only
  matter when there are enough players. Bots don't count as players and never take a seat from a human.
- FFA-like modes don't need waiting: a player is placed within one matcher tick.
- Tag and Domination start with 12 players, or with 8 after 60 s of waiting. Others can join while the match runs.
- Team modes are balanced by team size first, then by the sum of player levels. A party (e.g.
  guild members queueing together) always lands on one team.
- One active game session per account: the lobby doesn't issue a new ticket while the
  game-server reports the account IN_GAME (protects equipment counts and rewards). Exception: a
  player who dropped out of a guild match gets a new ticket for the same room.
- Guild squads use their own queues and closed rooms (`guild-battles.md` §4).
- After death the client chooses Respawn (same room, handled in game) or Leave (back to the lobby).

## 5. Presence while in a game

The game-server reports `entered(accountId, roomId, mode)` and `left(accountId, roomId, reason)`
to the lobby. Presence becomes IN_GAME / back to ONLINE (if the lobby socket is still connected)
or OFFLINE. The client keeps the lobby socket open during matches so it can still receive friend
and party messages.

## 6. Data (`tanio_social`)

`player_card` (copy of nickname, avatar, level; filled by events) · `friendship` (two rows per friendship, at most 200 friends) ·
`friend_request` · `block` · `presence_session` · `ccu_history` · `chat_phrase` · `emoticon` · `guild_command` · guild tables
(`guild.md` §6) · guild match and contest tables (`guild-battles.md` §9) · `setting` (enabled modes, bots, opening hours) · `outbox` /
`processed_event`. All columns: `database-schema.md` §6.

Parties, guild squads, queues and live presence are **memory only** (D3). After a lobby restart, clients
reconnect; parties are recreated by the client from the last party state it received, or rebuilt
by re-inviting.
