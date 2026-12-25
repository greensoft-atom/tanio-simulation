# LiveOps: Quests, Rewards, News

Status: **v1.6** (2026-12-25, R43: checked against the code). Implements D33–D35, D59, D60, D81, D82, D159 and D160 (requirements
R7, R12, R16). Rewards and news (§3, §4) are built (step 4a, D159, D167; as built: §6), quests (§2) too (step 4b, D160, D168;
as built: §7), system posts in step 5a (§4, D181). Service: `player-service`, module
`liveops`, schema `tanio_player`. Quest progress and reward claims change the wallet, exp and
inventory in **the same transaction**, which is why they live next to the economy (`services.md`).
Numbers marked **(default)** are starting values.

## 1. Game day

The daily reset happens at 00:00 in the **game time zone**, set in config `tanio.game-day.zone`.
The default is `UTC` (D59). In the code: `GameDay.today()`. Daily quests, daily login and VIP daily bonuses all use the same
`gameDay` value. If most players live in one country, set its zone **before launch** (for example `Asia/Seoul`). A later
change makes one game day shorter or longer.

## 2. Quests

### 2.1 Definitions (`quest_def`, edited by admins)

| Field | Meaning |
|---|---|
| `kind` | `DAILY` (resets every game day) or `OVERALL` (once per account, achievements; can be chained with `prev_quest_id`) |
| `objective` | `KILL_PLAYERS`, `DESTROY_SHAPES`, `PLAY_MINUTES`, `PLAY_MATCHES`, `WIN_MATCHES`, `REACH_BATTLE_LEVEL`, `EARN_SCORE`, `COLLECT_GEMS`, `USE_EQUIPMENT`, `REACH_PLAYER_LEVEL`, `LOGIN_DAYS`, `GUILD_WINS`, `PLAY_GUILD_MATCHES` |
| `mode_filter` | null = any mode, or one mode (e.g. `FFA`) |
| `target` | e.g. 10 (kills), 30 (minutes) |
| `reward` | JSON: `{"blue":30,"exp":100,"items":[{"code":"MINE","qty":1}]}`. Every part is optional. The same format as in packages of the shop; in the code: `Reward` |
| `min_player_level`, `weight`, `enabled`, `sort` | |

R7 examples: "kill 10 enemies" = `DAILY, KILL_PLAYERS, target 10`. "Take part in FFA for 30 min" =
`DAILY, PLAY_MINUTES, mode_filter FFA, target 30`.

**Reward of every daily quest (default)**: **30 blue + 100 exp**, so 150 blue and 500 exp for all five (D81, D82). The exp is
important for players with little time: with 20 minutes per day, a third of their exp comes from quests.

`COLLECT_GEMS` counts gems in the arena (pieces), not their value in blue.

### 2.2 Assignment and progress

- Each game day, the player gets **5 daily quests (default) + VIP extra**. They're picked by
  weighted random from the enabled pool. All rows of the day are written into `player_quest` together, when the list is viewed or the
  first progress arrives. So the list stays the same for the whole day, even if an admin changes the pool.
- The game day of a result is the day on which the life **ended**, also if the result arrives later.
- Overall quests: all enabled ones whose `prev_quest_id` is done.
- **Progress comes only from the server**: the game-server's life/match results carry counters
  (`kills`, `botKills`, `shapes`, `secondsAlive`, `mode`, `maxBattleLevel`, `score`, `gems`, `equipmentUsed`,
  `won`). ranking-service puts them into `ResultRecorded`. player-service updates all matching quests
  in the same transaction that grants exp and gems (inbox dedupe by eventId). The client never
  reports progress.
- `player_quest(account_id, quest_id, period_key, progress, completed_at, claimed_at)`, with
  `period_key` = gameDay for DAILY and `-` for OVERALL.

### 2.3 Claiming

Completed quests are claimed by the player: `POST /me/quests/{questId}/claim`. That grants the
reward and writes ledger rows; it's idempotent. Unclaimed daily quest rewards **expire at the
reset (default)**. Overall quests never expire.

## 3. Rewards (reward box)

R7: "daily login, birthday, holiday rewards. player can claim rewards by click reward box."

All claimable rewards appear as **reward boxes**. The client shows the list and the player clicks
to claim.

| Source | Rule **(default)** |
|---|---|
| **Daily login** | a 7-day cycle calendar (`daily_login_rule(day 1..7, reward)`). One claim per game day. Blue gems per day: **100, 50, 50, 100, 50, 100, 200** = 650 per cycle. The 100 on day 1 pay the first cannon upgrade. After day 7 the cycle restarts. Missing a day doesn't reset the cycle; the player just continues. VIP multiplier on gem amounts |
| **Birthday** | needs the player's birth **month and day** (set once on the profile, then locked; the year isn't stored). Claimable from the birthday through 6 days after, once per year. 29 February counts as 28 February in normal years. Only for an account older than 30 days; 300 blue (`reward.birthday-blue`) |
| **Holiday** | admin-created campaigns `reward_campaign(name, starts_at, ends_at, reward, min_level, enabled)`, e.g. New Year, at most 60 days. Claimable once per account while the campaign is active; switched off, its unclaimed boxes stop too |
| **Contest** | guild contests can give a box to every player who took part (`guild-battles.md` §6). Created from the `ContestRewardIssued` event (Phase 5). Built in step 5a (D181): `ContestRewardIssued {contestId, reward, expiresAt}`, the account as the aggregate, makes the box `CONTEST` with ref = the contest id, once per player and contest by the unique key; the lobby checks the reward when the contest is saved, player-service again (one that isn't a gift any more makes no box, with an ERROR in player-service's log, so the player's other events aren't held back; the admin gives it by hand) |
| **Admin grant / compensation** | one account: the admin creates a box, with an optional expiry. All accounts (e.g. after downtime): a campaign of the kind `COMPENSATION`, optionally only for accounts registered before a date |
| **Gem gifts for new grades, guild payouts** | credited directly (no box). They show up in the wallet history |

- `reward_box(id, account_id, source, source_ref, reward JSON, available_from, expires_at,
  claimed_at)`, unique `(account_id, source, source_ref)`. For example, source_ref is `2026-12-14` for
  daily login, `2027` for a birthday, or the campaign id. That unique key makes double claims
  impossible.
- Daily login, birthday and holiday boxes are created **lazily** the first time the player opens
  the reward box (or logs in) on a day they're eligible. There's no batch job over all accounts.
- `GET /me/rewards` lists open boxes; `POST /me/rewards/{boxId}/claim` claims one in one
  transaction.

## 4. News

R7: "system and admins would post news and mobile client would fetch news list and show them in
the recent order."

- `news(id, category NOTICE|EVENT|UPDATE|MAINTENANCE, title JSON, body JSON, image_url,
  pinned, status DRAFT|PUBLISHED, publish_at, expire_at, author_type ADMIN|SYSTEM, created_by,
  created_at)`. `title` and `body` are per language: English and Korean, English if a text is missing (D49).
- Client, without a token: `GET /api/v1/news?lang=` returns the items that are visible now, at most 50, pinned first, then
  `publish_at` descending, without paging (D159). Each instance reads the published items every 60 s and filters by time at each
  request; the ETag is made from each answer. `GET /news/{id}` returns the full body.
- Admin: `POST/PUT /api/v1/admin/player/news` (`administration.md` §4.3). Posts can be scheduled with
  `publish_at`.
- System posts (Phase 5): the plan was an endpoint `POST /internal/news`; it was built as an event instead (below). The lobby
  sends them for the contests; every other post is written by an admin.
- **Built in step 5a (D181)**: a system post is the event `SystemNewsRequested {sourceKey, category, title, body, pinned,
  publishAt?, expireAt?}` (title and body in English and Korean), not an HTTP call: the sender writes it in the transaction of
  the change it tells about, and the outbox delivers it when player-service is back. player-service writes it `PUBLISHED` with
  `author_type` `SYSTEM` and its `source_key`; a second event with the same key changes nothing. An admin edits or hides it like
  any post. The lobby is the first sender (the contests); the aggregate of the event is minus the contest id, apart from the
  accounts and guilds, so a post that can't be shown (refused until it is `DEAD`) holds back only the later posts of its contest.
  A post that comes after its `expireAt` is dropped.
- **Step 5e (D185)**: the event may name `ends`, the keys of earlier posts that end when it arrives (their `expireAt` becomes now,
  also when the event's own post exists already): the cancel of a points event ends the post of its start, `contest-<id>-open`.
  Older events without it end nothing. Deploy player-service before the lobby, or the open post stays until the event's end.

## 5. Admin tooling

Admins change quests, campaigns and news with the admin API: `administration.md` §4.3. The daily login gifts are changed with an SQL
file, because they change rarely. First with the Swagger page or curl, from step 4c with a small web page (D60, D161).

## 6. As built (step 4a, D159, D167)

| Part | How it works |
|---|---|
| Making boxes | `GET /me/rewards` locks the player (a banned one gets 403), then `BoxMaker` makes what is due: today's daily box (if none for this day), the birthday box (this year's or, early in January, last year's), a box per running campaign the player qualifies for. Under the player lock nothing is made twice; the unique key is the second guard |
| Daily gift | `player_login_calendar`: `cycle_day` is the last claimed day of the cycle, the next gift is `cycle_day mod 7 + 1`. Making the day's box counts the login day; the claim moves the cycle. The reward is copied into the box with the VIP bonus (`Reward.withMoreGems`); the box ends at 00:00 of the next game day (`GameDay.start`) |
| Gifts in boxes | `RewardService.checkGift`: gems, exp, equipment and exp boxes, and not empty (`CAMPAIGN_INVALID`, `BOX_INVALID`). Stored with `Reward.toJson`, which leaves out the parts that are 0 |
| Claim | with an `Idempotency-Key` → player lock → own box (else 404) → not claimed → not run out, and for a campaign box its campaign still on → `RewardService.give` with `REWARD` and the box id (the ledger's unique key is the last guard) → the daily cycle moves on → wallet and level in the answer |
| Campaign changes | `POST` needs an Idempotency-Key; `PUT` sends the whole campaign (the `GET` answer can go back as it is); a new end is written into its unclaimed boxes in the same transaction, and a box also stops at the campaign's end as it is now; the kind can't change |
| News | `NewsService` keeps up to 200 published, not run-out items (also scheduled ones) for 60 s and sorts the visible ones at each request; an admin change reads them again at once on that instance |
| Old rows | purge rule `reward-boxes`: 90 days after they were made, only boxes that were claimed or ran out |
| Settings | `reward.birthday-blue` (300) |
| Limits | a gift holds at most 1,000,000 gems of each colour and exp and 1,000 of an item; the days of `daily_login_rule` are checked like gifts when they are read |
| Tests | `RewardBoxApiTest` (17), `NewsApiTest` (6), `BoxMakerTest` (3) |

## 7. As built (step 4b, D160, D168)

| Part | How it works |
|---|---|
| Definitions | `QuestDefs` keeps every quest, also switched-off ones, for 60 s; an admin change reads them again at once on that instance. The lists of a player's rows take each quest by id, and one that an instance hasn't read yet comes from the database. The fixed part never changes, so an old copy has at most an old title, order or switch: an overall quest that was just switched off can show on another instance for up to a minute |
| Daily set | at the first contact of a game day (`GET /me/quests`, a claim, or the first result that ends on this day), under the player lock: `quest.daily-count` + the VIP extra are drawn by weight, without repeats, from the enabled daily quests up to the player's level, read from the database at the draw, and written together. No rows yet = no set yet |
| Progress | `ResultRecordedHandler` → `BattleRewards.give` (skips banned players and lives older than 13 days) → `QuestService.record`, in the same transaction; the inbox keeps a life from counting twice. A life counts for the game day on which it ended, a moment in the future counts for today. A mode filter must equal the life's mode. Progress stops at the goal. A life of a friendly guild match (`friendly`, a challenge) counts for no quest; `REACH_BATTLE_LEVEL` counts no life of a guild mode, where every life starts at level 15, and its mode filter can't name one (`QUEST_INVALID`) (D174) |
| Match quests | step 4e (D171): `PLAY_MATCHES` + 1 for a qualified final life of a match, `WIN_MATCHES` + 1 for a qualified won one (`ranking.md` §11). Their mode filter may only name a match mode (`TAG`, `DOMINATION`, `GUILD_WAR`, `GUILD_CLASH`) or stay empty, else `QUEST_INVALID`. `GUILD_WINS` and `PLAY_GUILD_MATCHES` are still `QUEST_OBJECTIVE_NOT_READY`: Guild War (4g) was built without them, so no result counts for them yet |
| Overall quests | open = enabled, the player's level at least the lowest level, and the predecessor completed. A row is written with the first progress. A chain goes on from the result after the one that completed its predecessor. `REACH_PLAYER_LEVEL` and `LOGIN_DAYS` are set at every read and claim, until nothing changes, so a high level completes several of a chain at once |
| Login days | a read of the quests counts today as a login day, like a read of the boxes (§6) |
| Claim | with an `Idempotency-Key` (a repeat gets the first answer) → player lock → today's daily row or the open overall row → not claimed (`QUEST_CLAIMED`) → completed (`QUEST_NOT_DONE`) → `RewardService.give` with `QUEST` and `<quest id>:<period>`; daily quests with the VIP bonus on gems |
| Admin | `QuestDefService`: the fixed part is checked at `POST` and must come back unchanged with `PUT`; `QUEST_OBJECTIVE_NOT_READY`, `QUEST_MODE_NOT_READY` (the modes of the game data, read at the start), `QUEST_CODE_TAKEN`, `QUEST_INVALID`. A player's quests show each quest's own reward; the VIP bonus is added at the claim |
| Old rows | purge rule `daily-quests`: daily rows after 14 days. With `day-text` the job compares `period_key` as a day in text and deletes only values that begin with a digit, so the overall rows (`-`) stay without a second condition |
| Settings | `quest.daily-count` (5, 0 to 20) |
| Start pool | `seed.sql` and the change file `2026-12-23_quests.sql`: 12 daily quests of 30 blue + 100 exp, 6 of them from level 1; the chains level 10 → 25 → 50, login days 7 → 30 → 100 and kills 100 → 1,000 → 10,000 (200, 500, 1,000 blue) |
| Tests | `QuestApiTest` (15, also parallel reads and claims), `QuestDrawTest` (4), `PlayerQuestTest` (3), and the purge in `PlayerApiTest`. A test that would start in the last 5 minutes of a game day moves the shared clock past midnight first |
