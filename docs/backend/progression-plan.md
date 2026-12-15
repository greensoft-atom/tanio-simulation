# Progression Plan: Level, Grade, Cannon, Gems

Status: **PROPOSED, waits for the owner** (Q27, Q30–Q33 in `open-questions.md`). Requirements R7, R14, R15. Until the owner
confirms, the numbers in `progression.md` and `economy-and-shop.md` stay valid. All results below come from
`economy-model.js`, which anyone can change and run again.

## 1. The problem with the numbers of today

A regular free player plays 1 hour per day and puts 65 % of the free gems into the cannon:

| | Numbers of today | Proposed plan |
|---|---|---|
| Level 100 | day 85 | day 143 |
| All 80 feature upgrades paid | day 538 | day 143 |
| Free blue gems per day | 273 | 513, plus grade gifts (73 on average) |
| Price of all features | 95,400 blue | 44,000 blue |
| Feature cost until level 100, in % of the free gems | 411 % | 53 % |
| Highest feature bonus at player level 46 | +20 % | +10 % |

Three causes:

1. **Prices grow faster than the income.** The time for 10 levels grows evenly, but the prices grow by the square.
2. **The arena can't give 300 gems per day.** A room has 12 gems that come back after 10–20 s, shared by up to 18 players. That's
   about 1 gem per minute and player (estimate), so about 60 per hour. The limit of 300 was never reachable in a normal day.
3. **99 level-ups, but 80 upgrades.** 19 points have no use, and the grades 11–20 neither.

## 2. The rule: rounds of 10 levels

| In each round of 10 player levels | Amount |
|---|---|
| Feature points | 8 (one for each of the 8 features) |
| New grades, each with a gem gift of 50 × grade blue | 2 (only 1 in the first round, because level 1 is the start) |
| Feature levels that open | 1 |

```mermaid
flowchart LR
  U[Player level-up] --> Q{"Level 6, 11, 16, 21 …?"}
  Q -- yes --> G["New grade + gem gift<br/>50 × grade blue (19 gifts, 10,450 in total)"]
  Q -- no --> P["+1 feature point<br/>(80 in total)"]
  G --> O["Every 2nd grade opens the next feature level"]
  P --> C["At 15, 30, 45, 60, 75, 90:<br/>also 1 class choice"]
```

80 points + 19 gifts = 99 level-ups, and 8 features × 10 levels = 80 upgrades. Nothing is left over. After each round the points
are exactly enough to bring all eight features to the open level.

| Round | Player levels | Feature level that opens | At grade | Price per upgrade, blue (or red) | Highest feature bonus | Cannon stars possible at the end |
|---|---|---|---|---|---|---|
| 1 | 1–10 | 1 | 1 | 100 (10) | +2 % | 0 |
| 2 | 11–20 | 2 | 3 | 200 (20) | +4 % | 1 |
| 3 | 21–30 | 3 | 5 | 300 (30) | +6 % | 1 |
| 4 | 31–40 | 4 | 7 | 400 (40) | +8 % | 2 |
| 5 | 41–50 | 5 | 9 | 500 (50) | +10 % | 2 |
| 6 | 51–60 | 6 | 11 | 600 (60) | +12 % | 3 |
| 7 | 61–70 | 7 | 13 | 700 (70) | +14 % | 3 |
| 8 | 71–80 | 8 | 15 | 800 (80) | +16 % | 4 |
| 9 | 81–90 | 9 | 17 | 900 (90) | +18 % | 4 |
| 10 | 91–100 | 10 | 19 | 1,000 (100) | +20 % | 5 |

- **Feature price**: level n costs n × 100 blue or n × 10 red. One feature 5,500, all eight 44,000 blue.
- **Player level curve**: `exp_to_next = 100 + 80 × (level − 1)`, so level 100 needs 397,980 exp (today 203,940).
- **Fairness**: the player level now shows the highest possible strength. Two players with 10 levels between them differ by
  2 % at most, plus VIP. Today, a player can reach +20 % at level 46.
- Exp per life stays. New: each daily quest gives **30 blue + 100 exp** (5 quests: 150 blue, 500 exp).
- **Arena gems**: 1 gem = **5 blue**; the limit of 300 blue per day stays.
- **Daily login**, 7 days: 100, 50, 50, 100, 50, 100, 200 = 650 blue. The 100 on day 1 pay the first upgrade.

## 3. One upgrade

```mermaid
flowchart LR
  S[Choose a feature] --> A{Free point?}
  A -- no --> A1[next level-up]
  A -- yes --> B{Feature level open?}
  B -- no --> B1["opens with the next round"]
  B -- yes --> C{Enough gems?}
  C -- no --> C1[quests, play or shop]
  C -- yes --> D["One transaction: pay, ledger row,<br/>feature level +1, bonus +2 %"]
```

## 4. Time plan per player type

Player level, then upgrades paid / allowed. 65 % of the free gems go into features.

| Day | 20 min per day | 1 hour per day | 3 hours per day |
|---|---|---|---|
| 1 | Lv 5 · 1/4 | Lv 8 · 3/6 | Lv 15 · 5/12 |
| 7 | Lv 12 · 9/9 | Lv 22 · 17/17 | Lv 41 · 21/32 |
| 30 | Lv 26 · 20/20 | Lv 46 · 36/36 | Lv 84 · 45/67 |
| 90 | Lv 45 · 36/36 | Lv 79 · 63/63 | Lv 100 · 74/80 |
| 180 | Lv 63 · 50/50 | Lv 100 · 80/80 | Lv 100 · 80/80 |
| Level 100 / all features | day 443 / 443 | day 143 / 143 | day 42 / 106 |

- The regular player is at most 3 upgrades behind, and only in the first 9 days.
- Only the heavy player runs out of gems. That's the player who may want to buy some.
- A buyer who wants everything at once: about 87,000 blue for exp boxes + 44,000 for features, about 131 USD (today 139 USD).
- After about 200 days a regular player owns everything that costs blue gems (features, classes, looks). So every season needs
  2 or 3 new looks, and equipment is the use that never ends.

Assumptions, to be checked in the public test: 30, 40 and 50 exp per minute; 3, 4 and 5 daily quests done; 1 arena gem per minute;
login every day; no VIP.

## 5. What a bonus means in a duel

Simulation: 200,000 duels per row. Both tanks are a Double Gun at battle level 30 with 10 points each in health, damage and reload.
They stand still and shoot, and each one hits with 15–65 % of its shots (random per duel). The bonus counts for health, damage and
reload.

| Bonus against an equal player without upgrades | 0 | +4 % | +10 % | +20 % | +25 % (limit) |
|---|---|---|---|---|---|
| Wins | 50 % | 57 % | 68 % | 81 % | 85 % |

If new players leave because of it, set `feature_rule.bonus_pct` to 1 % per level: then the highest feature bonus is +10 %.

## 6. What changes in the database after the confirmation

| Table | Change |
|---|---|
| `player_level_rule` | new columns `grade`, `feature_points` (0 or 1), `class_choices` (0 or 1; level 1 has 1 = the start gift). New values for `exp_to_next` and `reward` |
| `feature_rule` | no new column; new values: `required_grade` = 2n − 1, `price_blue` = 100n, `price_red` = 10n |
| `player` | `feature_points` and `class_choices` are dropped, because they're calculated: sum over the reached levels minus the used ones |
| `setting` (player) | new: `pickup.blue-per-gem` (5) |
| `quest_def`, `daily_login_rule` | the rewards of §2 |

Why calculated instead of stored: after a change of the rule table, the numbers are right for old and new players at once. If a
change leaves a player with fewer points than used, the free points are 0 and nothing is taken away.
