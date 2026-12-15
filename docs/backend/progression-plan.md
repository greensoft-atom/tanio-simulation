# Progression Plan: Why These Numbers

Status: **CONFIRMED by the owner** (R16, D78–D82). This file explains the reasons and shows how fast players get there. The rules
are in `progression.md` §3–4 and `economy-and-shop.md`, all flows in `progression-diagrams.md`. The results come from
`economy-model.js`, which anyone can change and run again.

## 1. What was wrong before

A regular free player plays 1 hour per day and puts 65 % of the free gems into the cannon:

| | Before | Now |
|---|---|---|
| Level 100 | day 85 | day 143 |
| All 80 feature upgrades paid | day 538 | day 143 |
| Free blue gems per day | 273 | 513, plus grade gifts (73 on average) |
| Price of all features | 95,400 blue | 44,000 blue |
| Feature cost until level 100, in % of the free gems | 411 % | 53 % |
| Highest feature bonus at player level 46 | +20 % | +10 % |

Three causes:

1. **Prices grew faster than the income.** The time for 10 levels grows evenly, but the prices grew by the square.
2. **The arena couldn't give 300 gems per day.** A room has 12 gems that come back after 10–20 s, shared by up to 18 players. That's
   about 1 gem per minute and player (estimate), so about 60 per hour. The limit of 300 was never reachable in a normal day.
3. **99 level-ups, but 80 upgrades.** 19 points had no use, and the grades 11–20 neither.

## 2. The five changes

| # | What | Before | Now | Decision |
|---|---|---|---|---|
| 1 | Level-up | always a point | four give a point, the fifth gives a new grade and a gem gift | D78 |
| 2 | Feature levels open | level n at grade n, all at player level 46 | level n at grade 2n − 1, one more every 10 player levels | D79 |
| 3 | Feature price | 100 to 2,850 blue | level n costs n × 100 blue or n × 10 red | D80 |
| 4 | Exp per level | +40 each level, quests give no exp | +80 each level, every daily quest gives 100 exp | D81 |
| 5 | Gem in the arena | 1 blue | 5 blue, still at most 300 per day | D82 |

Changes 2 to 5 belong together: they bring levels and gems to the same speed. If one of them is changed later, run the model
again.

## 3. Time plan per player type

Player level, then upgrades paid / allowed. 65 % of the free gems go into features.

| Day | 20 min per day | 1 hour per day | 3 hours per day |
|---|---|---|---|
| 1 | Lv 5 · 1/4 | Lv 8 · 3/6 | Lv 15 · 5/12 |
| 7 | Lv 12 · 9/9 | Lv 22 · 17/17 | Lv 41 · 21/32 |
| 30 | Lv 26 · 20/20 | Lv 46 · 36/36 | Lv 84 · 45/67 |
| 90 | Lv 45 · 36/36 | Lv 79 · 63/63 | Lv 100 · 74/80 |
| 180 | Lv 63 · 50/50 | Lv 100 · 80/80 | Lv 100 · 80/80 |
| Level 100 / all features | day 443 / 443 | day 143 / 143 | day 42 / 106 |

Day on which a player reaches the levels with a tank class choice:

| Player level | 15 | 30 | 45 | 60 | 75 | 90 |
|---|---|---|---|---|---|---|
| 20 min per day | 10 | 40 | 89 | 159 | 249 | 358 |
| 1 hour per day | 4 | 13 | 29 | 51 | 80 | 116 |
| 3 hours per day | 1 | 4 | 9 | 16 | 24 | 34 |

- The regular player is at most 3 upgrades behind, and only in the first 9 days.
- Only the heavy player runs out of gems. That's the player who may want to buy some.
- A buyer who wants everything at once: about 87,000 blue for exp boxes + 44,000 for features, about 131 USD (before: 139 USD).
- After about 200 days a regular player owns everything that costs blue gems (features, classes, looks). So every season needs
  2 or 3 new looks, and equipment is the use that never ends.

Assumptions, to be checked in the public test: 30, 40 and 50 exp per minute; 3, 4 and 5 daily quests done; 1 arena gem per minute;
login every day; no VIP.

## 4. What a bonus means in a duel

Simulation: 200,000 duels per row. Both tanks are a Double Gun at battle level 30 with 10 points each in health, damage and reload.
They stand still and shoot, and each one hits with 15–65 % of its shots (random per duel). The bonus counts for health, damage and
reload.

| Bonus against an equal player without upgrades | 0 | +4 % | +10 % | +20 % | +25 % (limit) |
|---|---|---|---|---|---|
| Wins | 50 % | 57 % | 68 % | 81 % | 85 % |

## 5. What to change when the test shows a problem

Every number is a row in a table of `tanio_player` and works after at most 60 s, without a restart.

| Problem in the public test | Change first |
|---|---|
| New players leave because strong players beat them | `feature_rule.bonus_pct` to 1 % per level (highest feature bonus +10 %), or lower `bonus.cap-pct` |
| Players have levels, but no gems | `pickup.blue-per-gem`, the quest rewards, or `feature_rule.price_blue` |
| Players have more gems than they can use | new looks in the shop first. Don't raise prices: players who already paid feel cheated |
| Levels come too slowly or too fast | `player_level_rule.exp_to_next`. Nobody loses a level, because the exp is counted inside the level |
| Players buy their way to the top | `exp-box.daily-limit` |
| Players reach 300 arena gems and stop playing | `pickup.daily-cap-blue` |
