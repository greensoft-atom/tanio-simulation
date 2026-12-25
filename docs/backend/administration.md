# Administration: Admin API, Database, Server

Status: **v2.9** (2026-12-25, R24–R35, R43, D93–D193). Confirmed by the owner up to v1.5; v1.6 adds the plan for Phase 2 (§4.4, §4.5,
§8), v1.7 the commands for game-servers (§4.6), v1.8 `tanio bots`, v1.9 the lobby's game-server part (§4.5, step 2d), v2.0 the
ranking part (§4.4, step 2e), v2.1 the plan for Phase 3 (§4.3, §4.5, §8; D136), v2.2 boxes, campaigns and news (§4.3, step 4a,
D159), v2.3 quests (§4.3, step 4b, D160), v2.4 the web page (§7, step 4c, D161), v2.5 matches (§4.4, §5, §7, step 4e, D171),
v2.6 the guild treasury (§4.5, §5, §7, step 4f, D172), v2.7 battle commands and guild cards (§4.5, §5, §7, step 4f, D173), v2.8
Guild War: guild matches, challenges, squads (§4.5, §5, §7, step 4g, D175); then contests (§4.5, §7, steps 5d–5f, D184–D186)
and the room reserve (§4.5, step 6a, D188); v2.9 the check against the code (R43). Phases 1–6 are built.
✔ = coded and tested; the rest is the plan (§8). How the code is built: `code-guide.md`. All database rules: `database.md`.

**In one sentence**: everything that touches a player goes through the admin API; numbers of the game that change rarely are
changed with an SQL file; servers are controlled with commands on the server.

## 1. Three ways to manage the game

| Way | For | Why this way |
|---|---|---|
| **Admin API** (`/api/v1/admin/…`) | one player, guild, order; switches; things that change often: shop offers, quests, campaigns, news, contests | needs a transaction, the history, the audit and events to other services. Works while the game runs |
| **SQL file** (`db/changes/`) | numbers that change rarely: level table, feature prices, VIP levels, daily login gifts, items, gem packs | first tested on dev, then the same file for production. No code and no web form for a table that changes twice a year |
| **Command on the server** | start, stop, new version, backup, drain a game-server, who is an admin | needs no API, and a stolen admin password can't do it |

**Rule for new features**: a feature is finished only when its admin endpoints exist too. So the admin API grows step by step and is
never "a project for later".

## 2. Database management

You change tables by hand, in `schema.sql` (D21). Three commands do the rest (`database.md` §3):

| Command | Eclipse | Dev server |
|---|---|---|
| **reset**: delete the dev database and create it again | `db reset player`, `2 db reset all` | `env/db.sh reset <service\|all>` |
| **apply**: run one change file, keep the data | `DevTool` with `db-apply <service> <file>` | `env/db.sh apply <service> <file>` |
| **check**: show every difference between a database and `schema.sql` | `3 db check all` | `env/db.sh check <service\|all>` |

`check` also works for the production database, without touching it: it reads a small file with the structure (`database.md` §3.2).

While the servers run, these jobs work alone: delete old rows (04:00 UTC), compare balances with the history and look for payments
that need a person (`nightly-checks`, 04:30 UTC), ask about open payments (`payment-verify`, every minute), send events again, backup
(`database.md` §7, §10, §11). Their last result is on the status page (§4.1). You only act when it shows an error.

## 3. Rules for every admin endpoint

One class in `tanio-common` does each of these things, so they're the same in all services.

| # | Rule | How |
|---|---|---|
| 1 | Only from allowed IP addresses | nginx (`$tanio_admin_ip`); others get 404, as if it didn't exist |
| 2 | Only with the role `ADMIN` | in the access token, checked by every service |
| 3 | Every change needs a **reason** (3–200 characters) | missing → 400 |
| 4 | Every change is written to `admin_audit`: who, when, from which IP, why, old and new value | in the **same transaction**. No audit row, no change |
| 5 | The same rules as for players: lock the player, read, check, write | the admin code calls the normal services, never a repository |
| 6 | Adding gems, items or boxes needs an `Idempotency-Key` | a repeated request gives the gems once |
| 7 | Nothing is deleted. Offers, quests and campaigns get `enabled = false`, news goes back to `DRAFT` | old purchases and boxes still point to them |
| 8 | Mistakes are corrected with an opposite action (+500, then −500) | the history always stays complete |
| 9 | Lists: `?cursor=&limit=` (50, at most 100), newest first | the same as for players |
| 10 | A change answers with the new state, the same object as the `GET` | the web page needs no second request |

**One role is enough.** There's `PLAYER` and `ADMIN`. A second role for support staff can be added later without changing tables.

**Who is an admin is decided only on the server**, not by the API:

```sql
UPDATE account SET role = 'ADMIN' WHERE username = 'admin_1';      -- in tanio_identity; then log in again
```

So a stolen admin login can't create more admins. For the same reason an admin account can't be banned and gets no new password
through the API (`ACCOUNT_IS_ADMIN`). Use an own account for administration, not the one you play with.

**When an admin leaves**: set the role back to `PLAYER` and log the account out (`POST …/logout`). An access token that already exists
still works for up to 30 minutes.

**No fixed IP at home or in the office?** Leave the allow-list empty and use an SSH tunnel to the service port, for example
`ssh -L 8120:127.0.0.1:8120 user@server`. Then the admin API isn't reachable from the internet at all.

## 4. The endpoints

All paths start with `/api/v1/admin/<service>`. 6 endpoints in every service (§4.1) and 76 more, 11 of them for guild contests.

### 4.1 In every service (written once, in `tanio-common`)

| Method and path | What it does |
|---|---|
| ✔ `GET /status` | version, start time, last result of every job, waiting and dead events |
| ✔ `GET /audit?targetType=&targetId=&adminId=` | what admins did |
| ✔ `GET /settings` | all switches with their values (identity, player, ranking, lobby) |
| ✔ `PUT /settings/{name}` | `{value, reason}`. Refused: an unknown name, another type (text instead of a number), a negative number (`SETTING_WRONG_TYPE`), a value that breaks a rule of the service (`SETTING_WRONG_VALUE`, for example `season.first-day`) |
| ✔ `GET /events?status=DEAD` | events that another service refused 20 times, with the reason. Also `WAITING`, `PENDING`, `SENT` |
| ✔ `POST /events/{id}/retry` | `{reason}`: send a dead event again, after the cause is repaired |

The switches: maintenance and lowest client version (identity), exchange rate, limits, bonus cap and battle exp (player), the season
start (ranking and lobby), open modes, bots, guild war hours, guild and contest numbers (lobby). The list is in
`database-schema.md` §2. A change works after at most 60 seconds, without a restart.

`maintenance` (0 or 1) and `client.min-version` work since 2026-12-22 (D106); the switches of the lobby since step 2d (D131).

### 4.2 identity: accounts ✔

| Method and path | What it does |
|---|---|
| `GET /accounts?username=&status=` | search |
| `GET /accounts/{id}` | status, created, last login, devices, bans, the last 20 logins |
| `POST /accounts/{id}/ban` | `{reason, until?}`. Ends all sessions. A ban with an end is lifted by a job within a minute. The other services get an event: `player-service` refuses every change from then on; the lobby closes the socket (4403) and ends the player's game (`lobby.md` §4.4); the boards hide the player (`ranking.md` §5.5) |
| `POST /accounts/{id}/unban` | `{reason}` |
| `POST /accounts/{id}/logout` | `{reason}`: ends all sessions, for example after a stolen phone |
| `POST /accounts/{id}/password` | `{reason}` → a new random password, shown **once**. We have no e-mail address of a player, so this is the only help for a forgotten password. It also ends the lock after too many wrong passwords. The password is never in the audit. The player should change it with `POST /auth/password` |

**How fast is a ban?** No new token from the same moment. `player-service` knows it within about a second (in the test 0.3 s) and
refuses every change. Only reading, for example the own profile, still works until the access token ends, at most 30 minutes.

### 4.3 player: players, payments, content

| Method and path | What it does |
|---|---|
| ✔ `GET /players?nickname=` | search: the beginning of the name, or the complete name `Name#0042` |
| ✔ `GET /players/{id}` | everything on one page: name, status, level, cannon, tank classes, gems, VIP, items, loadout. The id is the account id |
| ✔ `GET /players/{id}/wallet-history` | every gem movement with its reason |
| ✔ `GET /players/{id}/purchases` | what the player bought, when and for which price |
| ✔ `GET /players/{id}/battle-uses` | equipment that battles took out of the inventory: one row per life and item with `used`, `taken`, `missing`, `quantityAfter`, newest first, kept 60 days (D143) |
| ✔ `POST /players/{id}/gems` | `{currency, amount, reason}`, amount + or −, at most 1,000,000. For corrections, also for a banned player. The balance can't go below 0. Needs an `Idempotency-Key` |
| ✔ `POST /players/{id}/items` | `{itemId, quantity, reason}`, + or −, at most 1,000. For corrections. Every item of the shop, without its required level. Needs an `Idempotency-Key`. Details below the table |
| ✔ `GET /players/{id}/quests?day=` | the player's quests of a game day (`2027-01-04`, empty = today) and every overall quest it has started, also claimed and switched-off ones, with progress and times; daily rows are kept 14 days (D160) |
| ✔ `GET /players/{id}/boxes` | every reward box of the player, also claimed and run-out ones, newest first, kept 90 days (D159) |
| ✔ `POST /players/{id}/boxes` | `{reward, expiresAt?, reason}`: a gift with gems, exp and countable items (equipment, exp boxes); the player opens it, also after a ban ends. Needs an `Idempotency-Key`. The normal way to say sorry. Looks and tank classes: `POST /players/{id}/items` |
| ✔ `POST /players/{id}/nickname-reset` | `{reason}`: a bad name becomes `Tank12345`, the old name is in the audit. The player can choose a new name at once |
| ✔ `GET /payments/orders?accountId=&status=` | orders, newest first. For example all in `REVIEW`, or all of one player |
| ✔ `GET /payments/orders/{id}` | the order and every message of the payment API about it, as it arrived. The proof in a dispute |
| ✔ `POST /payments/orders/{id}/accept` | `{reason}`: an order in `REVIEW` (another amount was paid) gets its gems after all. Needs an `Idempotency-Key` |
| ✔ `POST /payments/orders/{id}/refuse` | `{reason}`: an order in `REVIEW` is closed without gems (`REFUSED`). Then give the money back in the payment system |

Everything else with payments is booked alone (`economy-and-shop.md` §3). Gem packs are changed with an SQL file. To stop new orders,
for example while the payment API has problems: `PUT /settings/payment.enabled` with `{value: 0, reason}`. Payments that arrive are
still booked.

**Giving and taking items** (`itemId` from `GET /offers`):

| Item | + | − |
|---|---|---|
| Equipment | more of it | less of it, never below 0 |
| Avatar, cannon shape, skin | only 1, and only if the player doesn't have it | gone; if the player wears it, they get the standard look |
| Tank class | unlocked; its parent must be unlocked | locked again. Refused while a class above it is unlocked. If it was a free choice, the player gets the choice back |
| Exp box, package | opened at once: exp, level-ups, contents | refused, because it was opened. Take the contents one by one; levels are never taken back |

**Content**: four things, each with the same three endpoints. Who knows one, knows all.

| | `GET` (list with switched-off ones) | `POST` (new) | `PUT /{id}` (change, switch off) |
|---|---|---|---|
| ✔ Shop offers | `/offers` (also all items) | `/offers` | `/offers/{id}` |
| ✔ Quests | `/quests` | `/quests` | `/quests/{id}` |
| ✔ Gift campaigns (holiday, compensation for all) | `/campaigns` | `/campaigns` | `/campaigns/{id}` |
| ✔ News | `/news?cursor=` (and `/news/{id}`) | `/news` | `/news/{id}` |

**Quests** (D160): `{code, kind: DAILY|OVERALL, title: {en, ko?}, objective, mode?, target, reward, prevQuestId?, minPlayerLevel,
weight, sort, enabled}`. **Code, kind, objective, mode, target, reward and `prevQuestId` are fixed** once the quest exists, because
players have started it: for another one make a new quest and switch this one off. Title (≤ 60), lowest level, weight (1–1,000), sort
and the switch can change; `PUT` takes the `GET` answer with a `reason`; an empty mode is every mode. The code is unique (`QUEST_CODE_TAKEN`, so a double click makes one
quest). Refused: an objective that no result feeds yet (`QUEST_OBJECTIVE_NOT_READY`: the two guild objectives), a mode without a
game data file (`QUEST_MODE_NOT_READY`), `REACH_PLAYER_LEVEL` and `LOGIN_DAYS` as daily quests or with a mode, a target above the
highest battle or player level (also as the lowest level), a daily quest of more than 1,440 minutes, a predecessor that isn't a
switched-on overall quest. The lowest level counts for overall quests too. Rewards like boxes. Switched off: it isn't drawn any more and
an overall quest is hidden, but today's sets keep it until the day ends. A quest for a mode that the lobby has switched off is the
admin's to switch off. Audit `QUEST_CREATE`, `QUEST_CHANGE`. Setting `quest.daily-count` (5, at most 20) + the VIP extra.

**Campaigns** (D159): `{kind: HOLIDAY|COMPENSATION, name: {en, ko?}, startsAt, endsAt, reward, minLevel, registeredBefore?, enabled}`,
always complete (a `GET` answer can be sent back with a `reason`), `POST` with an Idempotency-Key; a reward of at most 1,000,000 gems of each colour and
exp and 1,000 of an item; at most 60 days; the start can't move once it has started; `registeredBefore` only for a compensation. Each player gets its box when
it looks at its boxes while the campaign runs. Switched off, its unclaimed boxes can't be claimed either; a new end is written into
them. Audit `CAMPAIGN_CREATE`, `CAMPAIGN_CHANGE`.

**News** (D159): `{category: NOTICE|EVENT|UPDATE|MAINTENANCE, title: {en, ko?}, body: {en, ko?}, imageUrl?, pinned, status:
DRAFT|PUBLISHED, publishAt?, expireAt?}`, plain text (title ≤ 80, body ≤ 4,000), `imageUrl` only `https://`. A later `publishAt`
schedules it; players see a change within a minute. To take an item away: `DRAFT`. Audit `NEWS_CREATE`, `NEWS_CHANGE`.

The server checks the content before saving: prices above 0, end after start, rewards only with items that exist, texts in English.

**Shop offers**: `{itemId, quantity, priceBlue, priceRed, discountPct, startsAt, endsAt, limitPerAccount, sort, enabled, reason}`.

- `PUT` replaces the whole offer: copy it from `GET /offers`, change it, send it back. What is missing gets its standard value (quantity
  1, no discount, no time, no limit, `sort` 0, enabled). The item can't change: make a new offer.
- `discountPct` is only the label. For a sale, change the price too.
- A change works at once in the instance that got it, and after at most 60 seconds in the others. A player who still sees the old price
  gets `SHOP_PRICE_CHANGED` and pays nothing.
- Items themselves (name, required level, contents of a package) are changed with an SQL file (D101).

### 4.4 ranking: boards (Phase 2)

Built in step 2e (D133), together with the common endpoints of §4.1 (status, settings, dead events).

| Method and path | What it does |
|---|---|
| `GET /players/{id}/results?cursor=` ✔ | the lives of the last 35 days with node, room, exp earned, killer, match id, the items used and arrival time, to judge a suspicion of cheating |
| `GET /players/{id}/match-results?cursor=` ✔ | the player's matches of the last 35 days (step 4e): outcome, `qualified`, team, score, kills, seconds |
| `GET /matches/{matchId}` ✔ | one match: node, room, start, end, end reason, winner, `counted`, and each player's team, guild, `won`, `qualified`, score, kills, seconds. A player says a win didn't count: `qualified` false means the match didn't count (`counted` false: a team had too few humans) or the player was active less than 60 s |
| `POST /players/{id}/clear-boards` ✔ | `{reason}`: removes the player's entries from all boards and periods; lives and statistics stay. In the audit as `BOARDS_CLEAR`. A banned player is hidden anyway |

Settings: `season.first-day` (ranking, `ranking.md` §5.2): a Monday like `"2027-01-04"`, fixed once a season has results (D134);
the lobby has its own with the same value and rules, fixed once the guild data has a season (D182; the admin page sets both);
the exp per life `battle.score-per-exp`, `battle.exp-per-minute`, `battle.exp-cap` and the win bonus `battle.win-bonus-exp` (player,
`ranking.md` §7); the guild exp per win `guild.exp-per-win` (lobby); the treasury (lobby, `guild.md` §8):
`guild.treasury-blue-per-member`, `guild.treasury-blue-per-kill`, `guild.treasury-min-members`, `guild.treasury-daily-cap`,
`guild.treasury-member-hours`, `guild.payout-daily-cap`; `battle.missing-alert`
(player, default 10): the nightly check `battle-uses` names a player with so many items used in a day without owning them.

### 4.5 lobby: game-servers, online players, guilds, contests

Phase 2 builds the first rows with ✔ and the switches (step 2d, D131); Phase 3 the rest, in the step named in the row (D136); ✔ = built.

| Method and path | What it does |
|---|---|
| `GET /online` ✔ | players with a tank, of them `waiting` (the connection is lost); per mode; per node: up, players, bots, rooms; `roomReserve` (step 6a, D188): the rooms held for tournament games, until when, the free rooms of the Guild War nodes, and `holdingBack` (other modes open no new room there, the guild queues pair nobody) |
| `GET /rooms` ✔ | every game-server: address, WebSocket path, up, failed polls, last answer, and its last status as it came: rooms (mode, humans, bots, seats held, average level, tick time; in 2 Teams `teams`: humans, bots and seats held per team), workers, spool, switches, `playable`. A node that is down shows its last status |
| `GET /ccu?days=7` ✔ | players online per node and minute, from `ccu_history`, oldest first; `days` 1–31 |
| `GET /players/{id}` ✔ | where the player is: `inGame` (node, room, mode, connected, since) or `joining` (a ticket of the last 40 s) |
| `POST /players/{id}/kick` ✔ | `{reason}`: asks every node that is up; in a game the life ends with `KICKED` and is saved. The player may come back (to stop that: ban in identity, which kicks too). Answer `{found, foundOn, failedOn}`; in the audit as `PLAYER_KICK` |
| `PUT /settings/{name}` ✔ | the switches `mode.<MODE>.enabled` (0/1, one per mode: `mode.FFA.enabled` starts at 1, `mode.TEAMS2.enabled` at 0), `bots.enabled` (0/1), `bots.fill-to` (0–20; in 2 Teams half of it per team); the nodes get them within a second (§4.1) |
| `POST /notices` ✔ | `{text, reason}`: a message to everybody with a socket (`notify NOTICE`); answer `{receivers}`; audit `NOTICE` |
| `GET /sockets` · `POST /sockets/{accountId}/close` ✔ | sockets online, the oldest first (account, since, IP, client and game data version, last message, presence) · `{reason}`: close it with 4410, answer `{closed}`; audit `SOCKET_CLOSE`. To keep a player out: ban |
| `GET /players/{id}/friends` · `POST /players/{id}/friends/{friendId}/remove` ✔ | a player's friends, open requests and blocks, also hidden players, and how many blocked the player · `{reason}`: end a friendship, both get `friend.removed`; audit `FRIEND_REMOVE` |
| `PUT /catalog/{phrases\|emotes\|commands}/{id}` ✔ | `{enabled, reason}`: switch an entry on or off (`commands`: the guild battle commands, step 4f); the lobby uses it at once, phones after their next `hello` (a new `catalogVersion`). Answer `{found}`; audit `CATALOG_CHANGE` (target `CHAT_PHRASE`, `EMOTICON` or `GUILD_COMMAND`). Texts change with an SQL file |
| `GET /parties` · `POST /parties/{id}/break` ✔ | parties in memory, the oldest first (leader, members with card and presence, created) · `{reason}`: end a party, every member gets `party.gone BROKEN`; answer `{broken}` (false: no such party, and no audit row); audit `PARTY_BREAK` |
| `GET /guilds?query=` · `GET /guilds/{id}` ✔ | search by id, name or tag prefix, every status, the newest first, at most 50 · the guild with status, exp, leader, created and disbanded time, members (account, role, joined), open requests and invites |
| `POST /guilds/{id}/rename` ✔ | `{name?, tag?, reason}` for a bad name: the format rules and taken names are checked, not the blocked words (an admin chooses the new one). A new tag reaches the tanks with their next ticket; audit `GUILD_RENAME` with the old and new values |
| `GET /guilds/{id}/treasury?limit=&cursor=` ✔ | the balance, today's income, the daily cap and the ledger, newest first: delta, balance after, reason (`MATCH`, `GUILD_MATCH`, `CONTEST`, `PAYOUT`, `ADMIN`, `DISBAND`), reference, and for a payout the receiver and the phrase (step 4f, `guild.md` §8). Also of a disbanded guild |
| `POST /guilds/{id}/treasury` ✔ | `{amount, reason}` with an `Idempotency-Key`: + or − (at most 1,000,000), never below 0 (`GUILD_TREASURY_TOO_LOW`), only an active guild; a ledger row `ADMIN` with the audit id; audit `GUILD_TREASURY`. Answer: the treasury as `GET` |
| `POST /guilds/{id}/leader` ✔ | `{accountId, reason}`: a new leader from the members, for example when the leader is gone and nobody claims it; the old leader becomes a member; audit `GUILD_LEADER` |
| `POST /guilds/{id}/disband` ✔ | `{reason}`: every member leaves at once, without the 24 h wait; name and tag are free again; what is left in the treasury is written off (`DISBAND`); audit `GUILD_DISBAND`. A guild that waits for its fee (`CREATING`) is removed; check the leader's wallet history first (§5) |
| `GET /guilds/{id}/matches?limit=&cursor=` · `GET /guilds/{id}/challenges` ✔ | Guild War (step 4g, D175): the guild matches of a guild, newest first: kind, rule set and stat policy (5c), rated, paid, status, node and room, the result's match id (`GET /ranking/matches/{matchId}`), deadline, end reason, the sides (guild, kills, place, rating before and after, treasury income) · the 50 newest challenges that it sent or got, with status and match, rule set, stat policy and time (5c, D183) |
| `GET /guild-matches/{id}` · `POST /guild-matches/{id}/void` ✔ | one guild match with its sides and starters (played, kills, seconds) · `{reason}`: end an open match as `VOID` (`ADMIN`) without rating or rewards; a later result changes nothing in the lobby; its squads form again. `GUILD_MATCH_ENDED` for a match that ended; audit `GUILD_MATCH_VOID` with the guilds. A tournament game that is `VOID` is won by the better seed: the page warns, and the contest's decide or replay is the better choice (D190) |
| `GET /squads` · `POST /squads/{id}/break` ✔ | the Guild War squads in memory, the oldest first (guild, opener, size, state, members with card and ready, queued since, guild match; a tournament squad: opener 0 and its `tournament`, D186) · `{reason}`: end a squad, every member gets `squad.gone BROKEN` and the guild `squad.closed`; a match it plays goes on; answer `{broken}`; audit `SQUAD_BREAK` |
| `POST /guilds/send-cards` ✔ | `{reason, leavers?}`: sends every active and disbanded guild to player-service and ranking again (`GuildChanged`), and the members of the active ones to player-service (`GuildMembershipChanged`; ranking gets the guild with the card, `ProfileChanged`; `guild.md` §9), one transaction per guild; `leavers: true` also sends "in no guild" for every player who left a guild since step 4f (many events: after a rollback of the lobby or a restored database). Answer `{guilds, members, leavers}`; audit `GUILD_CARDS`. **Once after deploying step 4f**; harmless to repeat |
| `GET /contests?limit=&cursor=` · `GET /contests/{id}` ✔ | contests (step 5d, D184) of every status, newest first: type, season key, name, status, stat policy, times, rules and prizes · one contest, with `prizeRows` (one per placed guild, from the close on) and `prizesPaid` |
| `POST /contests` ✔ | `{type, name, rules, prizes?, minGuildLevel?, startsAt, endsAt, reason}` (step 5e, D185): a new points event, a `DRAFT` that players don't see; also while contests are off. `type` is `POINTS` or `TOURNAMENT` (the lobby makes the season contest). The rules, prizes (default: §6 of `guild-battles.md`), level (1–20, default 1) and window (at most 14 days, not over) are checked and saved in their normal form. Answer: the contest as `GET`; audit `CONTEST_CREATE` |
| `POST /contests` (a tournament) ✔ | `{type: TOURNAMENT, name, rules {playersPerSide 5 \| 10, ruleSet? KILLS \| DOMINATION, statPolicy? EQUAL \| NORMAL}, maxGuilds 8 \| 16 \| 32, registrationOpensAt, registrationClosesAt, startsAt, prizes?, minGuildLevel?, reason}` (step 5f, D186): a draft. The registration closes at least 30 min before the start and isn't over; the start is at most 60 days ahead; `endsAt` follows from the start and size (the last game of the final) and is refused. Default prizes 10,000 · 6,000 · 3,000 × 2 · 1,500 × 4. The publish opens the registration (`REGISTRATION`, the post `contest-<id>-open` until the start); a registration that is over is refused |
| `GET /contests/{id}/entries` · `GET /contests/{id}/bracket` ✔ | a tournament (step 5f): its entries in the order of registration, with status, `position`, `waiting`, seed, `registeredAt` and the roster (substitutes last) · its slots round by round (guilds, wins, winner, time, status), from the seating on. Other contests: empty lists |
| `PUT /contests/{id}` ✔ | `{name?, prizes?, rules?, minGuildLevel?, startsAt?, endsAt?, maxGuilds?, registrationOpensAt?, registrationClosesAt?, reason}`: what is left out stays. A draft changes everything (a tournament: not `endsAt`, it follows from the start and size; the last three only for tournaments); a published contest only its name (`{en, ko?}`, 1–60 characters each) and prizes (checked as in `guild-battles.md` §5), else `CONTEST_NOT_DRAFT`; `CONTEST_ENDED` from the close on. Answer: the contest as `GET`; audit `CONTEST_UPDATE` with the old values and the form |
| `POST /contests/{id}/publish` ✔ | `{reason}`: a draft points event becomes `RUNNING` (it counts inside its window) with the news post `contest-<id>-open`, shown until its end. A start that isn't 10 s ahead moves to the next whole minute after that. A draft tournament opens its registration (`REGISTRATION`, the post shown until the start). `CONTEST_OFF` while `contest.enabled` is 0, `CONTEST_NOT_DRAFT`, and a window or registration that is over is refused; audit `CONTEST_PUBLISH` with `countsFrom` |
| `POST /contests/{id}/cancel` ✔ | `{reason}`: a contest that hasn't closed ends without places or prizes; a news post `contest-<id>-cancel` unless it was a draft (it ends the post of the start of a points event or of a tournament's registration). A tournament's checked-in guilds are free again, its entries are `OUT`, and its open games are `VOID` (`ADMIN`, no rewards). A cancelled season contest isn't made again; audit `CONTEST_CANCEL` with the old status |
| `GET /contests/{id}/standings` ✔ | the first 100 places: running, the order now with the prize each would get (a season: season rating, ranked wars, tier; a points event: the points of the active guilds); from the close the places as written, with the prize, the box and when it was paid |
| `POST /contests/{id}/bracket/{round}/{slot}/decide` · `…/replay` ✔ | a running tournament (step 5f part 2, `guild-battles.md` §5.3, D186) · `{winnerGuildId, reason}`: a slot that isn't decided (`CONTEST_SLOT_DECIDED`) and has both guilds (`CONTEST_SLOT_WAITING`) is decided for one of them (else `VALIDATION_FAILED`), the final too; its open game is `VOID` (`ADMIN`) · `{reason}`: a slot that has begun (`CONTEST_SLOT_NOT_BEGUN`) plays again from game 1, due in 3 min; its open game is `VOID`, its winner leaves the next slot, both guilds are in the tournament again; only while the next slot waits for its first game (`CONTEST_SLOT_NEXT_BEGUN`), not a bye (`CONTEST_SLOT_BYE`). `CONTEST_NOT_RUNNING`, `CONTEST_SLOT_NOT_FOUND`. The tournament runs at once; answer: the bracket as `GET …/bracket`; audit `CONTEST_SLOT_DECIDE` (with `voidedGuildMatchId`) or `CONTEST_SLOT_REPLAY`. A tournament squad that an admin breaks (`/squads/{id}/break`) opens again, empty, in the next run |

### 4.6 game-server: commands on the server ✔ (step 2b)

The admin API of the lobby (§4.5) shows and controls the game-servers for admins. Below it, every game-server has its internal
API (`realtime-and-rooms.md` §10), reachable only from the server itself with `X-Internal-Token`. The command `tanio`
(`env/tanio.sh` on the dev server, `bin/tanio` in a release; deploy, backups and the rest: `operations.md`) uses it:

| Command | What it does |
|---|---|
| `tanio status` | every node: state, rooms (humans, bots, seats held, tick p99), workers, spool (files waiting, oldest, refused), switches |
| `tanio drain <node> [minutes]` | no new players; rooms end when they're empty, at the latest after the minutes (default 15): `Notice` 5 and 1 minute before, then every life ends with `DRAIN` and is saved |
| `tanio kick <node> <accountId> [ADMIN\|BANNED]` | the life ends with `KICKED` and is saved; the player gets `Kick ADMIN` or `BANNED` |
| `tanio bots <node> on\|off [fill-to]` ✔ step 2c | bots on or off, and the tanks (0–20) that a room with humans is filled up to. Off: no new bot, the bots there leave at their next death. Once the lobby runs (2d), its settings `bots.enabled` and `bots.fill-to` win: it sends them to every node whose status shows other values |

`systemctl stop` without a drain also saves every life (`DRAIN`) and ends within 10 s; the results that ranking didn't take yet
wait in `spool/` and are sent after the next start.

## 5. "I want to …"

| Situation | Do this |
|---|---|
| A player forgot the password | `GET /identity/accounts?username=` → check that it's really the owner (creation date, devices) → `POST …/password` |
| A player paid but got no gems | `GET /player/payments/orders?accountId=` → `REVIEW`: accept or refuse. `CREATED`: the job asks every minute; if it stays, the payment API has a problem (log, status page). No order there: ask the payment provider |
| The nightly check reports payments | `PAID_TWICE`: pay the second payment back in the payment system. `TX_ID_USED` or `UNKNOWN_ORDER`: `GET …/orders/{id}` and ask the payment provider |
| The nightly check reports a wallet | somebody changed `wallet` by hand, or a bug. The line names the player and both numbers. Correct it with `POST …/gems`, so the history explains it |
| The nightly check reports battle uses | a player used many items without owning them: a new visit right after the last one, again and again. `GET /player/players/{id}/battle-uses` shows the lives; `missing` is what the player got for free. Several days in a row look like a trick: warn or ban (`POST /identity/accounts/{id}/ban`) |
| A player says that equipment is missing | `GET /player/players/{id}/battle-uses`: every take names its life; `GET /ranking/players/{id}/results` has the life. Give back a wrong take with `POST …/items` |
| A player says that gems are missing | `GET /player/players?nickname=` → `GET /player/players/{id}/wallet-history`: every gem has a reason there. Really our mistake → `POST …/gems` |
| A player cheats | `GET /ranking/players/{id}/results` → `POST /identity/accounts/{id}/ban` (the player leaves the game at once) → if the values must go for good: `POST /ranking/players/{id}/clear-boards` |
| Too many or too few bots | `PUT /lobby/settings/bots.fill-to` with `{value: 6, reason}`; `bots.enabled` 0 switches them off. The game-servers get it within a second; bots leave at their next death |
| A player paid for a guild but has none | `GET /player/players/{id}/wallet-history`: the row `GUILD_CREATE` names the guild id. `GET /lobby/guilds/{id}`: no such guild → give the fee back with `POST /player/players/{id}/gems` (reason: the guild id). A guild stuck in `CREATING` for an hour is in the nightly check: `POST /lobby/guilds/{id}/disband`, then the same |
| The nightly check reports a treasury | `guild X: treasury_blue …, but its newest guild_treasury_tx row (…) says …`: somebody changed `guild` by hand, or a bug. `GET /lobby/guilds/{id}/treasury` shows the ledger; set the balance right with `POST /lobby/guilds/{id}/treasury` (the difference, with the reason) |
| A guild says its match paid nothing | `GET /ranking/matches/{matchId}`: `counted`, and each member's `won` and `qualified`. No income when a member was on the losing team, fewer than 2 members won and qualified, one of them joined less than 24 h before the end, or the daily cap was reached (`todayIncome` of the treasury). No `MATCH` row at all for a counted match: a final life is missing, see the next row |
| The nightly check reports a match | `match …: 2 of 3 final lives`: ranking never told the lobby. `GET /lobby/rooms` shows `refused` for the node: read ranking's log, fix the cause and move the file from `spool/refused/` back ("Ranking refused results"); the match then completes by itself. A life that is lost for good: the guild got no income for it; give it with `POST /lobby/guilds/{id}/treasury` if the guild asks |
| A player says a guild payout is missing | `GET /lobby/guilds/{id}/treasury`: the `PAYOUT` row names the payout id in `refId`; `GET /player/players/{id}/wallet-history` has `GUILD_PAYOUT` with the same id. Missing there: `GET /lobby/events?status=DEAD` (the event `GuildPayoutIssued`), repair the cause, `POST /lobby/events/{id}/retry`. Never give it again with `POST …/gems`: the event would still come |
| Open Guild War | `PUT /lobby/settings/mode.GUILD_WAR.enabled` with `{value: 1, reason}`; the nodes must play it (their `modes`). The ranked queue is open in `guild-war.open-hours` (a JSON list like `["18:00-23:00"]` in UTC; `[]` = always); `guild-war.rated-per-pair` (3) and `guild-war.paid-matches` (10) are the daily limits. Switching it off stops new guild matches; running ones play to the end and their starters still get back in |
| A guild says its guild match gave nothing | `GET /lobby/guilds/{id}/matches`: `rated` false (the 4th war of the two guilds that day, or a challenge) gives nothing; `paid` false or `treasuryReward` 0 (the 11th paid match of the day, the daily cap, a forfeit loss, nobody of the side played). Status `VOID`: its `endReason` says why (`VOID`/`DRAIN` from the room, `NO_ROOM`, `START_FAILED`, `TIMEOUT`, `ADMIN`); `TIMEOUT` with a late result: the result came more than 10 min after the deadline, look at ranking's spool (the row below) |
| A guild match hangs | the squads show `PLAYING` but the room is gone: `GET /lobby/guild-matches/{id}`; after 10 min past its deadline the timeout ends it by itself. Sooner: `POST /lobby/guild-matches/{id}/void {reason}`. A squad that shows `STARTING` forms again after 2 min by itself (a warning in the lobby log); `POST /lobby/squads/{id}/break` ends it at once |
| A guild tag is missing or old on the boards or a profile card | `GET /lobby/status` and the outbox of the lobby: events to `player` or `ranking` that wait or are `DEAD` (send them again, §4.1). Then `POST /lobby/guilds/send-cards {reason}`: the copies take the same versions again; a player still shown in a guild it left: with `leavers: true`. Right after deploying step 4f, the guilds of earlier steps have no copies until this runs |
| Update a game-server | a new release: `sudo tanio deploy <file>` drains and restarts every node, one after the other (`operations.md` §4). Only a restart: `sudo tanio restart game` |
| Close a mode | `PUT /lobby/settings/mode.FFA.enabled` with `{value: 0, reason}`: no new players; running rooms play on |
| Open 2 Teams | when the client has the mode: `PUT /lobby/settings/mode.TEAMS2.enabled` with `{value: 1, reason}`. `GET /lobby/rooms` then shows its rooms with `teams` (D150) |
| Open 4 Teams | when the client has it (four team colours, four bases) and about 300 players are online at peak time: `PUT /lobby/settings/mode.TEAMS4.enabled` with `{value: 1, reason}` (the web page: Switches → lobby). Its rooms show four `teams` (D170) |
| Open Domination | when the client has the mode (the `ModeState` message, four dominators, the scoreboard of the intermission), at a peak time with enough players: a room needs 3 humans per team to start a match. `PUT /lobby/settings/mode.DOMINATION.enabled` with `{value: 1, reason}` (the web page: Switches → lobby). `GET /lobby/rooms` shows each Domination room's `match` (phase, seconds left, the match id); `GET /ranking/matches/{matchId}` shows one match, and the match id is on a player's lives too (D171) |
| Ranking refused results (`GET /lobby/rooms` shows `refused` > 0 for a node) | read the ERROR in ranking's log, fix the cause (for example update ranking for a new mode), then on the game-server host move the files from `spool/refused/` back to `spool/`. They're sent within a second; results that arrived already are skipped |
| Say sorry to everybody after a problem | `POST /player/campaigns` with the kind `COMPENSATION` and `registeredBefore` = the time of the problem: every such account gets a box when it next looks at its boxes (D159). One player: `POST /player/players/{id}/boxes` |
| Stop a campaign that gives too much | `PUT /player/campaigns/{id}` with `enabled: false`: no new boxes, and the unclaimed ones can't be claimed. Boxes claimed already: `POST /player/players/{id}/gems` with the opposite amount |
| A quest is too hard or wrong | the fixed part can't change: `POST /player/quests` with the new values (a new code), then `PUT /player/quests/{id}` of the old one with `enabled: false`. Today's sets keep the old one until the day ends; a title or weight can be changed directly. A player says a quest didn't count: `GET /player/players/{id}/quests?day=` |
| A sale at the weekend | `POST /player/offers`: a second offer for the same item with the lower price, `discountPct`, `startsAt` and `endsAt`. It appears and ends by itself; the normal offer stays as it is |
| A player bought the wrong thing | `GET /player/players/{id}/purchases` → `POST …/items` with −1 → `POST …/gems` with the price |
| Close the servers for 10 minutes | news and a notice 30 minutes before → `PUT /identity/settings/maintenance` with `{value: 1, reason}`: from now on only admins can log in or refresh. Players who are inside keep their access token up to 30 min, so for work on the servers stop the services → work → start them → test as an admin → `{value: 0}` |
| A new version of the game must be used | when it's in the stores: `PUT /identity/settings/client.min-version` with `{value: "1.2.0", reason}`. Older clients get `CLIENT_TOO_OLD` at the next login or refresh |
| A rude nickname | `GET /player/players?nickname=` → `POST /player/players/{id}/nickname-reset`. Then add the word to the filter: `INSERT INTO blocked_word (word, whole_name, created_at) VALUES ('word', FALSE, NOW(3))` in `tanio_player`, lower case without `_`; it works within 60 s. `whole_name = TRUE` for short words that are part of normal words |
| A player wants the account deleted | the player does it in the game (`POST /auth/account/delete`, with the password). Without the password: reset the password first (row "forgot the password") |
| Change the price of the cannon upgrades | SQL file with an `UPDATE feature_rule …`, first on dev, then in production |
| See if everything is healthy | `GET /status` of each service: job results without `FAILED`, no dead events |
| The status page shows a dead event | `GET /events?status=DEAD`: `lastError` says why. Repair the cause → `POST /events/{id}/retry` |

## 6. In the code

Each service gets one more module, `admin`, at the top of the module order. So everything an admin can do is in one place, and
the rules stay in the modules that own them.

```
 io.tanio.common.admin            AdminCall (who, from where, why) · AdminAudit · status, audit, settings, events
 io.tanio.player.admin.api            AdminPlayerController, AdminOfferController, AdminPaymentController, and their requests
 io.tanio.player.admin.application    AdminPlayerService, AdminOfferService, AdminPaymentService, PlayerDetails
```

Two examples from the code. A ban (`AdminAccountService`):

```java
public AccountDetails ban(AdminCall by, Long accountId, Instant until) {
    return transactions.run(() -> {                                                 // one transaction, again after a deadlock
        accounts.ban(accountId, by.getReason(), until, by.getAdminId());            // module account: lock, check, write, event
        audit.write(by, "ACCOUNT_BAN", "ACCOUNT", accountId, "until", until);       // the row in the admin history
        return accounts.details(accountId);                                         // the new state
    });
}
```

Gems (`AdminPlayerService`). It runs inside `requests.once(…)` of the controller, so a double click gives them once:

```java
@Transactional(propagation = Propagation.MANDATORY)
public PlayerDetails changeGems(AdminCall by, Long accountId, Currency currency, long amount) {
    Player player = profiles.lock(accountId);                                   // the same lock as every player request
    long auditId = audit.write(by, "GEMS_CHANGE", "ACCOUNT", accountId,
            "currency", currency, "amount", amount, "before", wallets.info(player));
    wallets.change(player, currency, amount, WalletReason.ADMIN, String.valueOf(auditId));   // balance + history row
    return details(player);                                                     // the new state
}
```

- `AdminCall` is always the first parameter. It can't be created without a reason, so no method can forget it.
- The history row of the wallet points to the audit row: from a gem movement you find the admin, and from the admin all movements.
- Admin endpoints return the read-only `…Info` and `…Details` objects directly, without extra response classes: only our own page
  uses them.
- `audit.write` works only inside a transaction (`code-guide.md` §7). If the change fails, there's no audit row, and the other
  way round.

## 7. The web page (step 4c, D60, D161, D169)

`https://<host>/admin/`, only from an IP of `$tanio_admin_ip` (others get 404, like the admin API). Log in with an admin account; the
tokens stay in the page's memory, so a reload or a new tab asks again. Plain HTML, CSS and JavaScript in `deploy/admin/`, part of
the release file; nginx serves the files of the current release, so `tanio deploy` brings a new page and `tanio rollback` the old one.
A current Chrome, Edge or Firefox; nothing is loaded from the internet, so it works on an offline PC too.

| Screen | What it shows and does |
|---|---|
| Status | each service's status, players online, the game-servers with their rooms, the most players online in each of the last 24 hours |
| Accounts | search by username and status → one account: ban (until a time, or for ever), unban, log out everywhere, a new password (shown once) |
| Players | search by nickname → one player: details, where it plays now, gems, items, a gift box, nickname reset, kick, clear from the boards; wallet history, purchases, boxes, quests of a day, battle uses, lives, matches, friends |
| Match | from a match id on a player's lives or matches: the match and its players, each a link to the player (step 4e) |
| Payments | orders by status or account → one order with its details: accept (with a key) or refuse |
| Offers, Quests, Campaigns, News | the list with an Edit button: the JSON of one thing, changed and sent back complete with `PUT`; New: a template for `POST` |
| Switches | every setting of each service; change one with its value (a number, or a text like `1.2.0`). On top, `season.first-day` of ranking and the lobby in one form, ranking first (D182) |
| Guilds | search → one guild: the treasury with its ledger, its guild matches (void an open one) and challenges; rename, a new leader, a correction of the treasury, disband; send all guild cards again |
| Contests | the list and a new points event or tournament (JSON forms with an example, a draft) → one contest: its details, standings or places (with prizes and when they were paid), a tournament's entries with rosters and its bracket (from its close also its places and prizes); until its close a change (a draft: everything; else the name and the prizes), the publish of a draft and the cancel; while a tournament runs "Decide a slot …" and "Play a slot again …" (steps 5d to 5f, D184 to D186) |
| Lobby | a notice to everybody online; open sockets (close one); parties (break one); Guild War squads (break one) |
| Events | the dead events of each service; send one again |
| History | the admin history of each service, filtered by target or admin |

| Rule | How |
|---|---|
| Every change asks for the reason | each form has the field; the API keeps it in the admin history |
| A lost answer never gives twice | a form that gives something makes its `Idempotency-Key` when it opens, sends the same key again after an error, and makes a new one after a success. Values changed after a lost answer → `IDEMPOTENCY_KEY_REUSED`: the page says that the first request was done; look at the result (the wallet history), then press "A new request" only if it's still needed |
| Dangerous actions | ban, a new password, nickname reset, kick, clear from the boards, disband, break a party, refuse an order: a red button and a question first; gifts, accepting an order, a notice and a switch ask too |
| Nothing of a player runs as code | every text goes in with `textContent`; links are only `#/…` of the page; the build checks it (`AdminPageTest`: no `innerHTML`, no inline script or style, no address of another site, `fetch` only in `api.js`, every import exists) |
| Headers | `Content-Security-Policy: default-src 'self'; object-src 'none'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`, `X-Frame-Options: DENY`, `nosniff`, `no-referrer`, `no-cache` |
| Times | a time field without a zone is UTC, as on the server (the browser would read it as its own time, D190); a space may stand for the `T` (`2027-01-04 10:00`, D193); the labels say UTC |
| The login | only accounts with the role `ADMIN`; `clientVersion` 999.0.0, so `client.min-version` never stops an admin, and an admin can log in during maintenance (D106); the login history shows `admin web page` |

The Swagger page of each service stays for what the page doesn't have; in production only through the SSH tunnel of §3.

## 8. Order of the work

| Step | Together with | Admin part |
|---|---|---|
| ✔ 1 | token refresh, logout, password change | common part (audit, status, settings), accounts: search, ban, logout, password |
| ✔ 2 | events between services; cannon upgrades, wallet | a ban works in all services at once; player page, history, gems; dead events |
| ✔ 3a | shop, exp and levels, tank classes | items, offers, purchases |
| ✔ 3b | payment, nightly checks | orders: list, details, accept, refuse; the switch `payment.enabled` |
| ✔ 3c | config, maintenance, own devices, deleting the account, nickname | the switches `maintenance` and `client.min-version`; nickname reset |
| ✔ 4a | Phase 2: game-server, bots, `/play`, results, boards | rooms, online, players per minute, kick; switches `mode.FFA.enabled`, `bots.enabled`, `bots.fill-to`; results of a player, clear boards; `season.first-day`, `battle.*` |
| ✔ 4b | Phase 3: lobby socket, friends, party, 2 Teams, equipment, guilds (D136) | notices, sockets, friends, catalog, parties, `mode.TEAMS2.enabled`, battle uses, guilds |
| ✔ 5 | quests, reward boxes, news | boxes, quests, campaigns, news; the web page (§7) |
| ✔ 6 | Phase 4 and 5: other modes, guild treasury, Guild War, contests | guild matches, squads, treasury, contests (§4.5) |

## 9. Not planned on purpose

| Not planned | Why |
|---|---|
| Many roles and rights | one or two people manage this game. Add a role when a second group really exists |
| "A second admin must approve" | the audit and the opposite action are enough |
| A general editor for all tables | it would go around every rule. SQL is there for that |
| An own login for admins | the same login, role, IP list and password lock already protect it |
| Endpoints for levels, features, VIP numbers | they change rarely, and an SQL file is safer: tested on dev first |
