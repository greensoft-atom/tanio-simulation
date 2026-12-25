# Guild (persistent team)

Status: **v1.7** (2026-12-25, R43), all built: §7 in step 3e (D154–D156), the win exp in step 4e (D171), the treasury (§3, §8)
in step 4f (D172), battle commands and the tags on cards and boards (§4, §9) in step 4f, part 2 (D173), the guild boards with
the guild battles (steps 4g and 5b, D175, D182).
Implements D27, D52, D57 and D144
(requirements R7, R12). Service: `lobby-service`, module `guild`, schema `tanio_social`. Numbers marked **(default)** are starting
values in config/seed data. Phase 3 builds the part in §7 (step 3e).
Guild vs guild matches and contests: `guild-battles.md` (D40–D43, D61).

R7 calls this "team (guild)". In these docs it's **guild**, because "team" already means the side in
a team-mode room (Blue/Red/…).

## 1. Roles and membership

| Role | Count | Can |
|---|---|---|
| **Leader** (president) | 1 | everything below, plus: promote/demote vice, transfer leadership, distribute the treasury, edit settings, disband |
| **Vice-leader** (vice-president) | up to 2 **(default)** | accept/reject join requests, invite, kick members (not vices), send battle commands and broadcasts, open war squads, challenge other guilds, register for contests |
| **Member** | rest | play, chat (predefined), leave |

| Action | Rule |
|---|---|
| Create | player level ≥ 10, cost 500 blue gems **(default)**, unique name (3–16 chars) and tag (2–4 chars, shown as `[TAG]`), both with the profanity filter (the blocked words of player-service). Steps that never lose gems: `database.md` §5 |
| Join policy | `OPEN` (join at once), `REQUEST` (needs approval, default), `CLOSED` (invite only) |
| Join request | player → guild; leader or vice accepts or rejects; expires after 7 days; max 5 pending per player |
| Invite | leader or vice → player; the player accepts or declines; expires after 7 days; at most 50 open per guild; no lowest level |
| Leave / Kick | at any time. A player who leaves or is kicked can't join another guild for **24 h** (no treasury hopping) |
| Transfer leadership | leader → a member or vice; the old leader becomes a vice if there's a place. If the leader is inactive for 14 days, any vice can claim it, without vices any member (D154) |
| Disband | leader only, once no other members are left; the treasury must be empty. A leader alone who leaves disbands too |
| One guild per player | enforced by a unique key on `guild_member.account_id` |
| Member cap | 20 + 2 × (guild level − 1), max 50 **(default)** |

All changes are REST commands to lobby-service (`http-api.md`) and are pushed to online members
over `/ws/lobby` (`guild.updated`).

## 2. Level, stats, leaderboard

- **Guild exp** comes from members' **team-mode** results (2 Teams, 4 Teams, Tag, Domination):
  +10 per member win, +1 per member kill **(default)**. Guild level 1–20 (table
  `guild_level_rule`), 1,000 × level exp to the next one **(default)**, 190,000 in total.
- **Stats** (`guild_stats`): matches, wins, kills, member play time, rating, ranked wars; guild points per week and season in
  `guild_points`.
- **Guild boards** (lobby-service, not ranking-service): `GET /social/guild-boards?board=rating|week|season-points`: by the
  guild war rating, the guild points of this game week, or of this season (`guild-battles.md` §4, §5.1).
  The game-server copies `guildId` from the join ticket into each result, and guild names arrive
  through the `GuildChanged` event.

## 3. Rewards from team-based matches and distribution by the leader

R7: "team leader would share the team's rewards gained in team based matches with every team
members and he would assign specific amounts to each member."

Built in step 4f (D164, D172; §8). The numbers are settings that an admin may change (`administration.md` §5).

1. **Earning** (guild wars, clashes and contests have their own amounts, `guild-battles.md` §6): ranking sends one `MatchRecorded`
   when all final lives of a counted match are stored (`ranking.md` §11). A guild earns if ≥ 2 of its members won, were `qualified`
   and have been members for ≥ 24 h, and **none of its members was on a losing team**: (20 blue × those members + 1 × their kills)
   × (100 + `treasury_bonus_pct` of the guild level, 2 % per level) / 100, rounded down **(default)**. This is extra, on top of the
   players' personal rewards. It goes into the **guild treasury** (blue gems only), not to the players directly.
   - Limit: at most **1,000 blue per guild and game day** **(default)** (`guild_daily`), so friendly guilds can't farm.
   - The membership is the one when the event arrives: a player who left the guild since neither earns nor blocks. A member who left
     the match room before the end still counts on its team: leaving the losing team doesn't free the income (D172).
   - Every guild with a qualified member counts the match in `guild_stats` (matches, wins, kills, play time), also without income.
   - 2 Teams and 4 Teams are endless and have no winner. They give guild exp for kills, but no treasury
     income. So the treasury starts to grow when Domination opens (`game-modes.md` §4).
2. **Distribution** (only the leader, not the vices): the leader sends `POST /social/guild/treasury/distribute {allocations:
   [{accountId, amount}] (1–50), phraseId?}` with an `Idempotency-Key` (a predefined phrase, because free text between players isn't
   allowed, D22). In one transaction under the guild lock:
   - sum ≤ treasury, each amount 1–1,000,000, nobody twice, each recipient a member for ≥ 24 h and not banned or deleted
   - each recipient gets at most **1,000 blue per game day from all guilds** **(default)** (`guild_payout_daily`); all or nothing
   - debit the treasury with a `PAYOUT` row of the ledger per allocation
   - write a `guild_payout` row and insert a `GuildPayoutIssued` into the outbox per allocation
3. **Credit**: player-service consumes `GuildPayoutIssued` and credits the member's blue wallet with `wallet_tx(GUILD_PAYOUT)`,
   reference = the payout id, once. Also for a member who was banned or left the guild since: the gems have left the treasury.
4. **Transparency**: every member sees the balance, today's income, the daily cap and the ledger, newest first, with the receiver
   and the phrase of each payout (`GET /social/guild/treasury?limit=&cursor=`).
5. **The end of a guild**: the last member (the leader) can't disband or leave while the treasury has gems
   (`GUILD_TREASURY_NOT_EMPTY`); it pays itself out first, within its daily limit. When an admin disbands a guild, or the account of
   its last member is deleted, the rest is written off with a `DISBAND` row of the ledger.
6. **Admins** correct the balance (+ or −, never below 0) with a reason (an `ADMIN` row, reference = the audit id). The nightly guild
   check compares each balance with its newest ledger row (`administration.md` §4.5).

## 4. Leader commands and broadcasts

| Where | What | How |
|---|---|---|
| In a battle room (team modes) | **battle commands** of the catalog: Attack, Defend, Look here (with a point on the map), Follow me, Regroup, Retreat, Capture dominator A–D | client → game-server `GuildCommand {commandId, flags, point}` (`game-protocol.md` §4). The server checks the role (leader or vice) from the ticket, allows 1 per 3 s, and relays `GuildOrder` to the members of the **same guild on the same team in that room**, the sender too (§9) |
| Anywhere (lobby) | **broadcast** of a predefined phrase or emote to all online members | `/ws/lobby` `guild.broadcast {phraseId \| emoteId}`, leader/vice, 1 per 10 s |
| Guild channel | every member: predefined quick chat and emotes (no free text, D22) | `chat.quick {to: "guild", phraseId}` |

The join ticket carries the guild id, tag and role (`guild`, `gtag`, `grole`, `lobby.md` §4), so the game-server needs no lookup.
The `[TAG]` is shown next to the nickname in rooms, on the profile card and on the player boards (§9).

## 5. Matchmaking with guilds

Guild members who play **together as a party** (2–4 players, D52) are placed on the same team: one reservation, never split. In
2 Teams every placement goes to the smaller team if the whole party fits there, and bots even out the sizes (`game-modes.md` §6).

For guild vs guild matches the guild forms a **squad** of 5 or 10 instead (`guild-battles.md` §3).

## 6. Data (`tanio_social`)

`guild`, `guild_member`, `guild_join_request`, `guild_invite`, `guild_cooldown`, `guild_level_rule`, `guild_stats`, `guild_points`
(per week and season), `guild_daily` (daily limits), `guild_treasury_tx`, `guild_payout`, `guild_payout_daily` (payouts per player
and game day). All columns: `database-schema.md` §6.2.
Every change locks the `guild` row first (`database.md` §5). If a leader deletes the account, the longest-serving vice becomes leader,
or the longest-serving member if there's no vice.

Events published: `GuildChanged` (name, tag, level → player and ranking), `GuildMembershipChanged` (→ player, which sends the
guild on to ranking in `ProfileChanged`, §9), `GuildPayoutIssued` (→ player).
Events consumed: `ResultRecorded` (→ guild exp) and `MatchRecorded` (→ stats, treasury income) from ranking.

## 7. What Phase 3 builds (step 3e, D144; as built: D154–D156)

| Part | Phase 3 | Later |
|---|---|---|
| Membership (§1) | everything: create (level 10, 500 blue through player-service, the steps of `database.md` §5), join policy and lowest level, requests and invites, roles, leave and kick with the 24 h wait, transfer, the claim after 14 inactive days, disband, member cap by level, one guild per player | |
| Level and exp (§2) | guild exp from 2 Teams: +1 per kill of a player's tank by a member (`ResultRecorded` to lobby, with the guild id from the ticket); bots don't count | +10 per qualified win of a member in a match mode (built in step 4e); stats and the boards `rating`, `week` and `season-points` in the lobby with the guild battles (steps 4g and 5b) |
| Treasury (§3) | none: without income from matches there's nothing to pay out | balance, ledger, payouts by the leader (`GuildPayoutIssued` → player), admin corrections, income from the match modes (Domination first, `game-modes.md` §4): built in step 4f (§8) |
| Commands and broadcasts (§4) | broadcasts (leader and vices, 1 per 10 s) and the guild channel for quick chat and emotes, both over the lobby socket | battle commands in the rooms of team modes: built in step 4f (§9) |
| Matchmaking (§5) | a guild party plays together like any party (`lobby.md` §10); guild mates can invite each other to a party and join each other in a room | squads (`guild-battles.md`), Phase 4 |
| Ticket and roster | guild id and tag in the ticket (`guild`, `gtag`); `[TAG]` in the roster | the role in the ticket (`grole`), the tag on the profile card and the boards: built in step 4f (§9) |

### 7.1 As built

| Topic | How it works |
|---|---|
| Creating | `POST /social/guilds {name, tag, joinPolicy?}`. Step 1 saves the guild as `CREATING` with the leader's `guild_member` row, so nobody else can take the name, the tag or the player. Step 2 is `POST /internal/players/{id}/guild-fee` of player-service (outside any transaction): blocked words, then 500 blue as `GUILD_CREATE` with the guild id as reference, once. Step 3 makes the guild `ACTIVE`. A refused fee (4xx) deletes the guild and returns the error of player-service; no answer leaves it `CREATING`: the same player's next create goes on with it, and the job `guild-fees` asks again after 2 minutes. Only one call per guild at a time, and a fee that was taken answers "paid" for good (D156) |
| Names | name 3–16: letters, Korean, digits, `_`, single spaces between words; tag 2–4 without spaces; each with a letter. Unique without case (`GUILD_NAME_TAKEN`, `GUILD_TAG_TAKEN`). A disbanded guild frees both |
| Joining | `OPEN` joins at once; `REQUEST` makes a request (the same open request again for a repeat; at most 5 open per player); `CLOSED` only by invite. The lowest level counts for requests and `OPEN`, not for invites. A request to a guild that invited the player joins at once. Joining deletes the player's other requests and invites. Reject and cancel close a request; a new request within an hour reopens it without a new notice (D156) |
| Invites | leader or vice; at most 50 open per guild; if either player blocked the other nothing is stored and the answer is the same (D139). Decline and cancel close it; an invite again within an hour notifies nobody again |
| Roles | the leader names up to 2 vices (`POST /social/guild/members/{id}/role`); the leader kicks anyone, a vice only members; a kick or a leave starts the 24 h wait |
| Claim | `POST /social/guild/claim` after 14 days without the leader: the leader's `last_seen_at` (written at each connect and when going offline) or join time; the leader isn't in a game now. Any vice, without vices any member; the old leader becomes a member |
| Account deleted | the account leaves without a wait; a leader passes the lead to the longest-serving vice, else member; the last one disbands; a `CREATING` guild is deleted |
| In memory | `GuildDirectory` holds the members of the active guilds (role, tag). After each commit it reads the changed members again under one lock, before the pushes (a read that fails: those accounts have no guild until it is read again, every 5 s, D190; that retry reads outside the lock and keeps only what no newer read replaced, D193); every 10 minutes all of them |
| Locks | every change locks the `guild` row first and reads its members, requests and invites only after the lock, so a change that was committed while it waited is seen (D156) |
| Socket | `hello.guild {guildId, tag, role}`; `guild.updated {guildId}` after every change to members and to the changed players; `notify` kinds `GUILD_INVITE`, `GUILD_REQUEST`, `GUILD_ACCEPTED`, `GUILD_KICKED`; channel `to: "guild"` and `guild.broadcast` skip players with a block either way (`lobby.md` §7) |
| Presence | `GET /social/guild` returns each member's presence (null for a player with a block either way); it isn't pushed |
| Exp | `ResultRecorded.guildId` (from the ticket) → `guild.exp-per-kill` × kills of players' tanks in a team mode, plus `guild.exp-per-win` for a qualified won final life of a match (step 4e, `ranking.md` §11), only if the player is still a member; level-ups by `guild_level_rule` |
| Admin | `GET /admin/lobby/guilds?query`, `GET /admin/lobby/guilds/{id}`, `POST …/{id}/rename`, `…/{id}/leader`, `…/{id}/disband` (also removes a guild that waits for its fee), each with a reason and an audit row (`administration.md` §4.5) |
| Settings | `guild.create-blue` (500), `guild.create-level` (10), `guild.exp-per-kill` (1), `guild.exp-per-win` (10, step 4e) |

A kicked member or a member who left loses the guild channel and broadcasts at once: the lobby checks the membership in memory. Its
tag stays on its tank until its next ticket, and the guild exp of a result counts only if the player is still a member when the result
arrives. The game-server needs no news about guilds: the guild, the tag and the role (for battle commands, §9) come in the ticket.

## 8. The treasury as built (step 4f, D172)

| Topic | How it works |
|---|---|
| Trigger | ranking publishes `MatchRecorded` (event id = the match id) once the stored final lives of a counted match reach the `players` of its match part (`ranking.md` §11). The lobby handles it in the transaction of the event inbox, so a match pays once |
| Locks | the guilds of the participants (their membership now) are locked one by one in id order, and their members are read after the lock. A payout locks the guild, then the daily rows of its recipients in account order |
| Ledger | `guild_treasury_tx`: delta, balance after, reason `MATCH` (reference = the match id), `PAYOUT` (the payout id), `ADMIN` (the audit id) or `DISBAND` (`-`). Every change writes one row; a match pays a guild once (the reference is checked) |
| Daily rows | `guild_daily` (income per guild and game day) and `guild_payout_daily` (payouts per player and game day from all guilds; one conditional update, so two leaders can't pass the limit together). Both are kept 35 days |
| Player API | `GET /social/guild/treasury?limit=&cursor=` → `{guildId, blue, todayIncome, dailyCap, history {items [{id, delta, balanceAfter, reason, refId, accountId?, phraseId?, createdAt}], nextCursor}}` (the `refId` of an `ADMIN` row, an audit id, only for admins); `POST /social/guild/treasury/distribute` → `{blue, payouts [{payoutId, accountId, amount}]}` |
| Errors | `GUILD_NONE` (404), `GUILD_NOT_ALLOWED` (403, not the leader), `GUILD_TREASURY_TOO_LOW` (409), `GUILD_MEMBER_NOT_FOUND` (404), `GUILD_PAYOUT_TOO_EARLY` (409, a member for less than 24 h), `GUILD_PAYOUT_DAILY_CAP` (409, with what the player can still get), `PLAYER_NOT_FOUND` (404, a banned or deleted member), `GUILD_TREASURY_NOT_EMPTY` (409), `VALIDATION_FAILED` (400: no allocations, more than 50, an amount below 1, a player twice, a phrase not in the catalog) |
| Admin | `GET /admin/lobby/guilds/{id}/treasury` (also of a disbanded guild) and `POST /admin/lobby/guilds/{id}/treasury {amount, reason}` with an `Idempotency-Key` (`GUILD_TREASURY` in the audit); the guild screen of the admin page shows the balance and the ledger, with a form for the correction (`administration.md` §4.5) |
| Settings | `guild.treasury-blue-per-member` (20), `guild.treasury-blue-per-kill` (1), `guild.treasury-min-members` (2), `guild.treasury-daily-cap` (1,000), `guild.treasury-member-hours` (24, also for payouts), `guild.payout-daily-cap` (1,000) |
| Nightly check | `guilds`: a balance that isn't the balance after of its newest ledger row (somebody changed a table by hand), with the admin path of the ledger. The ledger is kept 13 months, the `ADMIN` rows for ever |

## 9. Battle commands and tags as built (step 4f, part 2, D173)

| Topic | How it works |
|---|---|
| Catalog | `guild_command` (id 1–255, code, text `{en, ko}`, `needsPing`, sort, enabled) is the third list of `GET /social/catalog` (`commands`), with the same version and the same admin switch (`PUT /admin/lobby/catalog/commands/{id}`). Start: 10 commands; 1–3 need a point |
| Who | the ticket's `grole`: `LEADER` or `VICE` of a guild. A member, a player without a guild, a ticket of an older lobby: the command is dropped. The newest ticket counts: a takeover (a reconnect) brings the new role, if its guild is still the tank's; the guild and the tag of the tank stay for the visit (D155) |
| Where | only in modes with teams (2 Teams, 4 Teams, Tag, Domination, Guild War, Guild Clash); in FFA and Maze it is dropped. The receivers are the tanks of the same guild **and** the same team in that room, the sender too. Bots never get or give one |
| Message | client `0x13 GuildCommand {u8 commandId, u8 flags, pos point}`, server `0x76 GuildOrder {u8 tankId, u8 commandId, u8 flags, pos point}` in the chat group of the packet (`game-protocol.md` §4, §5.1, §7). Bit 0 of `flags` = with a point; a point outside the map is moved to its edge; without it the point is 0, 0. The server doesn't check the id against the catalog (as with phrases); command 0 is dropped |
| Rate | 1 per 3 s per connection, and it counts in the 10 commands per second |
| Copies | lobby sends `GuildChanged {name, tag, level, version}` (aggregate = the guild) to player-service and ranking when a guild becomes active (the fee is paid), is renamed, goes up a level, or is disbanded (tag null). They keep it in `guild_card` |
| Membership | lobby sends `GuildMembershipChanged {guildId or null, version}` (aggregate = the account) to player-service at a join, a leave, a kick, the leader of a guild that becomes active, every member at a disband, and a deleted account. `version` is `player_card.guild_version` of the lobby, +1 each time (the row is locked first, the lower account id first). player-service keeps it in `player.guild_id` / `guild_version`; every change it takes raises `profile_version`, so `ProfileChanged` brings `guildId` to ranking (one version for the whole card there) |
| Versions | a receiver ignores a lower version than the one it has. The same version again is taken (it has the same values), so sending everything again repairs copies, in ranking too. Guild ids and account ids are both aggregate ids of the lobby's events to player-service: an event that player-service refuses for guild 42 holds back the events of account 42 until it is sent or `DEAD` (a delay, never a wrong order) |
| Shown | `GET /players/{id}` (player-service) has `guild {id, name, tag, level}` or null: in no guild, the card not there yet, or disbanded. The boards of ranking (`GET /leaderboards/...`) have `guildTag` per entry (empty = none), read by a subquery per row so the index order of the board stays |
| Admin | `POST /admin/lobby/guilds/send-cards {reason, leavers?}` sends every active and disbanded guild and the members of the active ones again (one transaction per guild); with `leavers: true` also "in no guild" for every player who joined or left a guild since step 4f (their cards locked, 200 per transaction; many events, for a rollback of the lobby or a restored database). `GUILD_CARDS` in the audit; answer `{guilds, members, leavers}`. **Run it once after deploying step 4f**: guilds of earlier steps have no copies yet. Harmless to repeat. It runs inside the request: with very many guilds nginx may end the call after 60 s while the work goes on; the audit row and the outbox show it |
