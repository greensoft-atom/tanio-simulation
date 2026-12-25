# Results, Statistics and Leaderboards

Status: **v1.8** (2026-12-25, R31, R33, R35, R43, D117, D118, D133, D134, D171–D174, D179), **built in step 2e** of Phase 2, matches in
step 4e, `MatchRecorded` and the guild tags (§6) in step 4f, guild matches in step 4g, the places of a Guild Clash in step 4h. Service
`ranking-service`, port 8130, database `tanio_ranking`. Where results come from: `realtime-and-rooms.md` §9. Columns:
`backend/ranking-service/db/schema.sql`.

**In one sentence**: ranking-service keeps every life that was played, counts statistics and boards from it, and tells
player-service what each player gets.

## 1. What ranking-service does

| Module (top first, like D91) | Topic | Tables |
|---|---|---|
| `events` | handles `ProfileChanged` and `GuildChanged` | |
| `admin` | results of a player, clear boards; status, settings, dead events (`administration.md` §4.4) | |
| `results` | takes the results of the game-servers, stores them, publishes `ResultRecorded` | `life_result`, `match_result`, `match_participant` (§11) |
| `stats` | totals per player and mode | `player_stats` |
| `boards` | leaderboards, the copy of the public card and of the guilds | `leaderboard_entry`, `player_card`, `guild_card` |

A module calls only modules below it, as in player-service (`code-guide.md` §3). `results` calls `stats` and `boards`; `stats` asks
`boards` whether a card is deleted (§4).

## 2. The way of a result

```
game-server                     ranking-service                                    player-service
 a life ends
 → spool file ── POST /internal/results ──▶ one transaction per result:
   (every second, §9 of                       1 life_result        (known already? → skip all)
    realtime-and-rooms.md)                      match_result, match_participant (a final life, §11)
                                              2 player_stats       (one row)
                                              3 leaderboard_entry  (score ×4 periods, kills ×4, wins ×4)
                                              4 outbox: ResultRecorded ── /internal/events ──▶ one transaction:
                                                                                               lock player → equipment used,
                                                                                               exp, level-ups, gem gifts,
                                                                                               blue gems (daily limit)
```

A life with a guild (`guildId`, step 3e) goes to the lobby too, for the guild exp (`guild.md` §7.1).

From the end of a life to the gems in the wallet takes about 1–2 s. If a service is down, the result waits at the step before it and
nothing is lost: in the spool, then in the outbox.

## 3. Taking results: `POST /internal/results`

- Body: a list of at most 500 results in the format of `realtime-and-rooms.md` §9.
- Answer 200: `{"stored": 12, "duplicates": 0, "refused": [{"lifeId": "…", "reason": "…"}]}`. The game-server keeps the refused
  results in `spool/refused/` and deletes the file (`realtime-and-rooms.md` §9).
- **Checks** (`LifeResult.problem` in `tanio-game`): all fields present, numbers not negative, ids above 0, `roomId` of 1 to 24
  characters, `endedAt` ≥ `startedAt`, mode known, `endReason` known, `endedAt` not in the future (1 min tolerance), not older
  than 35 days (it would be deleted by the purge at once and could then be stored twice). A refused result is a bug: ERROR in
  ranking's log, and the game-server's status counts the refused files (`spool.refused`). Sending it again at once wouldn't help;
  after the fix (for example a ranking that knows a new mode) the admin sends the refused file again, and nothing is lost.
- **One transaction per result** (`transactions.run`), steps 1–4 of §2. Step 1 inserts the row; if the `life_id` exists already, the
  result is a duplicate and nothing else happens. So a file that is sent twice never counts twice.
- **When MySQL refuses the insert**, ranking looks for the `life_id` again: found, the other instance stored the same life at that
  moment (a duplicate); not found, MySQL refused a value (too long, too big), and the result is refused with MySQL's words (D134).
- **No owner row to lock** (an exception to D68): all writes are sums and maximums in single rows (`INSERT … ON DUPLICATE KEY UPDATE`),
  which MySQL does atomically, and always in the same order (stats, then boards in a fixed order). Two instances can take two files
  of the same player at the same time; a rare deadlock is repeated by `Transactions`.
- **The event id of `ResultRecorded` is the `lifeId`**. So even a mistake that stored a result twice would be given once by
  player-service.
- Speed: 2,000 players with lives of about 4 minutes are about 8 results per second, about 10 rows each.

## 4. Statistics (`player_stats`)

One row per account and mode, changed by every result: `games` + 1, `kills` + kills (without bots), `deaths` + 1 if `KILLED`,
`best_score` = the larger one, `play_seconds` + `activeSeconds`. `wins` + 1 for a qualified won final life of a match (§11). An
empty final life (battle level 0: the player was dead or waiting at the end of the match) adds no game.

`GET /me/stats` and `GET /players/{id}/stats` return one entry per mode and the total. A deleted player: 404, a banned one is shown
(like the public card, D109). An account without a card or a life gets zeros, not 404: its card may still be on its way (D134).

## 5. Boards

### 5.1 Kinds

| Board | Value | Per | Periods |
|---|---|---|---|
| `score` | the best life score in the period | mode | day, week, season, all time |
| `kills` | the sum of kills in the period, bots not counted | mode | day, week, season, all time |
| `level` | player level; at the same level, who reached it first | — | all time, read from `player_card` |
| `wins` | the sum of qualified won matches in the period (§11) | mode | day, week, season, all time |
| guild boards | not here: the lobby has them (`GET /social/guild-boards`: rating, guild points of the week or the season) | guild | |

Bots never appear: they write no results. Equal values: who reached the value first is higher (`reached_at`).

### 5.2 Periods

The game day zone (`tanio.game-day.zone`, D59) decides the day. A result counts in the periods of its `endedAt`, also when it arrives
late.

| Period | `period_key` | Example | Kept |
|---|---|---|---|
| day | the game day | `2026-12-22` | 35 days |
| week | ISO week of the game day, with the ISO week-based year (`IsoFields` in Java): 2027-01-01 is in `2026-W53` | `2026-W52` | 13 weeks |
| season | 28 days from the setting `season.first-day` (a Monday, D47) | `S3` | for ever |
| all time | `all` | `all` | for ever |

Before `season.first-day` there's no season board. The admin API takes only a Monday written like `2027-01-04`, and no new value
once a season has results: the numbers of the old seasons would move (`SeasonStartCheck`, 400 `SETTING_WRONG_VALUE`, D134). A
broken value written into the table by hand stops only the season rows, with an ERROR in the log once a minute. The calendar is
`Seasons` of `tanio-common`; the lobby counts its guild seasons with it and its own copy of the setting (D182).

### 5.3 Writing

Per result, up to 12 rows: `score`, `kills` and `wins` for the 4 periods (`kills` only if there were kills, `wins` only for a
qualified win, `score` not for an empty final life). MySQL 8.0.28 with the row alias (the old
`VALUES()` function is deprecated):

```sql
INSERT INTO leaderboard_entry (board, mode, period_key, subject_id, value, reached_at)
VALUES ('score', 'FFA', '2026-W52', 42, 5120, '2026-12-22 10:00:00.000') AS new
ON DUPLICATE KEY UPDATE
  reached_at = CASE WHEN new.value > leaderboard_entry.value THEN new.reached_at
                    WHEN new.value = leaderboard_entry.value THEN LEAST(leaderboard_entry.reached_at, new.reached_at)
                    ELSE leaderboard_entry.reached_at END,
  value      = GREATEST(leaderboard_entry.value, new.value);
```

`reached_at` comes first, because MySQL applies the assignments from left to right. A late result with the same value but an
earlier end wins the tie, as it should. For `kills` the update is `value = value + new.value, reached_at = GREATEST(reached_at,
new.reached_at)`: the sum was reached with the newest result, also when an older one arrives late.

### 5.4 Reading

`GET /api/v1/leaderboards/{board}?mode=FFA&period=day|week|season|all&limit=50` (at most 100):

```json
{"board":"score","mode":"FFA","period":"week","periodKey":"2026-W52",
 "entries":[{"rank":1,"accountId":42,"nickname":"Hero","tag":1234,"avatar":"","level":31,"guildTag":"WOLF","value":51200}],
 "me":{"rank":318,"value":5120}}
```

- **Top N**: entries joined with `player_card` where `hidden = FALSE`, ordered by `value DESC, reached_at`, using the index of the
  table. `STRAIGHT_JOIN` makes MySQL read the entries first: on its own it read every card and sorted (0.4 s with 100,000 players
  instead of 1 ms, D134). `guildTag` (empty = none) comes from `guild_card` by a subquery per row: a join made MySQL use a hash
  join over the few guild cards and sort all entries again (D173). Cached 30 s per board, mode and period in each instance, the
  `level` board too. So a ban, an unban or
  clearing the boards shows in the tops within 30 s; clearing shows at once in the instance that did it (D134).
- **My rank**: the number of visible entries before mine, at most 10,000. Above that, `rank` is empty and the client shows
  "10,000+". `me` is empty without an entry. Two counts (D134): the entries of banned players before mine (few: from the index
  `(deleted, hidden)` of the cards), and all entries before mine from the board's index alone, at most 10,000 plus the banned ones.
  The rank is the second minus the first: 11 ms at 10,000 instead of 80 ms with a card read per entry. An entry whose card hasn't
  arrived yet is counted below it, though not shown, until the card comes (normally within a second).
- **`level`**: from `player_card`, `ORDER BY level DESC, level_reached_at`, with the index `(hidden, level DESC, level_reached_at)`,
  which also counts the rank alone (8 ms at 10,000).
- An entry whose card hasn't arrived yet isn't shown; it appears with the card, normally within a second.

### 5.5 Hidden players

A banned or deleted account is hidden on all boards (`player_card.hidden`, from `ProfileChanged`). A banned player's entries stay,
so an unban shows them again. To remove a cheater's values for good, an admin clears the boards of the player (`administration.md`
§4.4). A deleted account's entries are deleted with its card's change, and later results of it write none (deleting is final, D107):
so the hidden entries are only those of banned players, which keeps the ranks quick (§5.4, D134). Its lives and statistics stay.

## 6. Copy of the public card (`player_card`)

| Event | From | Effect |
|---|---|---|
| `ProfileChanged` {nickname, tag, avatar, level, vipLevel, status, profileVersion, guildId}; the account id is the aggregate id | player | insert or update, only if `profileVersion` is newer. If the level rose (or the card is new): `level_reached_at` = the time of the event. `hidden` = status `BANNED` or `DELETED`; `deleted` = `DELETED` (statistics answer 404, board entries deleted). `guildId` (step 4f): the player's guild, null = none; missing from an older player-service = none |
| `GuildChanged` {name, tag, level, version}; the guild id is the aggregate id | lobby | into `guild_card`, unless `version` is lower than the stored one (the same version is written again: an admin sends all cards, `guild.md` §9). A disbanded guild has no tag, so it isn't shown |

**When player-service sends `ProfileChanged`** (D118): whenever `player.profile_version` rises. That happens for every change that
others can see: nickname, look, level, VIP level, and a change of the account status (ban, unban, deletion). It's done in **one
place**: `ProfileService` remembers the version when it locks the player, and just before the commit it writes `ProfileChanged` into
the outbox if the version rose. So no code path can forget it. A new player sends its first card when it's created. The guild
comes the same way (D173): lobby tells player-service (`GuildMembershipChanged`), whose new `guild_id` raises the version, so the
card in ranking has one version for all its fields. The same event goes to lobby too, for its `player_card` (`lobby.md` §8).
Players created before step 2e have no card until their next visible change; on a dev database `db reset` fixes that (there is no
production data yet).

**Why the ban comes through player-service** and not straight from identity: player-service already puts the status events in
order (the time decides, D95), and one sender with one version number can't be mixed up. With two senders, a ban that arrived before
the first card would be lost, and the player would show on the boards. `Player.changeStatus` raises `profile_version` for every
real change of the status: ban, unban and deletion (D133).

## 7. Rewards in player-service

The handler of `ResultRecorded` (module `events`) first lets `shop` take the equipment used in the life out of the inventory
(`itemsUsed`, `economy-and-shop.md` §4.1, D143: also for banned accounts and old lives), then calls one service in `progression`. One
transaction, the player locked first:

| Part | Rule | Settings in `tanio_player.setting` |
|---|---|---|
| Who | nothing for a banned or deleted account (D117); every end reason pays, `KICKED` and `DRAIN` too | |
| When | only for a life that ended in the last 13 days (`BattleRewards.MAX_AGE`, D134): the inbox remembers an event for 14 days, so an older life could be paid twice | |
| Player exp | `min(cap, floor(earned / 16) + 5 × floor(activeSeconds / 60))`, plus the win bonus beside the cap for a qualified won final life of a match (§11) | `battle.score-per-exp` 16, `battle.exp-per-minute` 5, `battle.exp-cap` 600, `battle.win-bonus-exp` 100 |
| Level-ups | `LevelService.addExp`: new grades and their gem gifts, as for exp boxes | `player_level_rule` |
| Blue gems | `gems × pickup.blue-per-gem`, at most what is left of the daily limit on the game day of `endedAt` (`player_daily.pickup_blue`) | `pickup.blue-per-gem` 5, `pickup.daily-cap-blue` 300 |
| Quests | progress of the daily and overall quests (step 4b, `liveops.md` §2); `PLAY_MATCHES` and `WIN_MATCHES` count qualified final lives only. Guild exp is the lobby's (step 3e): it gets `ResultRecorded` only for a life with a `guildId` | |

- The gems are booked with the reason `MATCH_PICKUP` and the `lifeId` as reference; the unique key of the ledger stops a double
  booking (D70). The inbox stops a double exp.
- Example: a life of 4 active minutes that earned 2,000 battle exp gives 125 + 20 = **145 player exp**, about the planned average of
  150 (`progression-plan.md`).
- **No fixed amount per kill.** A kill pays through `earned`: 25 % of the victim's exp (bots half of it). A tank that respawns keeps
  only half its level, so two friends who kill each other again and again get less with every kill; farming shapes pays more. A
  fixed amount per kill could be farmed that way, also on bots, which come back every few seconds.
- `progression.md` §3.1 has the same formula.

## 8. API

| For | Method and path | Answer |
|---|---|---|
| Player | `GET /api/v1/leaderboards/{board}?mode=&period=&limit=` | §5.4 |
| Player | `GET /api/v1/me/stats` · `GET /api/v1/players/{id}/stats` | §4 |
| Player | `GET /api/v1/me/matches?cursor=&limit=` | own lives of the last 35 days, newest first: mode, start, end, score, kills, bot kills, shapes, gems, active seconds, highest level, reason. The cursor is the end of the last life on the page (ms); two lives of one account don't end in the same ms (D134). Without the empty final lives of matches |
| Player | `GET /api/v1/me/match-results?cursor=&limit=` | own matches of the last 35 days, newest first (§11) |
| Admin | `GET /api/v1/admin/ranking/players/{id}/results?cursor=` | the lives with node, room, killer, match id, the items used and arrival time; empty final lives too. An empty final life ends in the same ms as the life before it (a tank killed in the last tick, a player who left during a fight), so at a page boundary one of the two can be missing; the match (`/matches/{matchId}`) shows every player (step 6b) |
| Admin | `GET /api/v1/admin/ranking/players/{id}/match-results?cursor=` | the player's matches, as the player sees them |
| Admin | `GET /api/v1/admin/ranking/matches/{matchId}` | one match: node, room, start, end, reason, winner, counted, arrival, and every player (team, guild, won, qualified, score, kills, seconds; in a Guild Clash its side's place and points). 400 `VALIDATION_FAILED` for a broken id, 404 `MATCH_NOT_FOUND` |
| Admin | `POST /api/v1/admin/ranking/players/{id}/clear-boards` | `{reason}`: deletes the player's board entries of all periods |
| Admin | status, settings, dead events | the common admin endpoints of every service (`administration.md` §4.1) |
| Game-server | `POST /internal/results` | §3 |

## 9. Data

**Changes in `tanio_ranking` for Phase 2** (made in step 2e; change file `2026-12-22_results_phase2.sql`):

| Table | Change | Why |
|---|---|---|
| `life_result` | new columns `earned BIGINT` and `active_seconds INT`; the comment of `end_reason` lists `KILLED`, `LEFT`, `DISCONNECTED`, `KICKED`, `DRAIN`, `ROOM_ERROR` | rewards and statistics need them (§7) |
| `player_card` | `total_exp` is replaced by `level_reached_at DATETIME(3) NULL`; the index becomes `(hidden, level DESC, level_reached_at)`, and `(deleted, hidden)` is new; new `deleted BOOLEAN`. The table comment: filled by `ProfileChanged`, `hidden` included (from step 4f also the guild, D173) | order of the level board (D118). The total exp changes with every life; sending it each time would be an event per life for one board |
| `setting` | new, the common table | `season.first-day` |

**Changes for Phase 4** (step 4e; change file `2026-12-23_matches.sql`): `match_result` gets `counted` and `received_at`;
`match_participant` gets `qualified` and `ended_at`, `won` may be empty, and the index `(account_id, ended_at)` replaces
`(account_id, match_id)` for the list of a player's matches.

**Purge** (`tanio.purge.rules`): `life_result` and `match_result` after 35 days (`ended_at`; `match_participant` goes with its match,
`ON DELETE CASCADE`); `outbox` and `processed_event` as everywhere. Board rows
are deleted by period, not by time: every night the job lists the day keys older than 35 days and the week keys older than 13 weeks
and deletes `WHERE board = ? AND mode = ? AND period_key = ?` in batches of 5,000. That is the start of the primary key, so no other
rows are read. Sizes: `database.md` §7.

## 10. What can go wrong

| Case | What happens |
|---|---|
| ranking-service is down | results wait in the game-servers' spool files; boards and rewards come later, nothing is lost |
| player-service is down | `ResultRecorded` waits in ranking's outbox (`database.md` §6) |
| A result arrives twice | the primary key `life_id` notices it; nothing is counted again |
| A result arrives late | it counts in the periods of its end; older than 35 days → refused (§3) |
| A result has a value ranking doesn't know (a new mode) | refused and kept in the game-server's `spool/refused/`; sent again after ranking is updated |
| The card of a new player is missing | its entries are shown when the card arrives |
| An old `ProfileChanged` arrives after a newer one | ignored by `profileVersion` |
| A guild's card hasn't arrived, or a tag is wrong | the entry has no tag until it comes; an admin sends all guild cards again (`administration.md` §4.5, `send-cards`) |
| The final lives of a match arrive from several spool files, or one twice | the first stores `match_result`, the others only add their `match_participant` row; a duplicate life skips all (§3) |
| A player's final life never arrives (refused) | the match has one player less in `match_participant`; the others are not affected, but the lobby never gets `MatchRecorded`: the nightly check `matches` names a counted match or a guild match of the last 2 days that has fewer final lives than `players` an hour after its end (`administration.md` §5) |

## 11. Matches (step 4e, D171)

A match room (`game-modes.md` §8) ends every match with a **final life** for every player in the room: the life of an alive tank
ends with `MATCH_END`; a dead or waiting player gets an empty life (start = end, battle level 0), and so does (from step 4f) every
account that played in the match and left before its end, never qualified. Its result carries the **match
part** (`realtime-and-rooms.md` §9): match id, start, end, end reason (`GOAL`, `TIME`, `FORFEIT`, `DRAIN`; a guild match also
`VOID`), winner (0 = none), `counted`, the team, and the kills, exp earned and active seconds of all the player's lives of the match,
`qualified` and `won`, `players`: how many final lives the match has (1–255, step 4f, D172; empty from an older game-server: the
life counts, the lobby gets nothing for the match), and `guildMatchId` in a guild match (step 4g, D174; `match_result.guild_match_id`).
A Guild Clash part also has `place` and `teamScore` (step 4h part 3, D178): ranking checks them (`MatchPart.problem`), stores them
in `match_participant.place` and `team_score` and passes them on in `MatchRecorded` (step 4h part 4, D179; change file
`2026-12-23_match_places.sql`); empty in every other mode.
`LifeResult.problem` takes a match part only with `MATCH_END`.

| Step | What ranking does, in the transaction of the life (§3) |
|---|---|
| `match_result` | stored once per match id (`INSERT … ON DUPLICATE KEY UPDATE match_id = match_id`, nothing changes): the first final life writes it, `received_at` is its arrival |
| `match_participant` | one row per final life: team, guild, `won` (empty for a draw), `qualified`, score = exp earned, kills, seconds, the match's end; in a Guild Clash its side's place and points |
| `player_stats` | `wins` + 1 for a qualified win; an empty final life adds no game |
| Boards | `wins` + 1 in the 4 periods for a qualified win; an empty final life writes no score; a life of a friendly guild match (`LifeResult.friendly`) writes nothing (D174) |
| `ResultRecorded` | carries `qualified` and `won`: the win bonus of player-service (§7), the match quests (`liveops.md` §2), the guild exp per win (`guild.md` §7.1); and `friendly` for every life of a friendly guild match, which no quest counts (D174) |
| `MatchRecorded` | step 4f (D172): when the stored final lives of a counted match (from step 4g also of any guild match, with its `guildMatchId`, D174) reach its `players`, one event to the lobby with the match id as event id: mode, end, end reason, winner and each participant's account, team, guild, `won`, `qualified`, kills and seconds (in a Guild Clash also `place` and `teamScore`, 4h); the guild stats and treasury (`guild.md` §3). The insert of `match_result` holds that row's lock until the commit, so of two final lives at the same moment the second one counts both |

`GET /me/match-results` lists for each match: id, mode, start, end, end reason, winner, `counted`, the team, the outcome (`WON`,
`LOST`, `DRAW`, or `NONE` for a match that was stopped or not played: `DRAIN`, `VOID`), `qualified`, score, kills and seconds. The outcome says who won also
when the match didn't count; only `qualified` gives the win bonus, the wins and the quests. The empty final lives are only in it, not in `GET /me/matches`; the admin's
list of lives shows them.
