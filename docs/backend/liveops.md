# LiveOps: Quests, Rewards, News

Status: **DESIGN v1.2**. Implements D33–D35, D59, D60, D81 and D82 (requirements R7, R12, R16). Service: `player-service`, module
`liveops`, schema `tanio_player`. Quest progress and reward claims change the wallet, exp and
inventory in **the same transaction**, which is why they live next to the economy (`services.md`).
Numbers marked **(default)** are starting values.

## 1. Game day

The daily reset happens at 00:00 in the **game time zone**, set in config `tanio.game-day.zone`.
The default is `UTC` (D59). Daily quests, daily login and VIP daily bonuses all use the same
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
| `reward` | JSON: `{"blue":30,"exp":100,"items":[{"code":"MINE","qty":1}]}`. Every part is optional |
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
| **Birthday** | needs the player's birth **month and day** (set once on the profile, then locked; the year isn't stored). Claimable from the birthday through 6 days after, once per year. 29 February counts as 28 February in normal years |
| **Holiday** | admin-created campaigns `reward_campaign(name, starts_at, ends_at, reward, min_level, enabled)`, e.g. New Year. Claimable once per account while the campaign is active |
| **Contest** | guild contests can give a box to every player who took part (`guild-battles.md` §6). Created from the `ContestRewardIssued` event |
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
- Client: `GET /api/v1/news?cursor=&limit=20&lang=` returns published, unexpired items, pinned
  first, then `publish_at` descending. Responses are cached for 60 s per instance, with an ETag.
  `GET /news/{id}` returns the full body.
- Admin: `POST/PUT/DELETE /api/v1/admin/news` (admin role, audited). Posts can be scheduled with
  `publish_at`.
- System posts: services create news through `POST /internal/news`, for example a maintenance
  notice when an admin schedules maintenance, or season results from ranking-service.

## 5. Admin tooling

Admins are normal accounts with the `ADMIN` role, granted by an admin script (to be written in
Phase 1; the same script for dev and prod). All admin endpoints are under `/api/v1/admin/**`. They check the role from the JWT,
are allowed only from IPs on the nginx allow-list, and write `admin_audit`.

Two steps (D60):

1. **First**: Swagger UI or curl. In production, Swagger UI is reachable only through an SSH tunnel to the service port.
2. **Phase 4**: a small web admin page, plain HTML + JavaScript without a framework, served by nginx under `/admin/` with the same
   IP allow-list. It has six screens: accounts (search, ban), wallet and items, shop offers, quests and campaigns, news,
   modes and bots. It only calls the admin API, so all checks and the audit stay in the services.
