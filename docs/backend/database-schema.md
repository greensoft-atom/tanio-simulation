# Database Tables (overview)

**The columns are in the SQL files, and only there**, each with a short comment (D98):

| Schema | File | Tables |
|---|---|---|
| `tanio_identity` | [identity-service/db/schema.sql](../../backend/identity-service/db/schema.sql) | 9 |
| `tanio_player` | [player-service/db/schema.sql](../../backend/player-service/db/schema.sql) | 34 |
| `tanio_ranking` | [ranking-service/db/schema.sql](../../backend/ranking-service/db/schema.sql) | 13 |
| `tanio_social` | [lobby-service/db/schema.sql](../../backend/lobby-service/db/schema.sql) | 38 |

This page shows what the SQL files can't show well: all tables at a glance, how they belong together, and rules that are bigger
than one column. After a change of a column there's nothing to do here. A new table gets one line.

## 1. How to read the SQL files

- Every column is `NOT NULL` unless it says `NULL`.
- `COLLATE ascii_bin` is for codes, keys, hashes and IPs. It compares exactly (`abc` ≠ `ABC`). All other text is
  `utf8mb4_0900_ai_ci`, which ignores case and accents (`José` = `JOSE`).
- The comment above a table says how long its rows stay ("Kept"). The purge job deletes older rows (`database.md` §7).
- **Only these types are used**, because Hibernate maps them without any extra annotation (tested, `database-review.md` §4):

| MySQL type | Java type | Used for |
|---|---|---|
| `BIGINT` | `Long` | ids, gems, exp, score, big counters |
| `INT` | `Integer` | levels, percent, small counters. No `TINYINT`/`SMALLINT`: they save 2–3 bytes, but fail Hibernate's check without an annotation |
| `BOOLEAN` | `Boolean` | yes/no (MySQL stores `TINYINT(1)`) |
| `VARCHAR(n)`, `CODE(n)` | `String`, or an enum with `@Enumerated(STRING)` | text, codes. No MySQL `ENUM`: a new value would need an `ALTER` |
| `DATETIME(3)` | `Instant` | a moment, always UTC |
| `DATE` | `LocalDate` | a game day |
| `BINARY(16)` | `UUID` | ids made outside MySQL (events, lives, matches) |
| `JSON` | `String` + `@Column(columnDefinition = "json")` | rewards, texts per language, settings. The only type that needs an annotation |

- **Modes**: `FFA`, `TEAMS2`, `TEAMS4`, `TAG`, `MAZE`, `DOMINATION`, `GUILD_WAR`, `GUILD_CLASH`.
- **Period keys** (`VARCHAR(10)`): `2026-12-15` (day), `2026-W51` (ISO week), `S3` (season), `all`, `-` (no period).

## 2. Common tables

The same table in several schemas. The library `tanio-common` works with them, so the columns must be identical everywhere.

| Table | What it is | identity | player | ranking | social |
|---|---|---|---|---|---|
| `outbox` | events to other services, one row per receiver | ✔ | ✔ | ✔ | ✔ |
| `processed_event` | the inbox: events that are already handled | | ✔ | ✔ | ✔ |
| `idempotent_request` | the answers to requests with an `Idempotency-Key`, for a repeat | | ✔ | | ✔ |
| `admin_audit` | every admin action | ✔ | ✔ | ✔ | ✔ |
| `setting` | switches and numbers that an admin changes while the server runs | ✔ | ✔ | ✔ | ✔ |
| `job_lock` | only one of two instances runs a job | ✔ | ✔ | ✔ | ✔ |
| `schema_change` | the change files that were applied (`database.md` §3) | ✔ | ✔ | ✔ | ✔ |

**The rows of `setting`.** The start values are in `seed.sql`. If the code asks for a row that is missing, the service doesn't start.

| Schema | Settings |
|---|---|
| identity | `client.min-version` ("1.0.0"), `maintenance` (0 or 1). The game data version comes from the files of `tanio-game` (D112) |
| player | `convert.red-to-blue` (10), `pickup.blue-per-gem` (5), `pickup.daily-cap-blue` (300), `bonus.cap-pct` (25), `cannon.levels-per-star` (16), `exp-box.daily-limit` (0 = no limit), `vip.points-per-red` (10), `payment.enabled` (1), `nickname.change-days` (30), `battle.score-per-exp` (16), `battle.exp-per-minute` (5), `battle.exp-cap` (600) (player exp per life, `ranking.md` §7), `battle.win-bonus-exp` (100), `battle.missing-alert` (10), `reward.birthday-blue` (300), `quest.daily-count` (5) |
| ranking | `season.first-day` (a text like `"2026-12-21"`, a Monday): the first day of season 1. **Set it before the launch and never change it later** (`ranking.md` §5.2); the lobby has the same row (D182) |
| social | `mode.<MODE>.enabled` (one row per mode, 0/1), `bots.enabled` (0/1), `bots.fill-to` (8), `guild-war.open-hours`, `guild-war.rated-per-pair` (3), `guild-war.paid-matches` (10), `guild.create-blue` (500), `guild.create-level` (10), `guild.exp-per-kill` (1), `guild.exp-per-win` (10), `guild.treasury-blue-per-member` (20), `guild.treasury-blue-per-kill` (1), `guild.treasury-min-members` (2), `guild.treasury-daily-cap` (1,000), `guild.treasury-member-hours` (24), `guild.payout-daily-cap` (1,000), `season.first-day` (ranking's value, D182), `contest.enabled` (0/1, 0 at the start), `contest.close-after-minutes`, `contest.season-min-wars` (D184), `contest.room-reserve-minutes` (10, 0 = no room reserve, D188) |

## 3. `tanio_identity` (identity-service)

```
account 1 ─── n auth_session      one row per logged-in device
        1 ─── n login_history
        1 ─── n ban
+ outbox · admin_audit · setting · job_lock · schema_change
```

| Table | What it is |
|---|---|
| `account` | one login: username, password hash, role, ban status |
| `auth_session` | one logged-in device with the hash of its refresh token |
| `login_history` | every login attempt |
| `ban` | every ban, with reason, end and who lifted it |

## 4. `tanio_player` (player-service)

```
player 1 ─┬─ n player_feature · player_tank_class · player_daily        progression
          ├─ 2 wallet ─── n wallet_tx                                  wallet
          ├─ n inventory · inventory_tx · purchase,  1 loadout         shop
          ├─ n payment_order ─ n payment_event                         payment
          └─ n player_quest · reward_box,  1 player_login_calendar      liveops
rules:   player_level_rule · feature_rule · vip_rule · item_def ─ n shop_offer · payment_product · blocked_word
         quest_def · daily_login_rule · reward_campaign · news
+ guild_card · outbox · processed_event · idempotent_request · admin_audit · setting · job_lock · schema_change
```

### 4.1 Profile and progression

| Table | What it is |
|---|---|
| `player` | the main row: name, level, exp, VIP. **Every transaction that changes something of a player locks this row first** (`database.md` §5) |
| `player_daily` | counters of one player and one game day, for the daily limits |
| `player_feature` | the 8 cannon features of a player with their levels |
| `player_tank_class` | the classes a player chose or bought |
| `player_level_rule` · `feature_rule` | rules: 100 player levels, 8 × 10 feature levels |
| `blocked_word` | words that a nickname must not contain (D108). Changed with SQL |
| `guild_card` | copy of name, tag and level of the guilds, filled by `GuildChanged` (the profile card, D173) |

**Not stored, because it's always calculated** (D78). So a change of a rule table is right for old and new players at once:

| Value | Calculated as |
|---|---|
| grade | `player_level_rule.grade` of the current level |
| free feature points | sum of `player_level_rule.feature_points` for levels 1 to now − sum of `player_feature.level`. Below 0 counts as 0 |
| free class choices | sum of `player_level_rule.class_choices` for levels 1 to now − rows in `player_tank_class` with the source `CHOICE`. Below 0 counts as 0 |
| cannon level | sum of `player_feature.level` (0–80) |

The rule tables are in the cache of the service, so this reads only the few rows of this player. Upgrade and class choice
check it after the player row is locked.

### 4.2 Wallet, shop, inventory

| Table | What it is |
|---|---|
| `wallet` | the balance of blue and red gems, two rows per player |
| `wallet_tx` | the ledger: one row per change of a balance |
| `item_def` | everything the shop can sell or a reward can contain |
| `shop_offer` | what is on sale: item, quantity, prices, time window, limits |
| `purchase` | what a player bought, for which price |
| `inventory` | what a player owns |
| `inventory_tx` | what battles took out of the inventory: one row per life and item, with the missing ones (D143) |
| `loadout` | what a player wears and takes into battle |
| `vip_rule` | rules: VIP levels 0–5 |

**`wallet_tx.reason` and `ref_id`.** The unique key (player, reason, ref_id, currency) is the last safety net: **the same fact can't
be booked twice**, even if every other check fails.

| reason | ref_id | | reason | ref_id |
|---|---|---|---|---|
| `PAYMENT`, `PAYMENT_REVERSAL` | order id | | `QUEST` | `<quest id>:<period>` |
| `PURCHASE` | purchase id | | `REWARD` | reward box id |
| `CONVERT` | the Idempotency-Key | | `LEVEL_REWARD` | the level |
| `FEATURE_UPGRADE` | `<feature>:<level>` | | `GUILD_PAYOUT` | payout id |
| `MATCH_PICKUP` | life id | | `GUILD_CREATE` | guild id |
| `ADMIN` | id in `admin_audit` | | | |

**`inventory_tx.reason` and `ref_id`**: only `BATTLE_USE` with the life id. The unique key (player, reason, ref_id, item) keeps a life
from taking twice, also after the event inbox forgot it. Shop purchases are in `purchase`, admin changes in `admin_audit`.

### 4.3 Payment

| Table | What it is |
|---|---|
| `payment_product` | the 6 gem packs with their prices |
| `payment_order` | one order for real money and its status |
| `payment_event` | every message from the payment API as received. The proof in a dispute |

### 4.4 Quests, rewards, news

| Table | What it is |
|---|---|
| `quest_def` · `player_quest` | the quests, and the progress of a player |
| `daily_login_rule` · `player_login_calendar` | the gifts of the 7 login days, and how far a player is |
| `reward_campaign` | a reward for many players, for example on a holiday |
| `reward_box` | a gift that waits for one player |
| `news` | posts of admins and of the system |

## 5. `tanio_ranking` (ranking-service)

```
life_result  n ─── 0..1 match_result 1 ─── n match_participant
player_stats · leaderboard_entry        calculated from the results
player_card · guild_card                copies of names, filled by events
+ outbox · processed_event · admin_audit · setting · job_lock · schema_change
```

| Table | What it is |
|---|---|
| `life_result` | one life of one player. The biggest table |
| `match_result` · `match_participant` | one match with its players (Tag, Domination, Guild War, Guild Clash) |
| `player_stats` | sums per player and mode |
| `leaderboard_entry` | the boards per day, week, season and all-time |
| `player_card` · `guild_card` | copies of the visible profile (with the guild) and of name, tag and level of the guilds, filled by events (the tags on the boards, D173) |

## 6. `tanio_social` (lobby-service)

```
player_card ─── n friendship · friend_request · block · presence_session
guild 1 ─┬─ n guild_member · guild_join_request · guild_invite
         ├─ 1 guild_stats,  n guild_points · guild_daily
         └─ n guild_treasury_tx · guild_payout
guild_payout_daily (per player and game day)
guild_challenge ─ 0..1 guild_match 1 ─┬─ 2..4 guild_match_side
                                      └─ n guild_match_player
contest 1 ─── n contest_entry · contest_roster · contest_bracket · contest_member_score · contest_prize
rules:  chat_phrase · emoticon · guild_command · guild_level_rule
+ guild_cooldown · ccu_history · outbox · processed_event · idempotent_request · admin_audit · setting · job_lock · schema_change
```

### 6.1 Players, friends, presence

| Table | What it is |
|---|---|
| `player_card` | copy of the visible profile, plus the time when the player was last seen and the count of its guild joins and leaves (`guild_version`, D173) |
| `friendship` · `friend_request` · `block` | friends (two rows per friendship), open requests, blocked players |
| `presence_session` | one online period of a player |
| `ccu_history` | players online per node and minute |
| `chat_phrase` · `emoticon` · `guild_command` | the fixed texts and pictures of the chat |

### 6.2 Guild

| Table | What it is |
|---|---|
| `guild` | the main row. **Every transaction that changes something of a guild locks this row first** |
| `guild_member` | who is in which guild, with the role |
| `guild_join_request` · `guild_invite` | open requests and invites |
| `guild_cooldown` | who has to wait before joining another guild |
| `guild_level_rule` | rules: 20 guild levels |
| `guild_stats` · `guild_points` · `guild_daily` | all-time sums, points per week and season, counters per day |
| `guild_treasury_tx` · `guild_payout` | the ledger of the treasury, and gems given to members (13 months; corrections of admins for ever) |
| `guild_payout_daily` | blue gems a player got from guild payouts on a game day, from all guilds: the daily limit (35 days) |

### 6.3 Guild matches and contests

| Table | What it is |
|---|---|
| `guild_challenge` | one guild challenges another one |
| `guild_match` · `guild_match_side` · `guild_match_player` | one match with its guilds and players |
| `contest` · `contest_entry` · `contest_roster` | a season, points contest or tournament, its guilds and their players; `contest.status` `CLOSING` between the places and the last prize paid, `published_at` from when players see it (D184) |
| `contest_bracket` · `contest_member_score` · `contest_prize` | the tournament tree with the `status` of each slot, points per member, one prize row per placed guild with `paid_at` |

## 7. Seed data (`seed.sql`)

| Table | Rows | Source |
|---|---|---|
| `player_level_rule` | 100 | `progression.md` §3.1, §3.2 |
| `feature_rule` | 80 | `progression.md` §3.3, §4.1 |
| `vip_rule` | 6 | `economy-and-shop.md` §7 |
| `item_def` + `shop_offer` | 143 + 140 | start catalog, `economy-and-shop.md` §4. The free cannon shape, avatar and skin have no offer |
| `payment_product` | 6 | `economy-and-shop.md` §3 |
| `quest_def` | 21 | `liveops.md` §7 (step 4b): 12 daily quests and 3 overall chains of 3 |
| `daily_login_rule` | 7 | `liveops.md` §3 |
| `guild_level_rule` | 20 | `guild.md` §1–3. Exp to the next level: 1,000 × level |
| `chat_phrase`, `emoticon` · `guild_command` | 20, 12 · 10 | `lobby.md` §9 (step 3b) · the battle commands (step 4f, `guild.md` §9) |
| `setting` | 47 (identity 2, player 16, ranking 1, social 28) | §2 |
