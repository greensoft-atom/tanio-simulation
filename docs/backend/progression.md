# Progression: Levels, Grades, Cannon Features, Tank Classes

Status: **DESIGN v1.2**. Implements D19, D28, D44, D53, D54 and D74–D77 (requirements R3, R7, R12, R15).
**New numbers for levels, prices and gems are proposed in `progression-plan.md`** and wait for the owner. Sources: the client scripts
`UpgradeManager.cs`, `StatsManager.cs`, `UpgradeStats.cs`, `GameController.cs`, `BaseUpgrade.cs`,
the tank-class assets `Resources/base upgrades/**`, the buffs in `MainScene.unity`, and
`docs/mobile-client/guides/diep_web.md`. Full class analysis with all stats and barrels: `tank-classes.md`.

Numbers marked **(default)** are starting values. Every number lives in data: the battle rules in
`tanio-gamedata` JSON, the persistent rules in `tanio_player` seed tables. They can be tuned
without code changes.

## 1. Two layers

| | **Battle progression** (inside one life, in a room) | **Player progression** (persistent, the account) |
|---|---|---|
| Owner | game-server (memory, D3) | player-service (`tanio_player`) |
| Exp source | destroying shapes, damaging and killing tanks | match/life results, exp boxes, quests, rewards |
| Level | battle level 1–70; resets on death | player level 1–100 (default), never lost |
| Per level-up | 1 skill point → one of the 8 stats, for this life | 1 **feature point** → raise one cannon feature permanently |
| Every 5 levels | | **grade +1** |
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
Exp sources (server rules): Cube 10, Pyramid 25, IcoSphere 150. A tank kill gives a share of the
victim's exp (the rule is in `client-protocol.md`). The `Level Up` equipment adds levels directly
(§5, `economy-and-shop.md` §4).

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
`docs/mobile-client/extracted/tank-classes.json`, the source for `tanio-gamedata/classes.json`). Examples:

| Class | HP | Bullet dmg | Reload | Speed | Pen. | Special |
|---|---|---|---|---|---|---|
| Simple | 60 | 7 | 1.5 | 25 | 1 | |
| Machine | 50 | 3 | 1.9 | 24 | 1 | fast fire |
| Big Gun | 90 | 15 | 1.2 | 21 | 2 | shootForce 4.5 (knockback) |
| Double Smash | 100 | 30 | 1.2 | 20 | 3 | shootForce 6 |
| Elite Sniper | 60 | 25 | 1.0 | 18 | 6 | FOV 70 |
| Soultaker / Berserker | 90 / 100 | 4 / 5 | 0.4 | 20 / 18 | 4 / 5 | drone-generating (`CannonType.MOB_GENERATING`) |

### 2.4 Buffs (battle level 60, one per life)

| Buff | Effect (multipliers on stats) |
|---|---|
| Frenzy | body dmg +40 %, bullet dmg +40 %, bullet speed +10 %, penetration +10 % |
| Agility | move speed +40 %, reload +30 %, bullet speed +10 % |
| Protection | max HP +40 %, regen +20 %, penetration +20 % |
| Medication | regen +40 %, max HP +20 %, penetration +20 % |

## 3. Player level and grade (persistent)

- **Player exp sources**: life/match results (`ResultRecorded`), exp boxes (shop), quest and
  reward boxes.
- Player exp per life **(default)** = `floor(score / 20) + 15 × kills + 5 × minutesAlive`, capped at
  600 per life. A bot kill counts 5 instead of 15 (`game-modes.md` §5). Match modes add a win bonus of +100.
  VIP doesn't change exp, only gem rewards (`economy-and-shop.md` §7).
- Level table `player_level_rule(level, exp_to_next, reward)` **(default)**:
  `exp_to_next = 100 + 40 × (level − 1)` for levels 1–100. Level 100 then needs about 204,000 total
  exp. An optional `extra_condition` JSON (e.g. `{"matchesPlayed": 20}`) supports
  "required conditions" for a level (D19).
- **Grade** = `1 + floor((level − 1) / 5)`. Levels 1–5 are grade 1, 6–10 grade 2, …, 96–100
  grade 20. Each level-up from 5→6, 10→11, … raises the grade by 1 (R7: every 5 level-ups).
- Level-ups can grant a reward (`reward` JSON, e.g. blue gems at each new grade). An event
  `PlayerLeveledUp {level, grade}` is published.

## 4. Cannon features (persistent upgrades)

### 4.1 Model

"Cannon features" are the same 8 stats as in §2.2, upgraded **permanently** on the profile page.
The original client already had this: 4 gem-bought tiers per stat
(`UpgradeStats`, prices 100/225/400/600). We extend it.

| Rule | Value **(default)** |
|---|---|
| Feature level per stat | 0–10 |
| Each **player level-up** gives | 1 feature point (R7: "each level up would let one of the cannon features stats upgradable") |
| Upgrading a feature from n−1 to n needs | 1 feature point **and** player grade ≥ n **and** the gem price for level n |
| Gem price for level n (blue / or red) | 100, 225, 400, 600, 850, 1150, 1500, 1900, 2350, 2850 blue, **or** 1/10 of that in red, rounded up (10, 23, 40, …, 285) |
| Bonus per feature level | +2 % of the stat (class base + skill points) before buffs, formula in §4.2 (level 10 = +20 %) |
| Reset | none in v1; levels and features are never lost (D54). A paid "respec" item can be added to the catalog later |

The upgrade is one transaction in player-service: check the point, grade and price, debit the
wallet, raise the level, write the ledger row.

### 4.2 Applying it in battle

The battle profile carries `featureLevels[8]`. The game-server computes:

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
  class to choose, until player level 15 (5,040 exp, about 32 lives at 160 exp each).
- At player levels **15, 30, 45, 60, 75, 90** the player gets one more class choice. A choice unlocks one
  class permanently. The class's parent must already be unlocked, which makes a tier-3
  class take two choices.
- Classes can also be unlocked with gems (a catalog item of type `TANK_CLASS`, with a level
  requirement; prices in `economy-and-shop.md` §4). The parent rule is the same.
- In battle, at battle levels 15/30/45, the server offers only children that are unlocked on the
  account.

### 4.4 Cannon level and stars (D75)

- **Cannon level** = sum of the 8 feature levels, 0–80. It's calculated, not stored.
- **Cannon grade** = stars: `floor(cannon level / 16)`, 0–5. The 16 is the setting `cannon.levels-per-star`.
- Both are only for show: stars over the tank (`stars` in `EntityEnter`), and level and stars on the profile. They add no power.

## 5. Equipment that touches progression

`Level Up` (equipment): use in battle → +3 battle levels at once (their skill points included), once
per life, not above battle level 42 **(default)**. Details of all equipment are in
`economy-and-shop.md` §4.

## 6. Data

| Where | What |
|---|---|
| `tanio-gamedata/battle.json` | exp bands, skill-point rule, per-stat max, size growth |
| `tanio-gamedata/classes.json` | 31 classes: id, parent, tier, base stats, per-point stats, shootForce, FOV, cannon type, barrels |
| `tanio-gamedata/buffs.json` | 4 buffs |
| `tanio_player.player_level_rule` | player level table, extra conditions, level rewards |
| `tanio_player.feature_rule` | feature level → required grade, price blue, price red, bonus % |
| `tanio_player.player_feature` | account × feature → level |
| `tanio_player.player_tank_class` | account × class → unlocked_at, source (CHOICE/PURCHASE/ADMIN). The 5 free classes aren't stored |
| `tanio_player.player` | level, exp **inside the level**, total_exp, feature_points, class_choices. The grade is calculated, not stored |
