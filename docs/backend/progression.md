# Progression: Levels, Grades, Cannon Features, Tank Classes

Status: **v2.2** (2026-12-25, R43), built: the battle progression (§2, game-server), the player level (§3), cannon features
(§4.1), the bonus in battle (§4.2), class unlocks (§4.3), cannon stars (§4.4) and Level Up (§5, step 3d).
Implements D19, D28, D44, D53, D54 and D74–D82 (requirements R3, R7, R12, R15, R16).

- All flows as diagrams: `progression-diagrams.md`. Why these numbers, and how fast players get there: `progression-plan.md`.
- Full class analysis with all stats and barrels: `tank-classes.md`.
- Sources: the client scripts `UpgradeManager.cs`, `StatsManager.cs`, `UpgradeStats.cs`, `GameController.cs`, `BaseUpgrade.cs`,
  the tank-class assets `Resources/base upgrades/**`, the buffs in `MainScene.unity`, and
  `docs/mobile-client/guides/diep_web.md`.

Numbers marked **(default)** are starting values. Every number lives in data: the battle rules in
`gamedata` JSON (in `tanio-game`, `game-data.md`), the persistent rules in `tanio_player` seed tables. They can be tuned
without code changes.

## 1. Two layers

| | **Battle progression** (inside one life, in a room) | **Player progression** (persistent, the account) |
|---|---|---|
| Owner | game-server (memory, D3) | player-service (`tanio_player`) |
| Exp source | destroying shapes, damaging and killing tanks | match/life results, exp boxes, quests, rewards |
| Level | battle level 1–70; resets on death | player level 1–100 (default), never lost |
| Per level-up | 1 skill point → one of the 8 stats, for this life | 1 **feature point** → raise one cannon feature permanently |
| Every 5th level-up | | a **new grade** with a gem gift, instead of the point |
| Every 10 levels | | the next **feature level** opens for all 8 cannon features |
| Every 15 levels | choose the next **tank class** (battle levels 15, 30, 45) | choose a **tank class to unlock** for good (player levels 15, 30, 45, …) |
| Other | buff choice at battle level 60 | VIP bonus (`economy-and-shop.md` §7) |

The two layers meet when a match starts. The **battle profile** in the join ticket carries the
persistent feature levels, unlocked tank classes, VIP bonus and equipped items. The game-server
applies them on top of the battle rules.

## 2. Battle progression (from the client, kept as is)

### 2.1 Battle exp curve (`GameController.ExpPerLevel`)

The total exp needed is fixed at the end of each band, and the exp per level grows linearly inside
a band:

| Reach battle level | 10 | 20 | 30 | 40 | 50 | 60 | 70 (max) |
|---|---|---|---|---|---|---|---|
| Total exp | 250 | 1,500 | 5,000 | 10,000 | 20,000 | 35,000 | 60,000 |

Examples: level 2 needs 6 exp in total, level 5 needs 56, level 15 needs 591, level 45 needs 12,727. The first level-up
of each band is cheap again (level 9 → 10 costs 50 exp, 10 → 11 only 23). The full table for levels 1–70 is in
`docs/mobile-client/extracted/game-data.json`; how it feels in play: `client-code-flows.md` §5.
Exp sources (server rules): Cube 10, Pyramid 25, IcoSphere 150. A tank kill gives 25 % of (the victim's exp + 10), a bot
half of it (`battle.json` part `exp`, `game-data.md` §3.3; the rule of the old client, `client-protocol.md`). The `Level Up`
equipment adds levels directly (§5, `economy-and-shop.md` §4).

After a death the new life starts at level `max(1, floor((level − 1) / 2))`, for example 10 → 4, 30 → 14, 31 → 15, 70 → 34.
The player gets the exp and the skill points of that level and starts as Simple (`client-code-flows.md` §4).

### 2.2 Skill points and the 8 stats (`UpgradeType`)

- Points: level 2 gives **2**, levels 3–50 give **1 each**, levels 51–70 give 1 on **even**
  levels. That's **60 points** in total.
- Each stat takes at most **10** points.

Reload is in volleys per second (higher is faster). Health Regen is percent of max health per second.

| # | Stat | Simple tank: base | Per point |
|---|---|---|---|
| 0 | Max Health | 60 | +20 |
| 1 | Health Regen | 3 | +0.5 |
| 2 | Body Damage | 5 | +3 |
| 3 | Bullet Speed | 9 | +1 |
| 4 | Bullet Damage | 7 | +3 |
| 5 | Reload | 1.5 | 0.2 |
| 6 | Movement Speed | 25 | +1 |
| 7 | Penetration | 1 | +0.5 |

Each level-up also adds +10 max health: Simple has 60 at level 1 and 60 + 10 × (level − 1) later. The tank scale grows from 0.5 at level 1 to 1.0 at level 47
(+0.011 per level), so the tank doubles in size.

### 2.3 Tank class tree (31 classes, `BaseUpgrade` assets)

At battle levels **15, 30 and 45** the player picks one child class of the current class.
The server checks the choice (D5) and also requires the class to be **unlocked** on the account
(§4.3). Choosing a class resets the stats to the new class's base and re-applies the skill
points already spent.

```
Simple (tier 0, start)
├─ Double Gun ─────┬─ Triple Gun ────┬─ Hexa Threat · Penta Gun · Septa
│                  └─ Attacker ──────┴─ Defender · Terminator
├─ Guard ──────────┬─ Double Guard ──── Ultra Guard · Hexa Guard*
│                  ├─ Quad Guard ────── Octo Guard
│                  └─ Triple Guard ──── BigDefender · Panta Guard
├─ Machine ────────┬─ Dual Terror ───── Quadra Terror
│                  ├─ Big Gun ───────── Double Smash
│                  └─ Triplet ───────── Back Track · Tortoise
└─ Sniper ─────────┬─ Hard Scope ────── Elite Sniper
                   └─ Soultaker (drones) ── Berserker (drones)
tier 1 (lvl 15): 4 · tier 2 (lvl 30): 10 · tier 3 (lvl 45): 16
```

\* In the client asset, Hexa Guard's `parent` is `"s"` (a data bug), which makes it unreachable. Its
folder places it under Double Guard, and the gamedata file fixes it to that parent.

Base stats, per-point stats and barrels of all 31 classes are in `tank-classes.md` (data:
`docs/mobile-client/extracted/tank-classes.json`, the source for `gamedata/classes.json`). Examples:

| Class | HP | Bullet dmg | Reload | Speed | Pen. | Special |
|---|---|---|---|---|---|---|
| Simple | 60 | 7 | 1.5 | 25 | 1 | |
| Machine | 50 | 3 | 1.9 | 24 | 1 | fast fire |
| Big Gun | 90 | 15 | 1.2 | 21 | 2 | shootForce 4.5 (knockback) |
| Double Smash | 100 | 30 | 1.2 | 20 | 3 | shootForce 6 |
| Elite Sniper | 60 | 25 | 1.0 | 18 | 6 | FOV 70 |
| Soultaker / Berserker | 90 / 100 | 4 / 5 | 0.4 | 20 / 18 | 4 / 5 | drone-generating (`CannonType.MOB_GENERATING_CANNONS`) |

### 2.4 Buffs (battle level 60, one per life)

| Buff | Effect (multipliers on stats) |
|---|---|
| Frenzy | body dmg +40 %, bullet dmg +40 %, bullet speed +10 %, penetration +10 % |
| Agility | move speed +40 % (top speed only about +20–25 %, D88), reload +30 %, bullet speed +10 % |
| Protection | max HP +40 %, regen +20 %, penetration +20 % |
| Medication | regen +40 %, max HP +20 %, penetration +20 % |

## 3. Player level and grade (persistent)

### 3.1 Player exp and the level curve

- **Sources**: life and match results (`ResultRecorded`), daily quests (100 exp each, D81), exp boxes (shop), reward boxes.
- Player exp per life **(default)** = `floor(earned / 16) + 5 × active minutes`, capped at 600 per life (D117). `earned` is
  the battle exp gained in this life, without the exp that a respawn keeps; kills pay through it (25 % of the victim's exp, bots
  half of it), so there's no fixed amount per kill that could be farmed; idle minutes don't count. All three numbers are settings
  (`ranking.md` §7). Match modes add a win bonus of +100.
  VIP doesn't change exp, only gem rewards (`economy-and-shop.md` §7).
- **Level curve (default, D81)**: `exp_to_next = 100 + 80 × (level − 1)`. Every level needs 80 exp more than the one before.

| Player level | 2 | 5 | 10 | 15 | 20 | 30 | 45 | 60 | 80 | 100 |
|---|---|---|---|---|---|---|---|---|---|---|
| Total exp | 100 | 880 | 3,780 | 8,680 | 15,580 | 35,380 | 80,080 | 142,780 | 254,380 | 397,980 |

- The highest level is 100. From there on, exp counts only for `total_exp` (the level board).
- An optional `extra_condition` JSON (e.g. `{"matchesPlayed": 20}`) supports "required conditions" for a level (D19). It's always empty
  today; the service refuses the table if a row has one, because no condition is coded yet.
- One gift of exp can raise several levels at once (`LevelTable.advance`). At level 100 the exp inside the level is 0.

### 3.2 What a player level-up gives (D78)

| New player level | Gives |
|---|---|
| 6, 11, 16, 21, … 96 (every fifth level-up, 19 times) | **grade +1** and a **gem gift** of 50 × the new grade in blue: 100, 150, … 1,000. Together 10,450 blue |
| all others (80 times) | **1 feature point** |
| 15, 30, 45, 60, 75, 90 | also 1 tank class choice (§4.3) |

- **Grade** = `1 + floor((level − 1) / 5)`: levels 1–5 are grade 1, 6–10 grade 2, …, 96–100 grade 20.
- 80 points + 19 gifts = 99 level-ups. The 8 features × 10 levels need exactly 80 points, so no point is left over.
- All of this is one row per level in `player_level_rule(level, grade, exp_to_next, feature_points, class_choices, reward)`.
- The gift is credited at once (ledger reason `LEVEL_REWARD`). In the code: `LevelService.addExp`.
  There's no level-up event: a new level raises `profile_version`, and `ProfileChanged` (with the level) goes to ranking and
  the lobby.

### 3.3 Rounds of 10 levels

Every 10 player levels are one round: **8 feature points** (one per feature), **2 new grades** with gifts, and **the next
feature level**. With the points of a round, all eight features can be brought to the open level.

| Round | Player levels | New grades | Feature level that opens | Price per upgrade, blue (or red) | Highest feature bonus | Cannon stars possible at the end |
|---|---|---|---|---|---|---|
| 1 | 1–10 | 2 (grade 1 is the start) | 1 | 100 (10) | +2 % | 0 |
| 2 | 11–20 | 3, 4 | 2 | 200 (20) | +4 % | 1 |
| 3 | 21–30 | 5, 6 | 3 | 300 (30) | +6 % | 1 |
| 4 | 31–40 | 7, 8 | 4 | 400 (40) | +8 % | 2 |
| 5 | 41–50 | 9, 10 | 5 | 500 (50) | +10 % | 2 |
| 6 | 51–60 | 11, 12 | 6 | 600 (60) | +12 % | 3 |
| 7 | 61–70 | 13, 14 | 7 | 700 (70) | +14 % | 3 |
| 8 | 71–80 | 15, 16 | 8 | 800 (80) | +16 % | 4 |
| 9 | 81–90 | 17, 18 | 9 | 900 (90) | +18 % | 4 |
| 10 | 91–100 | 19, 20 | 10 | 1,000 (100) | +20 % | 5 |

So the player level shows the highest possible strength: two players with 10 levels between them differ by one feature level, 2 %
per stat, plus VIP.

## 4. Cannon features (persistent upgrades)

### 4.1 Model

"Cannon features" are the same 8 stats as in §2.2, upgraded **permanently** on the profile page.
The original client already had this: 4 gem-bought tiers per stat
(`UpgradeStats`, prices 100/225/400/600). We extend it.

| Rule | Value **(default)** |
|---|---|
| Feature level per stat | 0–10 |
| Feature points | 80 in total, from the player level-ups (§3.2) |
| Feature level n opens at | **player grade 2n − 1** = player level 10n − 9: 1, 11, 21, … 91 (D79) |
| Upgrading a feature from n−1 to n needs | 1 feature point **and** level n is open **and** the gem price for level n |
| Gem price for level n (D80) | **n × 100 blue or n × 10 red**. One feature to level 10: 5,500 blue; all eight: 44,000 blue |
| Bonus per feature level | +2 % of the stat (class base + skill points) before buffs, formula in §4.2 (level 10 = +20 %) |
| Reset | none in v1; levels and features are never lost (D54). A paid "respec" item can be added to the catalog later |

The upgrade (`POST /me/features/{feature}/upgrade`, in the code) is one transaction in player-service: check the grade, point and
price, debit the wallet, write the ledger row, add the VIP points, raise the level. It counts from the next time the player
joins a room.

**Free points aren't stored**, they're always calculated: points of all reached levels (`player_level_rule`) − upgrades used
(sum of the 8 feature levels), but never below 0. The free class choices work the same way. So after a change of the rule table, the
numbers are right for old and new players at once, and nobody loses an upgrade.

### 4.2 Applying it in battle

player-service adds feature bonus and VIP bonus per stat, cuts the sum at the cap below, and puts the 8 results into the battle
profile as `bonusPct` (`lobby.md` §4.2). The game-server only multiplies:

```
stat = (classBase + skillPoints × perPoint [+ 10 × (level − 1) for max health]) × (1 + featureBonus% + vipBonus%) × (1 + buff%)
```

`featureBonus% + vipBonus%` is capped by the setting `bonus.cap-pct` (default 25 %, D44, D77). That limits how far
paying players can outclass new players in the same room. Four things to know about this number:

- **The bonuses multiply.** With +25 % damage, reload and health, a tank is 1.25³ ≈ **1.95 times** as strong in a duel as
  an equal tank without bonuses. At 15 % it would be 1.52 times. So don't raise the cap. If new players leave
  because of it, lower it first.
- The matchmaker puts players of a similar level together when there are enough rooms (`lobby.md` §4).
- When a bullet meets a bullet or a drone, penetration counts **without** these bonuses (D76).
- With `stat_policy = EQUAL` the bonuses are off. That's the default for guild tournaments (`guild-battles.md` §2).

### 4.3 Tank class unlocks (every 15 player levels)

R7: "with every fifteen levels, you get to choose a new tank class with special features".
Rules (D53):
- Every account has Simple plus **all 4 tier-1 classes** from the start, so a new player can play
  the same opening as in diep.io.
- **Start gift**: every new account has one **class choice**. Without it, a new player would reach battle level 30 and find no
  class to choose, until player level 15 (8,680 exp, about 54 lives at 160 exp each, or 4 days with 1 hour per day).
- At player levels **15, 30, 45, 60, 75, 90** the player gets one more class choice, so 7 with the start gift. A choice unlocks one
  class permanently. The class's parent must already be unlocked, which makes a tier-3
  class take two choices.
- Classes can also be unlocked with gems (a catalog item of type `TANK_CLASS`, with a level
  requirement; prices in `economy-and-shop.md` §4). The parent rule is the same. Buying uses no free choice.
- In the code: `TankClassService`. The tree is in `gamedata/classes.json`; `source` in `player_tank_class` says how a class was
  unlocked, and only `CHOICE` counts as a used choice.
- In battle, at battle levels 15/30/45, the server offers only children that are unlocked on the
  account.

### 4.4 Cannon level and stars (D75)

- **Cannon level** = sum of the 8 feature levels, 0–80. It's calculated, not stored.
- **Cannon grade** = stars: `floor(cannon level / 16)`, 0–5. The 16 is the setting `cannon.levels-per-star`.
- With all points used, that's one star every 20 player levels.
- Both are only for show: stars over the tank (`stars` in `RosterAdd`, `game-protocol.md` §5.1), and level and stars on the profile.
  They add no power.

## 5. Equipment that touches progression

`Level Up` (equipment): use in battle → +3 battle levels at once (their skill points included), once
per life, not above battle level 42 **(default)**. Details of all equipment are in
`economy-and-shop.md` §4.

## 6. Data

| Where | What |
|---|---|
| `gamedata/battle.json` | exp bands, skill points per level, per-stat max, class and buff levels, size growth, respawn level |
| `gamedata/classes.json` | 31 classes: id, name, tier, parent, cannon type, base stats, per-point stats, recoil, FOV, view factor, barrels, drones |
| `gamedata/buffs.json` | 4 buffs |
| `tanio_player.player_level_rule` | per player level: grade, exp to the next level, feature points, class choices, gem gift, extra conditions |
| `tanio_player.feature_rule` | per feature and feature level: required grade, price blue, price red, bonus % |
| `tanio_player.player_feature` | account × feature → level |
| `tanio_player.player_tank_class` | account × class → unlocked_at, source (CHOICE/PURCHASE/ADMIN). The 5 free classes aren't stored |
| `tanio_player.player` | level, exp **inside the level**, total_exp. Grade, free points and free class choices are calculated, not stored |
| `tanio_player.setting` | `bonus.cap-pct`, `cannon.levels-per-star` |
