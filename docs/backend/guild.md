# Guild (persistent team)

Status: **DESIGN v1.4**, §7 as built in step 3e (D154–D156), the win exp in step 4e (D171). Implements D27, D52, D57 and D144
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
- **Stats** (`guild_stats`): matches, wins, kills, member play time, season points.
- **Guild leaderboard** (ranking-service): board `guild` by season points and by weekly points, and board
  `guild_rating` by guild war rating.
  The game-server copies `guildId` from the join ticket into each result, and guild names arrive
  through the `GuildChanged` event.

## 3. Rewards from team-based matches and distribution by the leader

R7: "team leader would share the team's rewards gained in team based matches with every team
members and he would assign specific amounts to each member."

1. **Earning** (guild wars, clashes and contests have their own amounts, `guild-battles.md` §6): when a
   normal team-mode match ends and ≥ 2 members of the same guild played on the
   **winning team**, the guild earns a guild reward **(default)**: 20 blue per such member + 1 per
   kill they made, ×(1 + guild level × 2 %). This is extra, on top of the players' personal
   rewards. It goes into the **guild treasury** (blue gems only), not to the players directly.
   - Limit: at most **2,000 blue per guild and game day** from normal team modes **(default)**, so friendly guilds can't farm.
   - 2 Teams and 4 Teams are endless and have no winner. They give guild exp for kills, but no treasury
     income. So the treasury starts to grow when Domination opens (`game-modes.md` §4).
2. **Distribution** (only the leader, not the vices): the leader sends `POST /social/guild/treasury/distribute {allocations:
   [{accountId, amount}], phraseId?}` (a predefined phrase, because free text between players isn't allowed, D22). In one transaction:
   - sum ≤ treasury, each amount > 0, each recipient has been a member for ≥ 24 h
   - debit the treasury
   - write a `guild_payout` row per allocation
   - insert `GuildPayoutIssued` into the outbox
3. **Credit**: player-service consumes `GuildPayoutIssued` (inbox dedupe by payout id) and credits
   each member's blue wallet with `wallet_tx(GUILD_PAYOUT)`.
4. **Transparency**: every member can see the treasury balance, income per match and the payout
   history (`GET /social/guild/treasury`).

## 4. Leader commands and broadcasts

| Where | What | How |
|---|---|---|
| In a battle room | **battle commands**: Attack, Defend, Retreat, Follow me, Regroup, Capture dominator A–D, plus an optional map ping (x, z) | client → game-server `GuildCommand {commandId, x?, z?}`. The server checks role ≥ vice from the ticket, rate-limits (1 per 3 s), and relays to members of the **same guild on the same team in that room** |
| Anywhere (lobby) | **broadcast** of a predefined phrase or emote to all online members | `/ws/lobby` `guild.broadcast {phraseId \| emoteId}`, leader/vice, 1 per 10 s |
| Guild channel | every member: predefined quick chat and emotes (no free text, D22) | `chat.quick {to: "guild", phraseId}` |

The join ticket carries `guildId` and `guildRole`, so the game-server needs no lookup. The `[TAG]` is
shown next to the nickname in rooms and leaderboards.

## 5. Matchmaking with guilds

Guild members who play **together as a party** (2–4 players, D52) are placed on the same team: one reservation, never split. In
2 Teams every placement goes to the smaller team if the whole party fits there, and bots even out the sizes (`game-modes.md` §6).

For guild vs guild matches the guild forms a **squad** of 5 or 10 instead (`guild-battles.md` §3).

## 6. Data (`tanio_social`)

`guild`, `guild_member`, `guild_join_request`, `guild_invite`, `guild_cooldown`, `guild_level_rule`, `guild_stats`, `guild_points`
(per week and season), `guild_daily` (daily limits), `guild_treasury_tx`, `guild_payout`. All columns: `database-schema.md` §6.2.
Every change locks the `guild` row first (`database.md` §5). If a leader deletes the account, the longest-serving vice becomes leader,
or the longest-serving member if there's no vice.

Events published: `GuildChanged` (name, tag, level → ranking, player caches),
`GuildMembershipChanged` (→ player and ranking, for profile card and boards), `GuildPayoutIssued` (→ player).
Events consumed: `ResultRecorded` / `MatchRecorded` from ranking (→ guild exp, stats, treasury income).

## 7. What Phase 3 builds (step 3e, D144; as built: D154–D156)

| Part | Phase 3 | Later |
|---|---|---|
| Membership (§1) | everything: create (level 10, 500 blue through player-service, the steps of `database.md` §5), join policy and lowest level, requests and invites, roles, leave and kick with the 24 h wait, transfer, the claim after 14 inactive days, disband, member cap by level, one guild per player | |
| Level and exp (§2) | guild exp from 2 Teams: +1 per kill of a player's tank by a member (`ResultRecorded` to lobby, with the guild id from the ticket); bots don't count | +10 per qualified win of a member in a match mode (built in step 4e); stats and boards (`guild`, `guild_rating`) with guild battles, Phase 4 |
| Treasury (§3) | none: without income from matches there's nothing to pay out | balance, ledger, payouts by the leader (`GuildPayoutIssued` → player), admin corrections, income from the match modes (Domination first, `game-modes.md` §4), Phase 4 |
| Commands and broadcasts (§4) | broadcasts (leader and vices, 1 per 10 s) and the guild channel for quick chat and emotes, both over the lobby socket | battle commands in rooms, with the guild matches, Phase 4 |
| Matchmaking (§5) | a guild party plays together like any party (`lobby.md` §10); guild mates can invite each other to a party and join each other in a room | squads (`guild-battles.md`), Phase 4 |
| Ticket and roster | guild id and tag in the ticket (`guild`, `gtag`); `[TAG]` in the roster | the role in the ticket (battle commands); tag on the boards (`GuildChanged`, `GuildMembershipChanged` → ranking), Phase 4 |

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
| In memory | `GuildDirectory` holds the members of the active guilds (role, tag). After each commit it reads the changed members again under one lock, before the pushes; every 10 minutes all of them |
| Locks | every change locks the `guild` row first and reads its members, requests and invites only after the lock, so a change that was committed while it waited is seen (D156) |
| Socket | `hello.guild {guildId, tag, role}`; `guild.updated {guildId}` after every change to members and to the changed players; `notify` kinds `GUILD_INVITE`, `GUILD_REQUEST`, `GUILD_ACCEPTED`, `GUILD_KICKED`; channel `to: "guild"` and `guild.broadcast` skip players with a block either way (`lobby.md` §7) |
| Presence | `GET /social/guild` returns each member's presence (null for a player with a block either way); it isn't pushed |
| Exp | `ResultRecorded.guildId` (from the ticket) → `guild.exp-per-kill` × kills of players' tanks in a team mode, plus `guild.exp-per-win` for a qualified won final life of a match (step 4e, `ranking.md` §11), only if the player is still a member; level-ups by `guild_level_rule` |
| Admin | `GET /admin/lobby/guilds?query`, `GET /admin/lobby/guilds/{id}`, `POST …/{id}/rename`, `…/{id}/leader`, `…/{id}/disband` (also removes a guild that waits for its fee), each with a reason and an audit row (`administration.md` §4.5) |
| Settings | `guild.create-blue` (500), `guild.create-level` (10), `guild.exp-per-kill` (1), `guild.exp-per-win` (10, step 4e) |

A kicked member or a member who left loses the guild channel and broadcasts at once: the lobby checks the membership in memory. Its
tag stays on its tank until its next ticket, and the guild exp of a result counts only if the player is still a member when the result
arrives. Without battle commands the game-server needs no news about guilds.
