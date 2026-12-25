# Guild Battles and Contests

Status: **v1.6** (2026-12-25, R43), all built: Guild War (step 4g, D174, D175), Guild Clash with its queue and rewards by place
(step 4h, D178, D179), the seasons (step 5b, D182), the rule sets, equal stats and challenges at a time (step 5c, D183), the
contests (steps 5d–5f, D184–D186) and the room reserve (step 6a, D188). A "Phase 5 design" part is the plan; the "As built" part
after it says what the code does where they differ.
Implements D40–D43, D61 (requirements R8, R12) and D165. Service: `lobby-service`, modules `guild` (matches, rating, boards),
`live` (squads) and `contest`, schema `tanio_social`. The battles themselves run in game-server rooms (`game-modes.md` §9).
Numbers marked **(default)** are starting values in config/seed data.

## 1. Overview

| Format | Who fights | How it starts | Counts for |
|---|---|---|---|
| **Ranked Guild War** | 2 guilds, 5 v 5 | a guild squad queues; matched by guild rating | rating, season, guild exp, treasury |
| **Guild Challenge** | 2 guilds, 5 v 5 or 10 v 10 | one guild challenges another, now or at an agreed time | nothing (friendly), only match history |
| **Guild Clash** | 4 guilds (or 3 after a wait), 5 players each | a guild squad queues | guild points, guild exp, treasury |
| **Contest: Season** | all guilds | automatic, from Ranked Guild Wars | season prizes |
| **Contest: Points event** | all guilds | automatic while the event runs, in the modes the admin chose | event prizes |
| **Contest: Tournament** | registered guilds, knockout bracket | fixed schedule | tournament prizes |

In every format a whole side belongs to one guild. The normal team modes stay open to everyone and
still give guild income (`guild.md` §3).

## 2. Rules inside the room

Two new modes in game-server, `GUILD_WAR` and `GUILD_CLASH` (`game-modes.md`). All values are
**(default)**.

| Rule | Guild War | Guild Clash |
|---|---|---|
| Sides | 2 (Blue, Red) | 4 (Blue, Red, Green, Purple), or 3 after a wait |
| Map | 400 × 400, a base per side | 480 × 480, a base per side, 1 dominator in the centre |
| Rule set | `KILLS`: first side to 30 kills (10 v 10: 60). Or `DOMINATION`: the Domination rules with a 10 min limit | 1 point per kill, 1 point per 5 s holding the centre; first to 100 points |
| Time limit | 10 min | 10 min |
| Tie at the limit | 2 min overtime, next lead wins; then a draw (tournament: see §5.3) | shared place |
| Warm-up | 30 s, no damage, waiting for players | same |
| Battle level at start | 15, with its skill points and a class choice, so the fight starts at once | same |
| Respawn | own base after 5 s, half the level kept, never below 15 | same |

- **Closed rooms**: only accounts on the squad list can enter. There's no backfill with strangers.
- **Tag rules aren't used**, because Tag moves a killed player to the killer's team.
- **Reconnect**: a player's seat is kept until the match ends. The lobby issues a new ticket for the
  **same room** if the player drops out.
- **Forfeit**: a side with fewer than 3 of 5 (6 of 10) players connected when the warm-up ends loses by
  forfeit. Otherwise it plays with the players it has. In Guild Clash such a side plays on with 0 points while two
  or more sides are there; a side without a connected player for 30 s is out (no more points, last places).
- **Leader commands** (`guild.md` §4) work here as in other team modes.
- **Persistent bonuses** (cannon features, VIP) and equipment count in Guild War, Guild Clash, challenges (not with `EQUAL` stats)
  and points events.
  The bonuses are capped at +25 % as everywhere.
- **Equal stats**: with `stat_policy = EQUAL` there are no persistent bonuses and no equipment, and all 31 classes are open to
  everyone. This is the **default for tournaments**, so the better team wins, not the richer one. The admin can change it per
  contest.

**As built (step 4g part 1, D174)**: the Guild War room with the `KILLS` rule set, `game-modes.md` §9. A forfeit counts, so the
lobby can take rating from the side that didn't come; a challenge (`friendly`) never counts. The `DOMINATION` rule set and equal
stats came in step 5c (below).

**As built (step 4h part 3, D178)**: the Guild Clash room, `game-modes.md` §12. It opens with 3 or 4 sides; with 3 the 4th team
stays empty. A side short at the end of the warm-up plays on with 0 points while two or more sides are there (only one: it wins by
forfeit). A side without a connected player for 30 s is out for the rest of the match: no more points, the centre is neutral
again if it held it, it can't win, and it comes after the sides still in. Every final life has its side's place and points
(`match.place`, `match.teamScore`); a tie at the top at 10 min is a draw, and sides with as many points share a place. The
lobby's clash queue and the rewards by place: step 4h part 4 (§4, §6).

**As built (step 5c, D183)**: the lineup carries the match's `ruleSet` and the lobby keeps its `statPolicy`. Part 1: the
game-server plays the `DOMINATION` rule set from the lineup (`game-modes.md` §9). Part 2: the lobby stores both from the challenge
(the queues: their mode's own rule set, `NORMAL`), sends the rule set and signs every ticket of an `EQUAL` match so; a `/play` of
another mode while the player has a place in the room also gets such a ticket, and a place in the room of a match that the lobby
ended is kicked first.

| Rule | Value |
|---|---|
| `DOMINATION` | a Guild War room with 3 dominators (west, centre, east) and the Domination rules: a side that holds all 3 for 60 s wins (`GOAL`); at 10 min the side holding more, then the one with more dominator-seconds, else a draw; no overtime. The lineup gets `ruleSet` (internal API); `guild-war.json` gets a `domination` block, allowed in Guild War only for this rule set; `ModeState.dominators` in a Guild War room, which the client draws as in Domination (client work). Only for challenges and tournaments; the ranked queue keeps `KILLS` |
| `EQUAL` | the lobby signs every ticket of such a match (the start and every way back in: `/play`, a reconnect to the own room) without the persistent bonuses, with every class open and without equipment (`bonusPct` 0, the full class mask, no items); the policy comes from the open guild match of the room. The game-server needs nothing new. Only for challenges and tournaments |
| Schema | `guild_challenge.stat_policy` and `reminded_at` (at the end, `ALGORITHM=INSTANT`) |

## 3. Guild squad: how members get into a match

A **squad** is the list of members who will fight. It's live lobby state (memory only), like a party
but made of one guild and up to 10 starters.

1. The leader or a vice opens a squad: format and rule set. All online members get a push.
2. Members tap Join and set Ready. The opener picks the starters if more members joined than fit.
3. The opener starts the queue, or the squad waits for its challenge or tournament match.
4. When the opponent is found, the lobby reserves a closed room and pushes `match.found` with a
   ticket to each starter.

Who may play: members of the guild for ≥ 24 h **(default)**, so guilds can't borrow strong players for
one match. Only the leader and vices can open a squad, queue, challenge or register.

**As built (step 4g part 2, D175)**: the squad messages and their rules are in `lobby.md` §11. One squad per guild, of 5 or 10;
every member of the squad is a starter (the opener kicks to choose), so there are no substitutes; the 24 h are
`guild.treasury-member-hours`. Only the opener queues, kicks, closes and accepts; the leader and the vices open and challenge.

## 4. Matchmaking, challenges, rating

**Ranked queue**: squads are matched by guild rating. The allowed difference starts at ±100 and grows by
50 every 15 s. After 2 min any opponent is accepted. There's one ranked format (5 v 5), because
splitting a small population over several queues would make waits long. The setting `guild-war.open-hours` can
limit the queue to certain hours, which concentrates players if needed.

**Guild Clash queue**: 4 squads, oldest first. It starts with 3 guilds after 60 s of waiting.

**Challenge**: `POST /social/guild/challenges {guildId, format, rules, startsAt?}`. The other guild's
leader or vice accepts or declines. An immediate challenge expires after 10 min, a scheduled one after
24 h or at its start time. A guild can have 5 open challenges. Challenges are friendly on purpose:
if they gave rating or gems, two friendly guilds could trade wins.

**Rating**: Elo, start 1000, K = 32, changed only by Ranked Guild Wars.

**As built (step 4g part 2, D175)**: the matcher runs every second (`lobby.md` §11) with the rating read when a squad queues;
Blue is the squad that waited longer, or the guild that challenged. Challenges are immediate only: `POST /social/guild/challenges
{guildId, playersPerSide}` by the leader or a vice, open 10 min, at most 5 open per guild and one to the same guild; the
leader and vices of the other guild get `notify GUILD_CHALLENGE` and decline over REST or accept with `squad.accept` (both squads
ready). A challenge whose start finds no room is open again. The guild boards are `GET /social/guild-boards?board=rating|week`
(top 100, read again after 30 s). The tiers and the board `season-points` came with step 5b (§5.1); the challenges at a time
with step 5c (below).

**As built (step 4h part 4, D179)**: the opener queues a squad of 5 for the clash with `squad.queue {mode: GUILD_CLASH}`
(`lobby.md` §11). The clash queue has its own switch (`mode.GUILD_CLASH.enabled`) and the hours of the ranked queue. Every 4
squads start in the order of their wait, and the 3 left start when the first of them has waited 60 s; the order of the wait gives
the teams 1–4. A clash is never rated and has no challenges.

**As built (step 5c, D183)**, challenges at a time:

| Rule | Value |
|---|---|
| Send | `POST /social/guild/challenges {guildId, playersPerSide, ruleSet?, statPolicy?, startsAt?}`: `KILLS` and `NORMAL` by default; `startsAt` on a full minute, 15 min (the minute of now + 15 min counts) to 7 days ahead. Without `startsAt` as built (immediate, open 10 min). The limits (5 open, one to the same guild) count the agreed ones too |
| Agree | the other guild's leader or a vice: `POST /social/guild/challenges/{id}/agree` → `AGREED` (the leaders and vices of who challenged get `notify GUILD_CHALLENGE_AGREED`; a challenge for now: `GUILD_CHALLENGE_NOW`); an open challenge at a time expires after 24 h or at its time. Both guilds can cancel an agreed one until the time (`…/cancel`); as when who challenged takes back an open one, the other's leaders and vices get `notify GUILD_CHALLENGE_CANCELLED`, after the reminder every member of both guilds. A disbanded guild's pending challenges are cancelled so. A start that finds no room makes it `AGREED` again (not when an admin ended the match meanwhile) |
| Play | from 5 min before the time (`notify GUILD_CHALLENGE_SOON` once, marked in `reminded_at`, to every member of both guilds, so the squads form) until 10 min after it, the challenged guild's opener starts it with `squad.accept` as now (before: `GUILD_CHALLENGE_NOT_YET`); then `EXPIRED`. The job of the challenges (expiry, reminder) runs every minute. Still friendly: nothing for the guilds |

| Tier | Bronze | Silver | Gold | Platinum | Diamond |
|---|---|---|---|---|---|
| Rating | below 1100 | 1100 | 1250 | 1400 | 1600 |

## 5. Contests

Admins create contests; one engine runs all three types. States:

```
DRAFT → REGISTRATION (tournament only) → RUNNING → FINISHED
                                       ↘ CANCELLED
```

Each step locks the contest row (or a prize row) and checks its status before it changes anything, and all contest state is in
MySQL. After a lobby restart the scheduler continues where it stopped, and no step runs twice.

**Phase 5 design (step 5d, D184)**: the engine is one job in the lobby, `ContestJob`, every 30 s under the job lock `contests` (held at
most 1 min, so another start of the lobby takes over soon), with a bounded piece of work per run (200 rows); the starts of tournament
matches run in the squad tick (every second). The states get one more, `CLOSING`, so the end of a contest can stop at any point and
go on later:

```
DRAFT → REGISTRATION (tournament) → RUNNING → CLOSING → FINISHED
   ↘──────────────↘──────────────────↘ CANCELLED
```

| Step of the close | One transaction each, so a crash repeats nothing |
|---|---|
| `RUNNING` → `CLOSING` | the places of the active guilds in `contest_entry.final_place` and one `contest_prize` row per placed guild (its blue gems, 0 or more, and the box), written with the status change |
| Pay | per `contest_prize` row with `paid_at` empty, at most 200 per run: lock the guild; an active guild gets the treasury income (reason `CONTEST`, not within the daily cap) and one `ContestRewardIssued` per player of the guild who took part (if the contest has a box); a guild that is gone gets nothing; `paid_at` in both cases |
| `CLOSING` → `FINISHED` | the news post (`SystemNewsRequested`, key `contest-<id>-end`, for a season `season-S3`) with the status change |

| Rule | Value |
|---|---|
| Switch | `contest.enabled` (0 at the start): while 0 the lobby makes no season contest and nothing is published (`CONTEST_OFF`; drafts can be made, step 5e); contests already running go on to their end. The seasons in the guild data (§5.1) don't depend on it |
| Who | the admin makes points events and tournaments (`DRAFT`, then `publish`); the lobby makes the season contest itself |
| Prizes | `contest.prizes` JSON: blue gems per place (`places`, a list) and per tier (season), and an optional `box` (a reward as in `liveops.md` §3) with `boxDays` (14). Checked when it is saved |
| News | system posts with the keys `contest-<id>-open` (publish), `-cancel` and `-end`; the aggregate is minus the contest id (D181) |
| Players | `GET /social/contests` (running, coming and the last 10 ended) and `GET /social/contests/{id}` (rules, prizes, standings or bracket, my guild) |
| Admin | `GET`, `POST /contests` · `PUT /contests/{id}` (a draft: everything; running: name and prizes) · `POST /contests/{id}/publish` · `…/cancel` (no prizes) · `GET /contests/{id}/standings`; tournaments also `POST /contests/{id}/bracket/{round}/{slot}/decide` · `…/replay` (`administration.md` §4.5) |
| Pushes | `notify` with `CONTEST_*` kinds to the guilds that take part; broad news as system posts |
| Schema | `contest_entry`: the index `(contest_id, points)` (in 5e `(contest_id, points DESC, guild_id)`); `contest_bracket`: `status` (`WAITING`, `DUE`, `PLAYING`, `DECIDED`) and `decided_at` (a decided slot without a winner: both out); `contest_prize` stays one row per guild (the season's tier and top-10 prizes added up) |

**As built (step 5d part 1, D184)**: the engine, the season contest, the admin endpoints and the admin page's Contests screen.
Part 2 adds the player endpoints (below).

| Part | As built |
|---|---|
| Engine | `ContestEngine`, run by `ContestJob` every 30 s (`tanio.lobby.contests-every`) under the job lock `contests`. Per run: the season contest, at most 10 contests to close, 200 prize rows to pay and 10 contests to finish. Each step locks the contest row or the prize row and checks its status first; a step that fails waits for the next run without holding up the others. The pay locks its prize row, then the guild: no transaction locks a guild and then a prize row, so this exception to the order (`database.md` §5) can't deadlock |
| Pay | the treasury income `CONTEST` with the contest id as the reference, once per guild and contest (the ledger's unique key), outside the daily cap; the box `ContestRewardIssued {contestId, reward, expiresAt}` (paid + `boxDays`) per player; `notify CONTEST_PRIZE {contestId, name, place, treasuryBlue, box}` to the members of an active guild |
| News | the end: title "(name): the results", the first three as "[TAG] Name" ("No guild was placed." without), shown 14 days; the cancel: "(name): cancelled". The Korean texts use the English name if the contest has no Korean one |
| Admin | `GET /contests?limit=&cursor=` · `GET /contests/{id}` (with `prizeRows`, `prizesPaid`) · `PUT /contests/{id} {name?, prizes?, reason}` · `POST /contests/{id}/cancel {reason}` · `GET /contests/{id}/standings` (the first 100 places) (`administration.md` §4.5). From the close on, a contest can't change (`CONTEST_ENDED`) |
| Prizes | checked when saved: `places` at most 100, every value 0 to 1,000,000 blue gems (a tournament: the places 3–4, 5–8, 9–16 … tie, so each group has one value, D190), `tiers` only in a season, a `box` that gives something within player-service's limits, `boxDays` 1 to 60; unknown parts are refused with their name |
| Settings | `contest.enabled` (0/1, 0 at the start), `contest.close-after-minutes` (30, 0–1440), `contest.season-min-wars` (10, 1–1000); change file `2026-12-23_contests.sql` |
| Players (part 2) | `GET /social/contests`: running (also `CLOSING`), coming (`REGISTRATION`, or not started) and the last 10 ended; `GET /social/contests/{id}`: rules, prizes, the first 100 and my guild (its place, or the ranked wars it still needs). A running season's whole order is read again after 30 s (one copy per season), so a guild sees its place also beyond the first 100. Players see a contest from `published_at` on (a season contest at once): drafts, also cancelled ones, are hidden (`CONTEST_NOT_FOUND`) (`http-api.md`) |

### 5.1 Season

Runs for the leaderboard season (4 weeks, D47). Final order = guild rating. A guild needs ≥ 10 ranked
wars in the season to be placed. At the end, prizes are paid by tier and for the top 10, then ratings
move halfway back to 1000 for the next season. Each guild row stores the season of its rating, so this step can be repeated
after a crash without moving a rating twice.

**Built in step 5b (D182): seasons in the guild data**, also while contests are off:

| Rule | Value |
|---|---|
| Calendar | `Seasons` in `tanio-common` (taken from ranking's `Periods`): 28 game days from `season.first-day`, keys `S1`, `S2`, …. The lobby gets its own `season.first-day` with ranking's value (the change file copies it) and rules (a Monday, fixed once it has season data); the admin page sets both in one form. Before the first day there is no season |
| Season points | every guild point (wars, clashes, tournament wins) goes to the week row and to the season row of the result's end; the board `season-points` of the running season (`GET /social/guild-boards?board=season-points`) |
| Wars that count | a rated war adds a ranked war to the week and season rows only when it didn't end by forfeit; `guild_stats.ranked_wars` (the rating board) counts every rated war |
| Season rating | the season row of `guild_points` gets `rating`: the guild's rating after its last rated war that ended in the season. The season contest's order reads it, so it doesn't depend on when the close runs |
| Halfway back | one rule (`GuildRatings.effective`): a stored rating of an earlier season (`guild_stats.rating_season`) counts as `1000 + (rating − 1000) / 2` once per season passed. The matcher, the start rating, the boards and the seeds use it; a rated war writes it, under the guild's lock, with the war's season (never an earlier one). `rating_season` 0 (rows from before 5b and new rows) means no season yet and counts as season 1, so a guild that stops playing moves back too. No batch |
| Tiers | by the effective rating: Bronze below 1100, Silver 1100, Gold 1250, Platinum 1400, Diamond 1600; on the guild page and the boards |
| Schema | `guild_points.rating` (at the end, `ALGORITHM=INSTANT`); the setting `season.first-day` in the lobby (change file `2026-12-23_guild_seasons.sql`) |
| Where | the guild page (`GET /social/guild`) and the admin's guild details have `war {rating, tier, rankedWars}`; every board entry has its `tier`; the admin page sets `season.first-day` of ranking and the lobby in one form (Switches) |

**Phase 5 design: the season contest (step 5d, D184)**:

| Rule | Value |
|---|---|
| The contest | while contests are on, `ContestJob` makes the `SEASON` contest of the running season (`season_key` unique) with the default prizes of §6; made during a season, it still places by the whole season. An admin may change its prizes while it runs |
| The close | when the season is over and no guild match that started before its end is open any more (at the latest 30 min after the end, `contest.close-after-minutes`): placed = the active guilds with ≥ 10 ranked wars in the season row (`contest.season-min-wars`), by the season rating, then more ranked wars, then the guild id; tier prizes plus the top 10, added up per guild; a box only if the contest has one (for the players of the guild who played a rated war in the season); the news post `season-S3` with the first three |

**As built (step 5d part 1, D184)**, the season contest:

| Rule | As built |
|---|---|
| Made | by the engine while `contest.enabled` is 1, for the running season only: name "Season S3" / "시즌 S3", the default prizes (§6), from the first game day of the season to the first of the next |
| Wait | a rated guild match made before the end that is still `CREATED` or `RESERVED` holds the close back, `contest.close-after-minutes` at most; the places are the season rows as written, so a late close places the same |
| Places | `contest_entry` with `final_place` and `points` = the season rating; the tier of that rating for the tier prize |
| Box players | the guild's starters with `played` in a rated, finished guild match that ended in the season |
| Cancel | a cancelled season contest isn't made again; the season data (points, ratings, boards) go on |
| First day | the lobby's `season.first-day` is fixed once it has made a season contest (also a cancelled one): the contests keep the days and keys of the calendar they were made by |

### 5.2 Points event

Example: "Domination weekend: most kills by guild members, Friday to Sunday".

- The admin sets the time window, the modes that count, and points per kill, win and 1,000 score.
- Points come only from server results, using the `guildId` in the ticket. Members just play.
- A guild's total = its **10 best members (default)**, so a guild of 50 doesn't win by size alone.
- Results count if the match ended inside the window. The contest closes 10 min after the window, so
  results that were delayed still arrive.

**Phase 5 design (step 5e, D185)**:

| Rule | Value |
|---|---|
| Rules | `contest.rules`: `modes` (of the modes that give guild exp: `TEAMS2`, `TEAMS4`, `TAG`, `DOMINATION`, so guild mates can't feed each other kills in FFA, and the guild modes don't count), `perKill`, `perWin`, `perThousandScore`, `topMembers` (10); `min_guild_level`; a window of at most 14 days |
| A result | `ResultRecorded` with a `guildId` (ranking sends only those to the lobby), not `friendly`, its mode in `modes`, its end in the window, while the contest is `RUNNING`: `kills × perKill + (qualified win ? perWin : 0) + score / 1000 × perThousandScore`. Only for a member of that guild for `guild.treasury-member-hours` (24 h) who still is one, of a guild of `min_guild_level` |
| Member points | `contest_member_score`: one row per player and contest, with the guild of its first points; results for another guild don't count (no carrying points from guild to guild) |
| Guild points | `contest_entry.points` = the sum of its `topMembers` best members, written again with each result of the guild under the lock of its `contest_entry` row |
| The close | 10 min after the window: the active guilds placed by points, then the guild id; prizes by place (§6: 5,000 · 3,000 · 2,000 · 1,000 for 4th–10th); a box for every member with points of a placed guild |
| Publish | `DRAFT` → `RUNNING` (counting only inside the window) with the news post `contest-<id>-open`; cancel: no prizes |

**As built (step 5e, D185)**:

| Part | As built |
|---|---|
| Admin | `POST /contests {type: POINTS, name, rules, prizes?, minGuildLevel?, startsAt, endsAt, reason}` makes a draft, also while contests are off (only the publish needs the switch); without prizes the default ones (§6), level 1 to 20. `PUT` changes all of a draft, of a published contest only the name and prizes (`CONTEST_NOT_DRAFT`); the same window sent again isn't checked. `POST /contests/{id}/publish` (`CONTEST_OFF`, `CONTEST_NOT_DRAFT`, a window that is over) moves a start that isn't 10 s ahead to the next whole minute after that, so every guild has the whole window and the post shows it (`administration.md` §4.5); the admin page has the form and the button |
| Rules | `modes` (each once), `perKill`, `perWin`, `perThousandScore` 0 to 10,000 each and not all 0, `topMembers` 1 to 50 (10); unknown parts are refused with their name |
| A result | in the transaction of `ResultRecorded`, after the guild exp: for each running points event (the list is read again after 10 s: only its id, window, level and rules) whose modes and window have the life. The guild row is locked (the lock of the guild exp) and the player and the level checked under it (a life that brings the guild to the level counts); then the contest's status is read with a shared lock, so a close or cancel waits for the counting that runs and none counts after them. A contest whose rules can't be read is skipped with an error in the log, so the guild exp of the life goes on. One life gives at most 1,000,000,000 points |
| Points | `contest_member_score` gets the points of the life for the guild of the player's first points (`INSERT … ON DUPLICATE KEY UPDATE`, for another guild nothing changes); `contest_entry.points` is the sum of its `topMembers` best, written again under the guild's lock (not the entry row's: with the guild's, two lives of a guild never cross) |
| Standings | running: the first 100 active guilds by points, then the guild id, with the prize of each place, read in the order of the index `(contest_id, points DESC, guild_id)` (change file `2026-12-23_contest_entry_order.sql`) and kept 10 s for the players; my guild beyond the first 100 is counted among all guilds with more points (gone ones too, so it may be a little lower); `myPoints` of the player. From the close: the places as written |
| The close | 10 min after the window (`ContestEngine`, one transaction): the active guilds with points get their places, a guild that is gone is `OUT`; one prize row per placed guild; the box for every player with points for it (also one who left it since). Then the pay and the end as for a season (§5): `notify CONTEST_PRIZE`, the news post `contest-<id>-end` with the first three, or "No guild was placed." |
| Cancel | no prizes; the post `contest-<id>-cancel` ends the post of the start (`ends`, `liveops.md` §4). A name changed after the publish isn't in the post of the start |

### 5.3 Tournament

- 8, 16 or 32 guilds, single elimination, 5 v 5 or 10 v 10. Each round is one match; the final is best of 3.
- **Registration**: the leader or a vice registers starters plus up to 3 substitutes. The roster locks
  when registration closes. A player can be on only one guild's roster per tournament.
- **Check-in**: from 20 to 5 min before the start. Guilds that don't check in lose their place to
  the waiting list.
- **Bracket**: seeded by rating. If there are fewer guilds than places, the top seeds skip round 1.
  Fewer than 4 guilds → the tournament is cancelled.
- **Schedule**: one round every 20 min. 3 min before each match the lobby opens the squad and notifies the
  roster. Players who are in another game must leave it themselves.
- **Tie after overtime**: the higher total score wins, then the better seed.
- If neither side shows up, both are out and the next opponent advances.

**Phase 5 design (step 5f, D186)**, in two parts (1: up to the bracket; 2: the matches and the end):

| Rule | Value |
|---|---|
| Make | `max_guilds` 8, 16 or 32; `rules`: `playersPerSide` 5 or 10, `ruleSet` `KILLS` (default) or `DOMINATION`, `statPolicy` `EQUAL` (default) or `NORMAL`; `min_guild_level`; registration from `registration_opens_at` to `registration_closes_at`, at least 30 min before `starts_at`; prizes of §6. Publish: `REGISTRATION` with a news post |
| Register | `PUT /social/guild/contests/{id}/entry {accountIds}` by the leader or a vice: a roster of `playersPerSide` to `playersPerSide` + 3 players (any of them may play), each a member for 24 h, one roster per player and tournament (`CONTEST_ROSTER_TAKEN`); `DELETE` withdraws. Changes until registration closes, then it is locked. Beyond `max_guilds` an entry waits, in the order of registration |
| Check-in | `POST …/check-in` by the leader or a vice from 20 to 5 min before the start. 5 min before the start the checked-in entries take the places (registered first, then the waiting list, each in the order of registration), the others are `OUT`; fewer than 4 cancels it (news `-cancel`). From its check-in until it is out, a guild can't queue, challenge or accept a challenge |
| Bracket | made 5 min before the start: seeds by the effective rating; the size is the next power of 2 (at most `max_guilds`), the top seeds get a bye; the usual seed positions (1 v 16, 8 v 9, …). A slot is due at its round's time (`starts_at + (r − 1) × 20 min`; the final's games 20 min apart, the 3rd only at 1–1), or 3 min after the slots before it are decided if that is later |
| Squads | 3 min before a slot is due the lobby opens a tournament squad for each guild. It belongs to the lobby: no opener, members only leave themselves; a squad of the guild that forms or waits in a queue closes (`squad.gone CONTEST`). Roster players join until it is full; `notify CONTEST_MATCH_SOON` to the roster. After a lobby restart the squads of the due slots open again |
| Start | in the squad tick: both squads full and ready start the guild match (`CONTEST`, the contest's rule set, stat policy and size; never rated, no treasury); from 2 min after the slot was due, both with 60 % ready. A start that fails (no room) tries again. 3 min after it was due (or after the lobby's start, if later): a side with 60 % ready wins without a match; none: both are out and the next opponent gets a bye; ready but still no room: the better seed advances |
| Result | the winner advances; a draw goes to the better seed (instead of "the higher total score": a draw in `KILLS` has equal kills). `VOID`, `DRAIN` or `TIMEOUT`: the better seed advances; an admin may decide a slot or play it again (`replay`: due in 3 min). A guild that is gone loses its slot. A win gives 30 guild points (week and season) and 2 × guild exp as a war |
| The end | places 1, 2, 3 (both semi-final losers), 5 (the quarter-final losers), …; prizes; a box for the roster players who played; the news post |
| Room reserve | from 10 min before a game is due the lobby keeps a room free for it on the nodes that play Guild War; the other modes and the guild queues wait (step 6a, D188, below) |

**As built (step 5f part 1, D186)**: up to the bracket.

| Part | As built |
|---|---|
| Admin | `POST /contests {type: TOURNAMENT, name, rules, maxGuilds, registrationOpensAt, registrationClosesAt, startsAt, prizes?, minGuildLevel?, reason}` makes a draft. `rules` is `{playersPerSide, ruleSet?, statPolicy?}`; unknown parts are refused. `endsAt` is planned (the last game of the final: the start + (rounds − 1) × 20 min + 60 min) and refused if given; the start is at most 60 days ahead. The default prizes are 10,000 · 6,000 · 3,000 × 2 · 1,500 × 4. `PUT` changes all of a draft; the same times sent again aren't checked. The publish (`CONTEST_OFF`) opens `REGISTRATION` with the post `contest-<id>-open`, shown until the start; it is refused once the registration closes. `GET /contests/{id}/entries` (with the rosters) and `/bracket`; the admin page has the form, the entries and the bracket |
| Register | `PUT /social/guild/contests/{id}/entry {accountIds}` by a leader or vice (`GUILD_NOT_ALLOWED`, `GUILD_NONE`) of an active guild of `min_guild_level` (`CONTEST_GUILD_LEVEL`), from `registration_opens_at` to `registration_closes_at` (`CONTEST_REGISTRATION_CLOSED`): `playersPerSide` to + 3 different members for `guild.treasury-member-hours`. The first `playersPerSide` are the starters (`contest_roster.substitute`); any of them may play. Sent again: the new roster, and the place in the order stays. A player on another guild's roster: `CONTEST_ROSTER_TAKEN`. At most 2 × `max_guilds` entries (`CONTEST_FULL`): as many wait as there are places. Every step locks the tournament's row first, so two of them never cross; whether it is a published tournament and the caller leads a guild is checked before that lock, so a refused request never holds it |
| Waiting | not a status of its own: an entry is `REGISTERED`, and beyond `max_guilds` in the order of registration (`registered_at`, then the guild id) its `waiting` is true |
| Withdraw | `DELETE …/entry` until 5 min before the start, when the check-in closes (`CONTEST_REGISTRATION_CLOSED`; `CONTEST_NOT_ENTERED`): the entry and the roster go, and a check-in ends. Registered again, the guild is last |
| Check-in | `POST …/check-in` from 20 to 5 min before the start (`CONTEST_CHECK_IN_CLOSED`); again changes nothing. It sets `guild.tournament_id` and `tournament_until` (change file `2026-12-23_tournaments.sql`). `tournament_until` is the planned end + 1 h, so a lost end frees the guild anyway. Until then the guild's queue, challenge and agree are refused with `GUILD_IN_TOURNAMENT`, and so are challenges against it. A guild in another tournament that goes on gets `GUILD_IN_TOURNAMENT` too. The two columns change only by updates of just them: the contest module may have read the guild before, and a stale guild written back whole would undo a newer change |
| Seating | the engine's step "the seating" (every 30 s), 5 min before the start, one transaction per tournament. The checked-in active entries take the places in the order of registration (`ACTIVE` with a seed); the others are `OUT` and free again. Fewer than 4: `CANCELLED`, every guild free, and the post `contest-<id>-cancel` ("Only n guilds checked in") ends the post of the registration. Else the seeds by the rating of the start's season (§4, D182), equal ratings in the order of registration. The bracket has every slot of every round (`contest_bracket`), round r at `starts_at + (r − 1) × 20 min`; a bye is decided at once and its guild is in round 2. The tournament is `RUNNING`, `ends_at` planned by the bracket's size |
| Players | `GET /social/contests/{id}` of a tournament has `entries` (no rosters), `myEntry` (with the roster) and `bracket` |
| Cancel | an admin's cancel frees every guild of the tournament (by the index `ix_tournament_id`, change file `2026-12-23_guild_tournament_index.sql`), and its entries are `OUT`, as after a seating with too few |

**As built (step 5f part 2, D186)**: the matches and the end. Two changes to the design above, chosen by the assistant (R33):
with both squads ready but no room the better seed wins only 10 min after the due time (not 3), so a short lack of rooms
doesn't decide a match; a leader or a vice may kick a member from the guild's tournament squad (not "members only leave
themselves"), so a player who is away doesn't hold a place.

| Part | As built |
|---|---|
| Runner | `TournamentRunner`, in every run of the engine (step "the tournaments", every 30 s) and after the end of each of its games (after the commit, on its own thread): one transaction per `RUNNING` tournament with its row locked first, every slot in the order of the rounds. A slot is `WAITING` → `DUE` → `PLAYING` → `DECIDED`; its `starts_at` is the due time of its next game |
| Waiting | with both guilds: `DUE` 3 min before its time; more than 2 min late (the engine was away) its time moves to 3 min from now, so the squads get their full time (D190). A side that stays empty (the slot before it ended without a winner): the other guild goes on as by a bye, or nobody. Each run keeps the guilds of a running tournament busy at least 60 min ahead (`tournament_until`), also when it runs later than its plan |
| Squads | for each `DUE` slot the lobby opens a squad for each guild (`lobby.md` §11): it has no opener (`opener` 0) and its `tournament` part; only the roster joins (`GUILD_SQUAD_ROSTER`), up to `playersPerSide`; a member leaves, and a leader or a vice may kick. A squad of the guild that forms or waits in a queue closes (`squad.gone CONTEST`); one that starts or plays keeps it from opening until the next run. The roster hears `notify CONTEST_MATCH_SOON`. After a restart of the lobby the squads of the due slots open again, and their times count from the lobby's start. The check-in takes the guild's squad out of its queue |
| Start | in the squad tick (every second): both squads full and ready start; from 2 min after the due time both with 60 % ready (3 of 5, 6 of 10), and only the ready members play. The guild match is `CONTEST` with the tournament's rule set, stat policy and size; Blue is the slot's side A. It is stored only while its slot is `DUE` for that game (else `squad.failed CONTEST_GAME_DECIDED`), and the slot is `PLAYING`. A start that fails (no room, the mode `GUILD_WAR` off) is `DUE` again and the squads try again 20 s later |
| No start | 3 min after the due time (or the lobby's start, if later): a guild with 60 % ready wins the game; neither: the slot is over (in the final the guild with more wins goes on, else nobody); both: they wait, and 10 min after the due time the better seed (the lower seed number) wins the game |
| Result | its game's winner wins it; a draw, `VOID`, `DRAIN`, `TIMEOUT` or an admin's void: the better seed. A game that never started (no room, a failed start, a timeout without a room) is `DUE` again; one whose start was lost (a lobby restart, a failure) gets its full time from now, and a game that the lobby stored before its restart without a room is `VOID` (`START_FAILED`) at once. A win gives 30 guild points (half by forfeit) and 2 × guild exp; never rated, no treasury. The final is won with 2 of 3; its game k is due at the final's time + (k − 1) × 20 min, at least 3 min after the game before |
| Next | the winner takes side A (from an even slot) or B of the next round's slot, due at its round's time and at least 3 min after; the other guild is free again |
| Squad end | its match ends, the tournament ends or is cancelled, the slot is decided, or 20 min after its fewer start without one |
| The end | when the final is decided: the places by the round of the loss, 2^(rounds − round) + 1 (a semi-final loser 3rd, a quarter-final loser 5th, …), the winner 1st; both finalists 2nd if the final had no winner. A guild that is gone has no place (`OUT`). A prize row per placed guild (§6, the box to the players who played a finished game for it), `CLOSING`, every guild free; the engine pays and finishes it, and the post `contest-<id>-end` names places 1 to 3 with their ties |
| Players | `GET /social/contests/{id}` of a `CLOSING` or `FINISHED` tournament: `standings` are the places, `myGuild` has its place and prize |
| Admin | `POST /contests/{id}/bracket/{round}/{slot}/decide {winnerGuildId, reason}`: a slot that isn't decided and has both guilds (`CONTEST_SLOT_WAITING`) is decided for one of them (also the final, at once); its open game is `VOID`. `…/replay {reason}`: a slot that has begun (due, playing, decided, or a final between its games; else `CONTEST_SLOT_NOT_BEGUN`) plays again from game 1, due in 3 min, its open game `VOID`, its winner out of the next slot, both guilds in the tournament again; only while the next slot waits for its first game (`CONTEST_SLOT_NEXT_BEGUN`), not for a bye (`CONTEST_SLOT_BYE`). Both answer the bracket; the admin page has both on the tournament. The cancel of a running tournament ends its open games (`VOID`, `ADMIN`): they pay nothing |

**As built (step 6a, D188)**: the room reserve, chosen by the assistant (R33, R36).

| Part | As built |
|---|---|
| Count | the engine's last step in every run (every 30 s): the slots of `RUNNING` tournaments that are `WAITING` or `DUE` and due within `contest.room-reserve-minutes` (10; 0 = no reserve), also a slot that waits for the winner of a game that plays (the room of a guild match closes at its end, and another mode could take its place), plus the first round of a tournament in `REGISTRATION` that starts by then (its checked-in guilds, at most `max_guilds`, minus half its bracket: the top seeds get a bye). Nothing while `mode.GUILD_WAR.enabled` is 0: no tournament game starts then |
| Hold | in the lobby's memory (`RoomReserve`); a count holds 2 min, so a stopped engine or a lobby restart holds nothing back for long (`tanio.lobby.contests-every` must stay well below it: 30 s); the log says each change |
| Free rooms | on the nodes that are up, open, play `GUILD_WAR`, have a worker at or below 40 ms and their I/O at most 200 ms behind: `maxRooms` minus the rooms in the status minus the rooms this lobby opened in the last 3 s that the status doesn't list yet; per game data version, as a room opens only for its version, so during a release each version keeps the reserve. A node that doesn't say its `maxRooms` (older than D135) means no known limit: nothing is held back |
| Holding back | while the free rooms of the client's version are no more than the reserve: `/play` and `party.play` of the open modes use rooms with seats and new rooms on nodes without Guild War, else `PLAY_NO_ROOM` ("The free rooms are kept for a tournament now"); the ranked war and clash queues start only as many groups as there are free rooms above the reserve (of the version with the fewest), the other squads keep their time in the queue, and a start that the reserve held back meanwhile goes back to its queue; a challenge that starts gets `PLAY_NO_ROOM` before its match is stored. Tournament games take the held rooms. Joining a friend's room and back into an own room are never held back. Many players who ask in the same second may each open one room before the status shows it, so the free rooms can fall a little below the reserve for a moment; a tournament start then tries again 20 s later |
| Admin | `GET /admin/lobby/online` has `roomReserve {rooms, until, freeRooms, holdingBack}` (`freeRooms` 2147483647: a node without a known limit); `PUT /admin/lobby/settings/contest.room-reserve-minutes` (0–60, change file `2026-12-25_room_reserve.sql`) |

## 6. Rewards

| Result | Guild points | Treasury (blue) | Guild exp |
|---|---|---|---|
| Ranked War win | 30 | 40 per starter who played + 1 per kill | 2 × the normal rate |
| Ranked War loss (played to the end) | 5 | 10 per starter who played | 2 × |
| Draw | 15 | 20 per starter who played | 2 × |
| Guild Clash, places 1 / 2 / 3 / 4 | 20 / 12 / 6 / 2 | 40 / 20 / 10 / 0 per starter who played | 2 × |
| Challenge | 0 | 0 | 0 |
| Contest match (tournament) | 30 for a win | only the contest prize | 2 × |

All values **(default)**. These replace the normal team-mode income of `guild.md` §3 for these modes; they
aren't added to it. The guild level bonus (+2 % per level) applies.

- **Personal rewards**: players get their normal exp, pickups and win bonus on top. A Challenge gives
  exp and pickups within the usual caps, but no win bonus and no quest progress.
- **Contest prizes** go to the **guild treasury**, and the leader distributes them (D27). In addition, each
  player who took part can get a personal **reward box** (`liveops.md` §3), set per contest.
- **Default prizes** (blue gems to the treasury; the admin can change them per contest):

| Contest | Prizes |
|---|---|
| Season, by tier | Bronze 300, Silver 700, Gold 1,500, Platinum 3,000, Diamond 5,000 |
| Season, top 10 (on top) | 1st 10,000 · 2nd 7,000 · 3rd 5,000 · 4th–10th 2,000 |
| Tournament (16 guilds) | 1st 10,000 · 2nd 6,000 · lost in the semi-final 3,000 each · lost in the quarter-final 1,500 each |
| Points event | 1st 5,000 · 2nd 3,000 · 3rd 2,000 · 4th–10th 1,000 |

- **No red gems** as prizes. Red gems stay a currency that is bought, except for special events by an admin.
- **No stakes or entry fees** in v1. Gems can be bought with real money, so betting them on a match
  could count as gambling in some countries.

Limits against farming: the first 10 guild matches per guild and game day pay treasury income; two
guilds can play at most 3 rated wars against each other per day (later ones are unrated and unpaid); a
forfeit win pays half.

**As built (step 4g part 2, D175)**, for a rated war, in the transaction of its `MatchRecorded`, to each active guild:

| What | Value |
|---|---|
| Rating | Elo of the ratings at the result (K 32, zero-sum, never below 0). A forfeit: the side that didn't come loses its change, the winner gets 0 |
| Guild points (of the game week and, from step 5b, the season, `guild_points`) | win 30 (by forfeit 15), draw 15, loss 5 (by forfeit 0) |
| Treasury (blue) | per starter who played (a final life in the match): win 40 + 1 per kill of the side, draw 20, loss 10; a forfeit win half, a forfeit loss nothing; × the level bonus; only within `guild-war.paid-matches` (10) paid guild matches of the guild on the game day, and within `guild.treasury-daily-cap` together with the team-mode income; ledger reason `GUILD_MATCH` |
| Guild exp | `2 × (kills of the side × guild.exp-per-kill + starters who played × guild.exp-per-win if won)`, a forfeit win half |
| Counters | `guild_stats`: a match, a win, kills, seconds, `rating`, `ranked_wars` + 1; `guild_points.ranked_wars` + 1 (from step 5b not after a forfeit, and also on the season row, D182) |

`rated` (and so `paid`) is decided when the match is stored: a ranked war of two guilds that had `guild-war.rated-per-pair` (3)
rated wars on this game day is played for nothing. A challenge gives the guilds nothing; a guild that is gone gets nothing. The
players keep their personal rewards from player-service in every case.

**As built (step 4h part 4, D179)**, for a Guild Clash: each side gets the place and the points of its final lives in the result
(`guild_match_side.place` and `score`). A side without a final life (none of its starters came) comes after every side that had
one. Each active guild then gets:

| What | Value |
|---|---|
| Guild points | by place 20 / 12 / 6 / 2; after a forfeit the winner half, the others 0 |
| Treasury (blue) | per starter who played, by place 40 / 20 / 10 / 0; after a forfeit the winner half, the others nothing; with the level bonus and the limits of a war (`guild-war.paid-matches`, the daily cap) |
| Guild exp | as a war: `2 × (kills of the side × guild.exp-per-kill + starters who played × guild.exp-per-win if won)`, a forfeit win half |
| Counters | `guild_stats`: a match, a win for the winner, kills, seconds; no rating; `ranked_wars` stays, in `guild_stats` and in `guild_points` (the boards show ranked wars) |

A side without a starter who played gets only the match in `guild_stats`. A clash is always `paid` and never `rated`. A result
from a ranking before step 4h has no places: the winner is 1st, the others 2nd (with a warning in the log).

## 7. Match lifecycle and failures

lobby-service owns the state of a guild match. The game-server only plays it.

```
CREATED → RESERVED (room held) → PLAYING → FINISHED
                                         ↘ VOID
```

1. The lobby inserts `guild_match` and calls `POST /internal/reservations` with a `lineup`: guildMatchId, `friendly`, `ruleSet`,
   and per side its team, guild and starters (`realtime-and-rooms.md` §10). The rule set comes from the lineup (D183; without
   one the mode's own, `KILLS` or `CLASH`); the start level and the other numbers are those of the mode file.
2. At the end every final life carries the `guildMatchId` to ranking-service. ranking-service stores the match and publishes
   `MatchRecorded` with it, also for a match that didn't count (`VOID`, `DRAIN`, friendly). A room that nobody entered has no
   final life and sends nothing: the lobby's timeout ends that match as `VOID` (D165(5)). Each life of a friendly match has
   `friendly`: no quest and no board counts it.
3. The lobby consumes the event. In **one transaction** it sets FINISHED, updates rating, guild exp, points
   and treasury, advances the bracket or points table, and writes its own events.

| Failure | Handling |
|---|---|
| The game-server crashes during a match | no result ever arrives. The lobby's timeout (`TIMEOUT`, below) sets VOID 10 min after the match deadline. No rating or rewards. A tournament game that ends VOID goes to the better seed; an admin may play the slot again (`replay`, §5.3) |
| The result is late (ranking was down) | it's spooled and arrives later. After 10 min past the match deadline the match is VOID; a later result doesn't change rating, treasury or bracket, but players keep their personal rewards |
| The lobby restarts | queues and open squads are lost and reopened by the leader (the squads of due tournament games open again by themselves). Running matches go on, and scheduled matches and brackets continue from MySQL |
| No room capacity at tournament time | avoided: the other modes open no new room on the Guild War nodes while their free rooms are no more than the tournament games due in the next 10 min (step 6a, D188); a start without a room tries again (D186) |

A contest prize has a unique key `(contest_id, guild_id)`, so it's paid once.

**As built (step 4g part 2, D175)**: the states are `CREATED` (stored), `RESERVED` (its room is open), `FINISHED` and `VOID`; there
is no `PLAYING`, as the lobby doesn't hear when the warm-up ends. Every change locks the match row first, so a match ends once.
The room is marked in the match (`RESERVED`) before any starter gets a ticket; a match that an admin ended meanwhile gives none.
**One open match per guild** (D190, D193): a match of any kind, a tournament game too, is stored only while none of its guilds
has a `CREATED` or `RESERVED` one, checked under the guild locks; else the starters of the busy guild lose their ready. Ended
matches outside contests are deleted 400 days after they were made, those of contests never (`database.md` §7, D192).

| End | `end_reason` |
|---|---|
| The result: `GOAL`, `TIME` or `FORFEIT` | as the room's; FINISHED with the sides (kills or a clash's points, place, ratings, treasury income) and the starters (played, kills, seconds) |
| The result: `VOID` (both sides short, everybody left) or `DRAIN` | VOID with the match id; no rating or rewards |
| No node opened the room | `NO_ROOM`: VOID; its challenge is open again |
| Another failure before the tickets (a starter banned meanwhile, a database error) | `START_FAILED`: VOID; its challenge is open again |
| No result 10 min after the deadline (start + warm-up + time limit + overtime + end screen) | `TIMEOUT`: a job every minute; a crashed node, a lost result. A later result changes nothing in the lobby |
| An admin, `POST /admin/lobby/guild-matches/{id}/void {reason}` | `ADMIN`, with an audit row |

The lobby doesn't watch node restarts for guild matches: the timeout ends such a match (the first row). A starter who drops
gets back in with `POST /play {mode: GUILD_WAR}` (`lobby.md` §11).

## 8. Capacity

Guild War and Guild Clash are planned at 8 % of players (`game-modes.md` §3). A 32-guild tournament
needs 16 more rooms in round 1. Together that's about 134 rooms, within the capacity of 144.

## 9. Data (`tanio_social`)

All columns: `database-schema.md` §6.2 and §6.3.

| Table | Content |
|---|---|
| `guild_stats`, `guild_points`, `guild_daily` | rating; points per week and season; daily limits (income up to `guild.treasury-daily-cap`, 1,000 blue; `guild-war.paid-matches`, 10 paid matches) |
| `guild_match`, `guild_match_side`, `guild_match_player` | one guild match, its 2–4 sides, its players. `rated` and `paid` are decided at the start |
| `guild_challenge` | challenges between two guilds |
| `contest`, `contest_entry`, `contest_roster` | contest, registered guilds, locked rosters |
| `contest_bracket` | tournament tree, with the won games per side for the best-of-3 final |
| `contest_member_score`, `contest_prize` | points event per player; prizes, paid once |

Events published: `ContestRewardIssued` (→ player: reward box); the guild boards come from the lobby's own tables (D165), so
there is no `GuildRatingChanged`. Events consumed: `MatchRecorded`, `ResultRecorded`. Contest announcements and results are posted
as news with the event `SystemNewsRequested` to player-service (D181); there is no `/internal/news` call.

## 10. Not in v1

Wars larger than 10 v 10 (they need several rooms per war or a bigger room), contests for single players (they have the
season leaderboards), spectators, stakes, and double-elimination brackets.
