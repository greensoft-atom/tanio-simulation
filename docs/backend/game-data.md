# Game data files

Status: **v1.2** (2026-12-25, R43), built in step 2a (D112, D120); the parts of the team, match and guild modes in steps 3c–4g
(D150, D170, D171, D174), of Tag, Maze and Guild Clash in step 4h (D176–D178), the rule set `DOMINATION` in step 5c (D183).
The rules of a battle as numbers: classes, levels, movement, bullets, drones, buffs, shapes and modes. The formulas that use
them are code (`movement-and-physics.md` §10); this page says what each number means.

## 1. Where they are and who reads them

The files are in `backend/tanio-game/src/main/resources/gamedata`. The client ships the same files.

| Reader | What it reads | When |
|---|---|---|
| game-server | everything, through `GameData.load()` | at the start; a broken file stops the start |
| player-service | everything, through `GameData.load()`: the class tree for unlocks, the shop and the rules for the client, the modes for quests (D160) | at the start; a broken file stops the start |
| lobby-service | everything, through `GameData.load()`: the seats and soft caps of the modes, the class ids and the equipment limits for the tickets | at the start; a broken file stops the start |
| identity-service | `version.json`, through `GameData.readVersion()`, for `gameDataVersion` in `GET /api/v1/config` | at the start |

The files never change while a process runs. A change is a release (§2).

## 2. Changing a value

1. Change the value and raise `version.json` by 1. Before the first release the files change with the code and the version stays 1,
   as no client has the old values yet.
2. Run the tests of `tanio-game`. They check every rule of §4 and compare classes, buffs, shapes and the exp table with the client
   values in `docs/mobile-client/extracted`. A value that is meant to differ from the client: change the test too, and list the
   change in `tank-classes.md` §7.
3. Release the services that carry `tanio-game`, the game-servers one after the other. A client plays only on a node with its own
   version (`realtime-and-rooms.md` §7, `lobby.md` §4.3).
4. Give the files to the client team.

## 3. The files

Units: distances in units (u; the map of FFA is 400 u wide), times in seconds, speeds in u/s, pushes in u/s added to the velocity.
Stats are named as in the table below; a stat that a file doesn't name is 0.

| Stat id | JSON name | Meaning |
|---|---|---|
| 0 | `maxHealth` | health points |
| 1 | `healthRegen` | percent of max health per second, from 5 s after the last damage |
| 2 | `bodyDamage` | damage to what the tank touches |
| 3 | `bulletSpeed` | final speed of a bullet in u/s (it starts 10 faster) |
| 4 | `bulletDamage` | damage of one bullet |
| 5 | `reload` | volleys per second |
| 6 | `movementSpeed` | engine force; top speed = 0.44 × this |
| 7 | `penetration` | a budget that every hit of a bullet uses up |

### 3.1 `version.json`

`{"version": 1}`: the number of this set of files, 1 or more. It's `gameDataVersion` in `Welcome`, in the node status and in
`GET /api/v1/config`.

### 3.2 `classes.json`: 31 tank classes

One object per class, in the order of the protocol class id, every parent before its children.

| Field | Meaning |
|---|---|
| `index` | class id in the protocol (0–31) = position in the file |
| `id`, `name` | client name (`TripleCanon`) and the name the player sees (`Triple Gun`) |
| `tier`, `parent` | 0 = Simple (no parent); 1–3 = chosen at battle level 15, 30, 45 from the parent's children |
| `cannon` | `BULLETS` or `DRONES` |
| `base`, `perPoint` | stats of the class at 0 skill points, and what one point adds |
| `recoil` | push back per shot (client: `shootForce`) |
| `fov` | camera angle of the client |
| `viewFactor` | how far the class sees and shoots: 1, Sniper 1.08, Super Sniper 1.17, Superb Sniper 1.37 (D62) |
| `barrels` | `x`, `z` (place on the tank at scale 1), `angle` (degrees, clockwise), `size` (bullet size). One bullet or drone per barrel |
| `drones` | only for `DRONES`: `count` (places on the ring, 1–16) and `shape` (`TRIANGLE`, `SQUARE`) |

### 3.3 `battle.json`: rules of every mode

| Part | Field | Meaning |
|---|---|---|
| `levels` | `max` | highest battle level (70) |
| | `expBands` | `lastLevel` and `totalExp` at its end; inside a band the exp per level grows 1 : 2 : 3 … (the client's formula) |
| | `skillPoints` | points gained on reaching each level; the first number is level 1. Total 60 |
| | `maxPointsPerStat` | 10 |
| | `classChoiceLevels` | battle levels of the class choices of tier 1, 2, 3 |
| | `buffLevel` | battle level of the buff choice |
| | `respawnLevelFactor` | a new life starts at max(1, ⌊(level − 1) × this⌋) |
| `tank` | `radius` | hit radius at scale 1 |
| | `scaleAtLevel1`, `scalePerLevel`, `maxScale` | size = min(max, 0.5 + 0.011 × (level − 1)); everything of the tank grows with it |
| | `healthPerLevel` | max health added per level above 1 |
| | `protectionSeconds` | spawn protection, until the tank moves or fires |
| | `regenDelaySeconds` | health comes back only this long after the last damage |
| `movement` | `topSpeedPerMove` | top speed = this × Movement Speed |
| | `dragFactor`, `dragStepSeconds` | share of the difference to the target velocity kept per step (0.88 per 0.06 s = 0.899 per tick) |
| | `speedLimitFactor` | speed limit = this × (Movement Speed without buff + recoil) |
| `bullets` | `lifetimeSeconds`, `range` | a bullet ends after this time, or after `range` × view factor |
| | `extraStartSpeed`, `slowDown` | it starts this much faster and slows down by `slowDown` u/s² to its speed stat |
| | `radiusPerSize` | bullet radius = this × barrel size × tank scale |
| | `push` | push of a target that is hit |
| | `costTank`, `costShape` | penetration used by hitting a tank, a shape |
| `contact` | `ramPush` | push of two tanks that touch; each loses the other's Body Damage |
| | `shapeDamage`, `shapePush` | what a tank loses and how far it's pushed when it touches a shape |
| `exp` | `killShare`, `killBonus` | kill exp = killShare × (victim's exp + killBonus) |
| | `botKillShare` | for a bot also × this |
| `drones` | `ringRadius` | radius of the ring of idle drones, × scale² |
| | `reach` | distance of the target point ahead while firing, × scale |
| | `offsetScale`, `offsets` | a firing drone waits at the target point + offsetScale × scale × `offsets[place]`. One fixed offset per place, x and z −1 to 1 (the client used random ones) |
| | `approach` | per second a drone covers approach × Bullet Speed of the rest of its way |
| | `push`, `triangleRadius`, `squareSide` | push of a hit, and the hit shapes at scale 1 |
| `gem` | `size` | side of the square that collects a gem |

### 3.4 `buffs.json` and `shapes.json`

| File | Fields |
|---|---|
| `buffs.json` | `index` (buff id of the protocol; 255 = none), `id`, `name`, `bonus` (stats as factors: 0.4 = +40 %) |
| `shapes.json` | `index` (shape type of the protocol), `id`, `name`, `health`, `exp`, `size`, `share` (of all shapes on the map; the shares add up to 1) |

### 3.5 `modes/<mode>.json`

A mode can be played only if its file exists and the game-server has its code. All eight have both: `ffa.json`, `teams2.json`,
`teams4.json`, `tag.json`, `maze.json`, `domination.json`, `guild-war.json` and `guild-clash.json` (the name of the mode in
lower case, `_` as `-`).

| Field | Meaning |
|---|---|
| `mode` | the name, the same as in the file name |
| `mapHalfSize`, `tankBorder` | the map goes from −mapHalfSize to +mapHalfSize; the centre of a tank stays inside ±tankBorder |
| `seats`, `softCap` | seats for humans (bots take none); the lobby places players only up to softCap, the rest is for friends |
| `respawn` | a dead player may start a new life in the room |
| `shapes`, `shapeFreeDistance`, `shapeTankDistance` | shapes on the map; a new shape keeps these distances to other things and to tanks |
| `gems`, `gemRespawnSeconds` | gems on the map; a taken gem comes back after `min` to `max` seconds |
| `tankSpawn` | a free place: nothing within `freeDistance`, no tank within `tankDistance`; after `tries` tries `tankDistanceLater` |
| `bots` | `allowed` in this mode, and a new bot every `joinSeconds` (`min` to `max`). How many: the switch `bots.fill-to` |
| `teams` | team modes only: seats and soft cap per team, a base per team (`team` 1, 2, … in order, a rectangle), base damage and heal per second (`game-modes.md` §6); `spawnAreas` (Tag only, then damage and heal 0): the bases are only where a team spawns, not safe (`game-modes.md` §10) |
| `match` | match modes only: `timeLimitSeconds`, `intermissionSeconds`, `minHumans`, `minActiveSeconds`, `forfeitSeconds`, `overtimeSeconds` (0: a tie at the limit is a draw at once; Guild War 120) (`game-modes.md` §8, §9) |
| `domination` | Domination, the centre of Guild Clash, and Guild War for its `DOMINATION` rule set (D183): the dominators and how they change hands (`game-modes.md` §8, §9, §12) |
| `guildMatch` | the guild modes only (closed rooms, D174): `warmUpSeconds`, `startLevel` (every life; a respawn keeps half the level, but at least this), `respawnDelaySeconds`, `showUpPercent` (the share of a side that must be connected at the end of the warm-up) (`game-modes.md` §9) |
| `kills` | Guild War only: `perPlayer`, the kills that win per starter of the larger side (6: 5 v 5 → 30) |
| `clash` | Guild Clash only: `pointsPerKill` (1), `secondsPerPoint` (5 s of holding the centre for a point), `goal` (100) (`game-modes.md` §12) |
| `maze` | Maze only: `cellSize` (u) and `rows`, one string per row from the top of the map, `#` a wall, `.` open (`game-modes.md` §11) |

### 3.6 `bot-names.json`

At least 50 names (today 200), each a valid nickname: 2–16 letters, digits or `_`, with at least one letter. No name twice.

## 4. Checks at the start

`GameData` reads every file strictly: an unknown field (a typing mistake), a missing number or a field twice is an error that
names the file and the field. Then it checks the rules, collects **every** broken rule and stops with one message that lists them
all, for example `battle.json: drones.offsets needs one offset per place on the ring: 14 (classes.json)`.

| File | Rules |
|---|---|
| `classes.json` | 1–32 classes; index = position; ids unique; one root of tier 0, every other class after its parent with the parent's tier + 1 (at most 3); all stats above 0; recoil not negative; view factor 1–2; at least one barrel, size above 0, angle −180 to 180; drones only and always for `DRONES`, 1–16 |
| `battle.json` | every part present; `max` 2–255; bands growing, the last one ends at `max` − 1; one skill-point number per level, none at level 1, not more points than the stats can take; 3 rising class-choice levels and the buff level within 2–max; respawn factor 0 to under 1; sizes and times above 0, nothing negative; shares 0–1; drone offsets −1 to 1, at least one per place of the largest drone count |
| `buffs.json` | 1–254 buffs, index = position, bonuses not negative and at least one above 0 |
| `shapes.json` | 1–255 types, index = position, health and size above 0, shares add up to 1 |
| `modes/*.json` | `mode` matches the file; border inside the map, half size at most 500; 1–200 seats, soft cap ≤ seats; up to 65,535 shapes and 255 gems; `tankDistanceLater` ≤ `tankDistance`, at least one try; ranges with 0 ≤ min ≤ max. `modes/ffa.json` must exist. Each part only and always in its modes (`teams` in the team modes, `match` in the match modes, `domination`, `guildMatch`, `kills`, `clash`, `maze`; `domination` may also be in Guild War, D183); a match mode has teams and no bots; `overtimeSeconds` 0–600; `warmUpSeconds` 5–120, `startLevel` 1 to `levels.max`, `respawnDelaySeconds` 0–30, `showUpPercent` 1–100, `kills.perPlayer` 1–100; a guild mode has respawns; `teams.spawnAreas` only in Tag; `clash`: `pointsPerKill` 1–10, `secondsPerPoint` 1–60, `goal` 10–1,000; `maze`: the checks of `game-modes.md` §11 |
| `bot-names.json` | §3.6 |
| `version.json` | 1 or more |

## 5. Code

| Class (`io.tanio.game.data`) | What it is |
|---|---|
| `GameData` | all files together, loaded and checked once; shared by all rooms |
| `TankClasses`, `TankClass`, `Barrel`, `DroneSet` | the class tree with its battle values |
| `BattleRules`, `Levels` | `battle.json`; `Levels` makes the exp table, skill points, respawn level |
| `Buff`, `ShapeType`, `ModeRules`, `Mode`, `RuleSet` | the other files; `Mode` is the list of all eight modes (each has a file), `RuleSet` the rule sets of a guild match (`KILLS`, `DOMINATION`, `CLASH`) |
| `Stats`, `Stat` | eight numbers by stat; the order is the stat id |

Tests: `GameDataTest` (the files and the client values), `BrokenGameDataTest` (broken files give clear messages).
