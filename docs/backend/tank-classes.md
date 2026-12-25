# Tank Classes ("cannon upgrades"): Client Analysis and Extracted Data

Status: **EXTRACTED** (client facts) plus rules for our server (§8, checked 2026-12-25, R43). Source: the decompiled client,
`docs/mobile-client/assetripper/ExportedProject/Assets`. Requirements R9 and R20 (second check against the client, 2026-12-20:
all tables were correct; recoil, bullet type and fire timing were added).

| File | Content |
|---|---|
| `docs/mobile-client/extracted/tank-classes.json` | all 31 classes: parent, base stats, per-point stats, recoil, FOV, icon, and every barrel (position, angle, bullet size) |
| `docs/mobile-client/extracted/extract_tank_classes.py` | the script that creates the JSON from the client files; `--check` verifies that the JSON still matches |

The JSON is an exact copy of the client values, data bugs included. `gamedata/classes.json` in `tanio-game` has all values of
the classes, with the fixes of §7 and our added fields (`viewFactor`, drone count and shape; `game-data.md` §3.2). A test compares
it with this JSON.

## 1. Where the data lives in the client

| Data | Place |
|---|---|
| Stats, title, parent, icon of a class | one `BaseUpgrade` asset per class under `Resources/base upgrades/simplecanon/**` (`BaseUpgrade.cs`) |
| List of all classes | `GameController.baseUpgrades` (31 entries, the same in `MainScene` and `MultiplayerScene`) |
| **Barrels** | **not in the asset.** Every tank object contains 31 child objects at `Mesh/Upgrades/<asset id>`; one is active at a time. Each has its cannons, and the first child of a cannon is the point where bullets start |
| Drones | child objects of the tank: 10 `MobTriangle`, 14 `MobSquare` |
| Buffs (level 60) | `GameController.buffs` in both scenes |

- The **tree is defined by the `parent` text field**, which holds the parent's asset id. The folders show the
  same tree, but no code reads them.
- The **asset id is the key everywhere**: it finds the barrels (`UpgradeManager.SetCanons`), and the client sent
  it over the network (`UPGRADE.NAME`). Asset ids and titles differ a lot (`Hunter` is "Big Gun", `DualHunter`
  is "Double Smash"), so code and data must use the id and only the UI the title.
- Barrel layouts are identical in all four tank objects checked (player in both scenes, AI enemy,
  multiplayer enemy). The shop preview tank lacks 7 classes (Septa, BigDefender, Quadra Terror, Triplet,
  Back Track, Double Smash, Tortoise).

## 2. How a class upgrade works in the client

```
EarnExp → LevelUp (UpgradeManager.cs:417)
   level++ · tank grows · max health +10 · skill point
   → CheckForBaseUpgradeOrBuff (:459)
        level ≥ 15 and still tier 0  ┐
        level ≥ 30 and tier ≤ 1      ├→ NextBaseUpgrade → buttons with all children of the current class
        level ≥ 45 and tier ≤ 2      ┘   (an AI enemy takes a random child)
        otherwise, level ≥ 60 and no buff yet → choose 1 of 4 buffs
player taps a button → SetBaseUpgrade(class) (:508)
   1 tier++ , show the new barrels
   2 stats = base values of the new class
   3 RegainUpgrades: points already spent are applied again with the NEW class's per-point values
   4 apply the buff, max health + 10 × level, current health keeps its percentage
   5 camera FOV moves to the class value in 0.3 s; the class id is sent to the server
   6 check again: at level 30+ a player who skipped tier 1 gets the next choice at once
```

- The choice is **not forced**. The buttons stay open, the player can go on fighting, and they're offered again at
  each level-up.
- A class can't be skipped: tier 3 always goes through tiers 1 and 2.
- **Respawn** (`PlayerMovement.InitializeValues`): back to Simple at level (old level − 1) / 2,
  rounded down (at least 1). The player gets the skill points of that lower level to spend again and chooses
  classes again. A player
  who died at level 31 or higher respawns at level 15+ and can choose tier 1 immediately.
- The tutorial screen uses the same `parent` links to browse the tree (`Ui_Manager.SetTutorialUpgradesUI`).

## 3. Class tree and base stats

Tier 1 is chosen at battle level 15, tier 2 at 30, tier 3 at 45: 1 + 4 + 10 + 16 = **31 classes**. `#` is the
position in the tree; we use it as the 1-byte class id in our protocol.

| # | Title | Asset id | Tier | Parent | HP | Regen | Body dmg | Bullet speed | Bullet dmg | Reload | Move | Pen. | Recoil | FOV |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| 0 | Simple | `SimpleCanon` | 0 | – | 60 | 3 | 5 | 9 | 7 | 1.5 | 25 | 1 | 1.5 | 60 |
| 1 | Double Gun | `DoubleCanon` | 1 | Simple | 70 | 3.5 | 6 | 9 | 5 | 1.5 | 22 | 1 | 1.5 | 60 |
| 2 | Triple Gun | `TripleCanon` | 2 | Double Gun | 90 | 4 | 7 | 11 | 7 | 1.5 | 20 | 2 | 1.5 | 60 |
| 3 | Hexa Threat | `HexaBackCanon` | 3 | Triple Gun | 100 | 5 | 8 | 12 | 7 | 1.5 | 17.5 | 2 | 1.5 | 60 |
| 4 | Penta Gun | `PentaCanon` | 3 | Triple Gun | 100 | 5 | 8 | 12 | 5 | 1.5 | 17.5 | 2 | 1.5 | 60 |
| 5 | Septa | `Septa` | 3 | Triple Gun | 100 | 3 | 8 | 12 | 3 | 1 | 17.5 | 1 | 1.5 | 60 |
| 6 | Attacker | `TripleStraightCanon` | 2 | Double Gun | 80 | 3 | 7 | 11 | 3 | 1.1 | 20 | 1 | 1.5 | 60 |
| 7 | Defender | `HexaBackStraightCanon` | 3 | Attacker | 90 | 3 | 8 | 12 | 3 | 1.1 | 17.5 | 1 | 1.5 | 60 |
| 8 | Terminator | `QuadStraightCanon` | 3 | Attacker | 90 | 3 | 8 | 12 | 2 | 0.9 | 17.5 | 1 | 1.5 | 60 |
| 9 | Guard | `FlankCanon` | 1 | Simple | 80 | 4 | 5 | 10 | 7 | 1.5 | 23 | 1 | 1.5 | 60 |
| 10 | Double Guard | `DoubleFlankCanon` | 2 | Guard | 100 | 4.5 | 5 | 11 | 5 | 1.5 | 20.5 | 1 | 1.5 | 60 |
| 11 | Ultra Guard | `DoubleQuadFlankCanon` | 3 | Double Guard | 120 | 5 | 5 | 12 | 7 | 1.5 | 17 | 1 | 1.5 | 60 |
| 12 | Hexa Guard | `HexaCanon` | 3 | Double Guard ⚠ | 120 | 5 | 5 | 12 | 7 | 1.5 | 17 | 1 | 1.5 | 60 |
| 13 | Quad Guard | `QuadCanon` | 2 | Guard | 100 | 4.5 | 5 | 10 | 7 | 1.5 | 19 | 1 | 1.5 | 60 |
| 14 | Octo Guard | `OctagonCanon` | 3 | Quad Guard | 120 | 5 | 5 | 11 | 7 | 1.5 | 15 | 1 | 1.5 | 60 |
| 15 | Triple Guard | `TripleBackCanon` | 2 | Guard | 100 | 4.5 | 5 | 10 | 7 | 1.5 | 19 | 1 | 1.5 | 60 |
| 16 | BigDefender | `BigDefender` | 3 | Triple Guard | 120 | 5 | 5 | 12 | 7 | 1.5 | 17 | 1 | 1.5 | 60 |
| 17 | Panta Guard | `PentaBackCanon` | 3 | Triple Guard | 120 | 5 | 5 | 12 | 7 | 1.5 | 17 | 1 | 1.5 | 60 |
| 18 | Machine | `MachineGun` | 1 | Simple | 50 | 3 | 5 | 8 | 3 | 1.9 | 24 | 1 | 1.5 | 60 |
| 19 | Dual Terror | `DualMachineGun` | 2 | Machine | 40 | 2 | 4 | 7 | 2 | 1.7 | 23 | 1 | 1.5 | 60 |
| 20 | Quadra Terror | `QuadMachineGun` | 3 | Dual Terror | 50 | 2 | 4 | 7 | 2 | 1.7 | 22 | 1 | 1.5 | 60 |
| 21 | Big Gun | `Hunter` | 2 | Machine | 90 | 4 | 12 | 9 | 15 | 1.2 | 21 | 2 | 4.5 | 60 |
| 22 | Double Smash | `DualHunter` | 3 | Big Gun | 100 | 4 | 14 | 9 | 30 | 1.2 | 20 | 3 | 6 | 60 |
| 23 | Triplet | `Triplet` | 2 | Machine | 40 | 2 | 4 | 7 | 3 | 1.7 | 23 | 1 | 1.5 | 60 |
| 24 | Back Track | `BackTrack` | 3 | Triplet | 50 | 2 | 4 | 7 | 4 | 1.7 | 22 | 1 | 1.5 | 60 |
| 25 | Tortoise | `Tortoise` | 3 | Triplet | 50 | 2 | 4 | 7 | 4 | 1.7 | 22 | 1 | 1.5 | 60 |
| 26 | Sniper | `Sniper` | 1 | Simple | 60 | 3 | 5 | 10 | 12 | 1 | 22 | 2 | 1.5 | 62.5 |
| 27 | Soultaker | `Soultaker` | 2 | Sniper | 90 | 3 | 5 | 8 | 4 | 0.4 | 20 | 4 | 0 | 60 |
| 28 | Berserker | `Berserker` | 3 | Soultaker | 100 | 3 | 5 | 8 | 5 | 0.4 | 18 | 5 | 0 | 60 |
| 29 | Hard Scope | `SuperSniper` | 2 | Sniper | 60 | 3 | 5 | 12 | 14 | 0.75 | 19 | 3 | 1.5 | 65 |
| 30 | Elite Sniper | `SuperbSniper` | 3 | Hard Scope | 60 | 3 | 5 | 14 | 25 | 1 | 18 | 6 | 2 | 70 |

⚠ Hexa Guard: see §7.

**What the numbers mean**

| Stat | Meaning in the code |
|---|---|
| HP | max health = base + points + 10 per level-up. Simple has 60 at level 1 (the code adds 10 × level after a class choice and 10 × (level − 1) before it) |
| Regen | **percent of max health per second**, starting 5 s after the last damage |
| Body dmg | damage to an enemy on contact |
| Bullet speed | final speed in units/s. A bullet starts 10 faster and slows to this value within 0.83 s |
| Bullet dmg | damage of **one** bullet, not of the whole volley |
| Reload | **volleys per second** (time between shots = 1 / reload), so higher is better |
| Move | engine force. The top speed is 0.44 × this value (Simple: 11 units/s), see `movement-and-physics.md` §2 |
| Pen. | a budget the bullet uses up (§5) |
| Recoil | `shootForce`: backward push on the own tank per volley, split over the barrels. In symmetric layouts it cancels out |
| FOV | camera angle; only the three sniper classes see farther |

**Per skill point** (max 10 points per stat). Standard for all classes: max health +20, regen +0.5,
body damage +3, bullet speed +1, bullet damage +3, reload +0.2, move speed +1, penetration +0.5.
The exceptions:

| Classes | Different from the standard |
|---|---|
| Hexa Threat, Penta Gun | bullet damage +2.5, penetration +0.45 |
| Septa, Defender, Terminator | bullet damage +2, penetration +0.4 |
| Ultra Guard, Hexa Guard, BigDefender, Panta Guard | penetration +0.45 |
| Dual Terror, Quadra Terror | penetration +0.4 |
| Big Gun, Double Smash | reload +0.1, penetration +0.6 |
| Triplet, Back Track, Tortoise | bullet damage +3.5, penetration +0.4 |
| Soultaker | bullet speed +0.5, bullet damage +0.5, reload +0.3, penetration +0.25 |
| Berserker | bullet speed +0.6, bullet damage +0.5, reload +0.3, penetration +0.25 |
| Elite Sniper | reload +0.1, penetration +1 |

## 4. Barrels and firepower

All barrels fire **at the same moment**; there's no alternating fire and no random spread. The second value of
each pair (→) is with 10 points in both Reload and Bullet Damage. "Ahead" counts only the barrels that
point exactly in the aim direction. Damage is per second, if every bullet hits. Buffs and persistent
bonuses aren't included. The two drone classes are in §6.

| Class | Barrels | Angles (0° = aim direction) | Bullet size | Volleys/s | Bullets/s (max) | Damage/s ahead | Damage/s, all barrels |
|---|---|---|---|---|---|---|---|
| Simple | 1 | 0° | 1.2 | 1.5 → 3.5 | 3.5 | 11 → 130 | 11 → 130 |
| Double Gun | 2 | 0° ×2 | 0.96 | 1.5 → 3.5 | 7 | 15 → 245 | 15 → 245 |
| Triple Gun | 3 | 0°, ±45° | 1.2 | 1.5 → 3.5 | 11 | 11 → 130 | 32 → 389 |
| Hexa Threat | 6 | 0°, ±45°, ±135°, 180° | 1.2 | 1.5 → 3.5 | 21 | 11 → 112 | 63 → 672 |
| Penta Gun | 5 | 0°, ±22.5°, ±45° | 0.72–1.2 | 1.5 → 3.5 | 18 | 7.5 → 105 | 38 → 525 |
| Septa | 7 | 0°, ±10°, ±15°, ±20° | 0.6–0.96 | 1 → 3 | 21 | 3 → 69 | 21 → 483 |
| Attacker | 3 | 0° ×3 | 0.96–1.2 | 1.1 → 3.1 | 9.3 | 9.9 → 307 | 9.9 → 307 |
| Defender | 6 | 0° ×3, 180° ×3 | 0.96–1.2 | 1.1 → 3.1 | 19 | 9.9 → 214 | 20 → 428 |
| Terminator | 4 | 0° ×4 | 0.72–0.84 | 0.9 → 2.9 | 12 | 7.2 → 255 | 7.2 → 255 |
| Guard | 2 | 0°, 180° | 1.2 | 1.5 → 3.5 | 7 | 11 → 130 | 21 → 259 |
| Double Guard | 4 | 0° ×2, 180° ×2 | 0.96 | 1.5 → 3.5 | 14 | 15 → 245 | 30 → 490 |
| Ultra Guard | 8 | 0° ×2, ±90° ×2, 180° ×2 | 0.96 | 1.5 → 3.5 | 28 | 21 → 259 | 84 → 1036 |
| Hexa Guard | 6 | 0° ×2, ±120° ×2 | 1.14 | 1.5 → 3.5 | 21 | 21 → 259 | 63 → 777 |
| Quad Guard | 4 | 0°, ±90°, 180° | 1.2 | 1.5 → 3.5 | 14 | 11 → 130 | 42 → 518 |
| Octo Guard | 8 | 0°, ±45°, ±90°, ±135°, 180° | 1.2 | 1.5 → 3.5 | 28 | 11 → 130 | 84 → 1036 |
| Triple Guard | 3 | 0°, ±135° | 1.2 | 1.5 → 3.5 | 11 | 11 → 130 | 32 → 389 |
| BigDefender | 6 | 0°, ±90°, ±135°, 180° | 1.2–1.68 | 1.5 → 3.5 | 21 | 11 → 130 | 63 → 777 |
| Panta Guard | 5 | 0° ×2, ±135°, 180° | 1.2 | 1.5 → 3.5 | 18 | 21 → 259 | 53 → 648 |
| Machine | 1 | 0° | 1.44 | 1.9 → 3.9 | 3.9 | 5.7 → 129 | 5.7 → 129 |
| Dual Terror | 2 | 0° ×2 | 1.2 | 1.7 → 3.7 | 7.4 | 6.8 → 237 | 6.8 → 237 |
| Quadra Terror | 4 | 0° ×2, ±45° | 0.96 | 1.7 → 3.7 | 15 | 6.8 → 237 | 14 → 474 |
| Big Gun | 1 | 0° | 2.04 | 1.2 → 2.2 | 2.2 | 18 → 99 | 18 → 99 |
| Double Smash | 2 | ±30° | 2.04 | 1.2 → 2.2 | 4.4 | 0 → 0 | 72 → 264 |
| Triplet | 3 | 0°, ±120° | 0.96 | 1.7 → 3.7 | 11 | 5.1 → 141 | 15 → 422 |
| Back Track | 4 | 0°, ±150°, 180° | 0.96 | 1.7 → 3.7 | 15 | 6.8 → 144 | 27 → 577 |
| Tortoise | 6 | 0°, ±60°, ±120°, 180° | 0.96 | 1.7 → 3.7 | 22 | 6.8 → 144 | 41 → 866 |
| Sniper | 1 | 0° | 1.2 | 1 → 3 | 3 | 12 → 126 | 12 → 126 |
| Hard Scope | 1 | 0° | 1.3 | 0.75 → 2.75 | 2.8 | 11 → 121 | 11 → 121 |
| Elite Sniper | 1 | 0° | 1.5 | 1 → 2 | 2 | 25 → 110 | 25 → 110 |

"Bullet size" is for tank scale 1. The tank scale is `0.5 + 0.011 × (level − 1)`, at most 1.0, so a tank
**doubles in size** from level 1 to level 47, and its bullets and barrel positions grow with it. At scale 1 the
tank's hit radius is 2 units and a bullet's is half its size. So Simple at level 1 has a tank radius of 1.0
and a bullet radius of 0.3. Exact barrel positions are in the JSON.

**What this shows about the original balance**
- **Skill points matter more than base stats** for fast multi-barrel classes. Terminator starts with 2 damage per
  bullet and reaches 22.
- **Attacker (tier 2) has more damage ahead than both of its tier-3 upgrades**: 307 against 214 (Defender) and 255
  (Terminator). Upgrading gives health and bullet speed, but less firepower ahead.
- **Double Smash can't hit straight ahead**: its two barrels point 30° left and right. Big Gun, its
  parent, can.
- Ultra Guard and Octo Guard do the most total damage (about 1,036), but only 25 % and 13 % of it ahead. They're
  good in a crowd and weak in a duel.
- Elite Sniper has low damage per second, but one hit does 25 → 55. With 10 Penetration points its bullet
  passes through five tanks and ends in the sixth.

**Recoil** (`ShootManager.Shoot`): each barrel pushes the tank in the direction opposite to its own, by `shootForce / number of
barrels`, as a direct change of speed. The pushes of one volley add up, so the net push depends on the layout. "Drift" is the
average extra speed while the tank fires without a break: 0.44 × push × volleys per second (`movement-and-physics.md` §2),
with base reload → 10 Reload points.

| Classes | Net push per volley (u/s) | Drift (u/s) |
|---|---|---|
| Double Smash | 5.2 backward | 2.7 → 5.0 |
| Big Gun | 4.5 backward | 2.4 → 4.4 |
| Elite Sniper | 2 backward | 0.9 → 1.8 |
| Simple, Double Gun, Attacker, Terminator, Machine, Dual Terror, Sniper, Hard Scope | 1.5 backward | 0.5–1.3 → 1.8–2.6 |
| Triple Gun, Penta Gun, Septa, Quadra Terror | 1.2–1.45 backward | 0.6–1.0 → 1.9–2.1 |
| Back Track | 0.65 **forward** | 0.5 → 1.1 |
| BigDefender, Triple Guard, Panta Guard | 0.1–0.35 **forward** | 0.1–0.2 → 0.2–0.5 |
| Hexa Threat, Defender, Guard, Double/Ultra/Hexa/Quad/Octo Guard, Triplet, Tortoise | 0 (the pushes cancel out) | 0 |

- Firing backward is the fastest way to move for Big Gun and Double Smash: their top speed with 10 Movement points is 13.6 / 13.2 u/s,
  plus the drift. The speed limit `(Move + shootForce) / 2` stops them at about 17.75 / 18 u/s.
- In the four classes with a forward push, the back barrels together push forward more than the front barrels push back.
- Drone classes have no recoil.

## 5. Bullets

- **There is one bullet type.** Every bullet is the same red sphere (`Bullet.mat`) with a round hit area of radius 0.5 × size.
  Bullets differ only in size (from the barrel, §4) and in the shooter's stats. Drones (§6) are the only other kind of shot. The
  shop preview uses a copy without a hit area.
- **When the stats are taken**: speed and penetration when the bullet is fired, **damage when it hits**. So a bullet that was fired
  before a level-up or a buff does the new damage.
- Life: 5 s. Distance = 5 × bullet speed + 4: about 49 units for Simple and up to 124 for Elite Sniper with
  10 points. In single-player a bullet also disappeared when it left the screen; in multiplayer it didn't.
- **Penetration budget**: each hit uses some of it, and the bullet disappears when the used amount reaches its
  penetration.

| The bullet hits | Cost |
|---|---|
| a tank | 3 |
| a shape | 1.5 |
| an enemy bullet or drone | that bullet's or drone's own penetration |

  Against bullets and drones, both sides count penetration without the persistent bonus of features and VIP (D76).
  With penetration 1 a bullet ends at its first hit. With 6 it passes through one tank and ends in the second.
- A bullet damages the same target once, on entering it. Every bullet hit also pushes the target (force 3). All
  contact rules: `movement-and-physics.md` §4.
- Touching a shape costs the tank 3 health.

## 6. Drone classes: Soultaker and Berserker

They don't shoot (`MOB_GENERATING_CANNONS`). Their barrels are only decoration and don't turn when the player aims: the
client turns a separate, invisible object (`MobGenRotateTr`) instead.

| | Soultaker | Berserker |
|---|---|---|
| Drones | 10 triangles | 14 squares |
| A new drone every | 1 / reload = 2.5 s, or 0.29 s with 10 Reload points | same |
| Damage per drone hit | 4 → 9 | 5 → 10 |
| Penetration per drone (a tank hit costs 3) | 4 → 6.5 | 5 → 7.5 |

### 6.1 Life of a drone

- **Not firing**: each drone keeps its own place on a ring around the tank, 9 × scale² units away (2.3 at level 1, 6.0 at level 30,
  9 at full size), and spins there. The ring itself doesn't turn.
- **Firing**: all drones fly to one point 22.5 × scale units ahead of the tank in the aim direction (18.4 at level 30, 22.5 at full
  size) and wait there, close together. That's the **maximum reach**; bullets fly about 60 units.
- They approach the target point smoothly: the remaining distance halves every 6.9 / bullet speed seconds (Soultaker 0.87 s,
  with 10 Bullet Speed points 0.53 s). So they start fast (15–30 u/s) and arrive slowly.
- If the aim turns, the drones fly **straight** to the new point, across the tank, not in a circle around it.
- **First time**: the drones come one by one, one every 1 / reload seconds. Without Reload points: 25 s for all 10 of Soultaker,
  35 s for all 14 of Berserker, and Berserker starts again with none, because its squares are other objects.
- **Destroyed drone**: it comes back at its place on the ring 1 / reload seconds later. Several come back at the same time.
- Changing class or dying removes all drones. If the player chooses the same drone class again in the same session, the drones that
  were alive come back **all together** after one interval (`client-code-flows.md` §11, bug 12).
- The drones are attached to the tank and move with it.

### 6.2 Hits

- **A drone does damage only at the moment it enters a target.** There's no code for staying in contact. A drone that waits inside an
  enemy does nothing more until it leaves and enters again.
- Every hit pushes the enemy by 3 u/s, away from the drone. Kills give exp like bullets (25 %). Drones collect gems, too.
- Used penetration never comes back during the life of a drone:

| | Tanks per drone (cost 3) | Shapes (1.5) | Bullets with penetration 1 / 2 / 6 |
|---|---|---|---|
| Soultaker, penetration 4 | 2 | 3 | 4 / 2 / 1 |
| Berserker, penetration 5 | 2 | 4 | 5 / 3 / 1 |
| Both, from 6.25 (9 points for Soultaker, 5 for Berserker) | **3** | 5 | 7 / 4 / 2 |

- **Shield**: the idle ring stops bullets from about half to two thirds of all directions. While firing the tank has no shield.
- **Weak spot**: an enemy closer than about 6 units (full size) is inside the ring and touches no idle drone.
- A tank that rams a drone takes the drone's damage, and the drone loses 3 penetration as in every tank hit.

**When the stats are taken** (different from bullets): Bullet Speed and Bullet Damage always have the owner's current value, also for
drones already flying. Penetration is taken when the drone appears.

### 6.3 Real damage (simulated)

Simulated with the original rules, 60 fps, against an enemy that stands still at 50–75 % of the reach. The push is ignored, and
nothing was measured in the running game. "In and out" = fire and release in a good rhythm; "sweeping" = moving the aim quickly.

| Damage/s | Holding fire | In and out | Sweeping |
|---|---|---|---|
| Soultaker, level 30, no points | about 1 (one wave of 40, then nothing) | 11–16 | 14–17 |
| Soultaker, 10 points in all four bullet stats | 2–3 | 40–80 | 100–130 |
| Berserker, level 45, no points | 1–2 (one wave of 70) | 14–25 | 26–32 |
| Berserker, 10 points in all four bullet stats | 2–5 | 75–130 | 165–220 |

- For comparison, straight ahead with 10 points each in Reload and Bullet Damage: Hard Scope 121, Double Guard 245, Attacker 307
  (§4). So most cannon classes do more damage, with fewer points. The drones are also a shield, that's their advantage.
- **Best single stat**: Bullet Damage (10 points: 4 → 9 per hit), then Reload, then Bullet Speed. Penetration helps
  against tanks only from the point where a third hit is possible (table in §6.2).

### 6.4 Online, in the original

No positions of drones were sent. The owner's client sent `SPAWN_MOB` with the place on the ring for every new drone, the target
point up to 16 times per second while firing, and `STOP_SHOOTING_MOBS`. All other clients moved the drones themselves with the
same formula. The owner's client found the hits.

`CannonType.NO_CANNONS` also exists, but no class uses it.

## 7. Client bugs and oddities to handle

| Finding | What we do |
|---|---|
| Hexa Guard (`HexaCanon`) has `parent: s`, which matches no class, so **no player could ever choose it**. Its folder and its layout (three pairs of barrels) belong to Double Guard | `classes.json` uses the parent `DoubleFlankCanon` |
| Spelling in the titles: "Panta Guard" (Penta), "BigDefender" | keep the ids; correct the titles in the client |
| The field is spelled `bodyDamange` | `bodyDamage` in our data |
| The client decides its own class, level and damage and only informs the server | our server decides all of it (D5) |
| The old shop upgrades add **fixed amounts** after the buff (e.g. +6 bullet damage, +60 health at tier 4). +6 on a class with 2 damage per bullet is four times the damage | our cannon features add a **percentage** (`progression.md` §4), which is the same for every class |
| The speed limit isn't recalculated when the buff is chosen, so **Agility raised the top speed by only about 20–27 %** instead of 40 % (Big Gun and Double Smash 31–40 %, their limit is higher) (`movement-and-physics.md` §2) | kept as in the original: our limit uses the Move stat without the buff (D88) |
| Volleys were checked once per screen frame, and the clock restarted at each shot. So the real fire rate was up to **5 % lower** than the stat at 60 fps, up to 10 % at 30 fps | exact rate (rule 3, D87) |

## 8. Rules for our game-server

1. **ChooseClass** is accepted only if the class is a child of the current class, the level is
   ≥ 15 / 30 / 45 for its tier, and it's unlocked on the account (D53). Points are re-applied as in §2.
2. **Stat formula**: `((base + points × perPoint + 10 × (level − 1) for max health) × (1 + persistent bonus)) × (1 + buff)`.
   One health rule for all classes; the original gave 10 more after a class choice (`client-code-flows.md` §6).
3. **Fire timing** needs a time accumulator. At 20 ticks/s a reload of 3.5 means a volley every 5.7 ticks.
   Counting whole ticks would change the fire rate of many classes. Our rate is exactly the stat, so a little higher than in the
   original (§7, D87).
4. **One `Volley` message instead of one message per bullet.** The client has the same barrel data, so owner, class, level,
   origin, aim angle, bullet speed and first bullet id are enough: a body of 13 bytes for any number of barrels
   (`game-protocol.md` §5.3). One message per bullet would be about 96 bytes for an 8-barrel class.
5. **Load test target**: the worst case is Ultra/Octo Guard with maximum reload and the Agility buff: 36
   bullets/s, about 180 live bullets per tank. 20 such tanks → about 3,600 bullets in one room.
6. **View distance follows the class FOV**: Sniper ×1.08, Hard Scope ×1.17, Elite Sniper ×1.37 of the normal view
   area (`movement-and-physics.md` §8, §10). Otherwise snipers would see empty space at the screen edge.
7. **Bullet range (D62)**: a bullet ends after 5 s or at its maximum range, about the far edge of the screen. The range is 60 units ×
   the view factor of rule 6: normal 60, Sniper 65, Hard Scope 70, Elite Sniper 82. In the original single-player game a bullet
   ended when it left the screen. This also limits the number of live bullets.
8. **Balance (D62)**: the first version uses the original numbers, also the odd ones: Attacker has more damage straight ahead than both
   classes it leads to, and Double Smash can't hit straight ahead. Changes come after playtests, in `classes.json`.
9. **A bullet's speed, damage and penetration are fixed when it's fired** (D87). The original took the damage at the moment of the
   hit (§5). The server keeps these three values per bullet.
10. **Recoil as in the original** (D87): in the tick of a volley the tank's speed changes by the net push of §4. The client calculates
    the push from its barrel data, so the message needs no extra field. The server's Java code is the reference; the C# code for
    the game client is still to be written in the game (the library doesn't simulate, `csharp-client.md` §6).
11. **Drones** (D89, D90): movement as in §6.1 with the formula of `movement-and-physics.md` §10. A hit counts only when a drone enters
    a target. Speed and damage are the owner's current values; penetration is fixed when the drone appears. The small offset of each
    drone comes from a fixed table per place on the ring, not from a random number, so server and client agree.
12. **Drones after a class choice** always come one by one, one every 1 / reload seconds, also the second time.

## 9. How this fits the account-level class choice (R7)

Every 15 player levels the player unlocks one class for good (`progression.md` §4.3, D53). With the
start set (Simple + 4 tier-1 classes) 26 classes remain to be unlocked: 10 of tier 2 and 16 of tier 3. There are seven free
choices: one at the start and six at levels 15–90. They open, for example, three complete paths to tier 3 (two choices each) and one
more tier-2 class. The other classes come from the shop.
