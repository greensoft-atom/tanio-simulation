# Movement and Physics: Client Analysis

Status: **EXTRACTED** (client facts, §1–§9) plus rules for our server (§10, checked 2026-12-25, R43). Source: C# scripts in
`docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp`, and the values saved in the
scenes, prefabs and `ProjectSettings`. Requirements R10 and R20 (second check against the client, 2026-12-20: all values were
correct; recoil, the Agility bug, frame-rate effects and the multiplayer hit flow were added). Classes, barrels and firepower:
`tank-classes.md`.

Units: 1 u = 1 Unity unit. The game is flat: x = right, z = up on the screen. All angles are clockwise, 0° = up.

## 1. World settings

| Setting | Single-player | Multiplayer | Source |
|---|---|---|---|
| Map size | 500 × 500 | 400 × 400 | `GameValues_Manager.floorSize` |
| Area where a tank's centre can be | ±249 | ±199 | floor edge − 1 |
| Shapes | 1,000 (1 per 250 u²) | sent by the server, number unknown | `Shapes_Manager.startShapes` |
| Gems | 100 | sent by the server | `Diamonds_Manager.startDiamond` |
| AI tanks | 25 | none | `AIEnemies_Manager.enemyNumber` |
| Physics step | 0.06 s (16.7 per second) | same | `TimeManager`, Fixed Timestep |
| Gravity on game objects | off | off | all rigidbodies |

**Nothing in the arena is solid.** Every collider on tanks, bullets, drones, shapes and gems is a trigger: objects
pass through each other, and the code reacts once at the moment they **start** to touch. Staying in contact does no
more damage; leaving and touching again does.

| Object | Collision shape | Size |
|---|---|---|
| Tank | circle | radius = 2 × tank scale (1.0 at level 1, 2.0 from level 47) |
| Bullet | circle | radius = 0.5 × bullet scale × tank scale |
| Drone (triangle / square) | circle / box | radius 0.9 × tank scale / side 1.44 × tank scale. Other players' drones had a box with side 1.8 × tank scale for both types on your screen, so your bullets hit them a little more easily |
| Cube, Pyramid | box, not rotated (only the picture rotates) | 2 × 2 |
| IcoSphere | box, not rotated | 3 × 3 |
| Gem | box, rotates | 2 × 2 |

## 2. Tank movement

**Input** (`Joystick`, `CustomJoystick`): a touch on the left half of the screen moves, a touch on the right half aims
and fires. The move stick gives a direction and a strength from 0 to 1. The aim stick gives only an angle; the tank
turns to it **immediately** and fires as long as the stick is held. Aiming and moving are independent.

**Every physics step** (`PlayerMovement.FixedUpdate`):

```
force    = direction × strength × Move stat          (mass 1, drag 2)
velocity = (velocity + force × 0.06) × 0.88          (Unity applies the drag this way)
limit    : |velocity| ≤ (Move stat + recoil value) / 2
border   : position is clamped, and the velocity toward the border becomes 0
```

| Result | Value |
|---|---|
| Top speed | **0.44 × Move stat**: Simple 11.0 u/s, with 10 points 15.4 u/s |
| Starting | 63 % of top speed after 0.47 s, 90 % after 1.1 s |
| Stopping | the same curve: the tank slides for about 5 u from 11 u/s |
| Push from a hit or from recoil | added directly to the velocity (a push of 3 = +3 u/s) and fades by the same curve |

- **Recoil** pushes the tank at every volley, usually backward, so firing backward makes it faster: Big Gun and Double Smash up to
  4.4 / 5.0 u/s, most other classes up to about 2 u/s. Back Track, BigDefender, Triple Guard and Panta Guard are pushed slightly
  **forward**. Table per class: `tank-classes.md` §4. The limit above is a little higher than the top speed to leave room for this.
- **Client bug, speed limit**: the limit is recalculated only when the class or the Movement points change, not when the buff
  is chosen. So the Agility buff (+40 % move) raised the top speed by only about 20–27 % (Big Gun and Double Smash 31–40 %,
  their limit is higher); the acceleration got the full 40 %. We keep this effect (D88).
- **Order inside one physics step**: the code first limits the speed, then Unity adds the force and the pushes and applies the drag.
  So the speed can be a little over the limit after a push; the next step cuts it again.
- **Spawn protection**: 10 s without damage and pushes. It ends as soon as the player moves or fires.
- **Health** comes back only after 5 s without damage, then continuously until full.

## 3. Bullets

| Phase | Rule | Code |
|---|---|---|
| Fire | all barrels at once, if 1 / Reload seconds have passed since the last volley. Checked once per screen frame, so the real rate is up to 5 % lower at 60 fps (`tank-classes.md` §7) | `ShootManager.Shoot` |
| Start | at the barrel end, in the barrel's direction. The tank's own speed is **not** added. Size = the barrel's scale | `BulletPoolManager.Trigger` |
| Stats | speed and penetration of the moment of the shot; damage of the moment of the hit | `BulletMovement.Init`, `BulletLogic` |
| Flight | straight. Starts at speed + 10 and slows evenly to the Bullet Speed stat in 0.83 s | `BulletMovement.NextMove` |
| End | after 5 s, or when its penetration is used up. The map border doesn't stop it | `BulletMovement`, `BulletLogic` |
| Single-player only | it also ends when it leaves the player's screen | `BulletMovement_Singleplayer` |

Distance after t seconds, with v = Bullet Speed:

```
t ≤ 0.833 :  (v + 10) × t − 6 × t²
t > 0.833 :  v × t + 4.17
```

**Multiplayer**: the shooter's client simulated its own bullets and sent every hit. Other clients only showed
a copy that flies by the same formula (`BulletMovement_Multiplayer`, `MultiplayerBulletPoolManager`).

- The copies have no hit logic. Only the shooter's client found hits, with its own bullet against the copies on its screen.
- For hits on other players, shapes and their bullets, the client counted **no penetration**. It only reported the hit
  (`CLIENT.SHOOT_ENEMY`, `HIT_SHAPE`, `BULLET_HIT_BULLET`) and let the bullet fly on until `SERVER.DISABLE.BULLET` came. That old
  server code isn't available, so the penetration costs in §4 come from the single-player code.
- The player who was hit calculated their own damage and death (`Receive_ReceiveDamage`) and told the server who killed them.
- After 5 s the client sent `CLIENT.DISABLE_BULLET` in every frame until the server answered (`client-code-flows.md` §11, bug 9).

Both pool managers reuse bullet objects instead of creating new ones. To find a free one they search the whole
list on every shot, which gets slow with hundreds of bullets. The new client should keep a list of free bullets.

## 4. What happens on contact

| Contact | Effect |
|---|---|
| Bullet → enemy tank | tank loses Bullet Damage, push 3; costs the bullet 3 penetration |
| Bullet → shape | shape loses Bullet Damage (decimals are cut off); costs 1.5 penetration |
| Bullet → enemy bullet or drone | each pays the other's full penetration. The weaker one disappears, the stronger continues; if equal, both disappear |
| Bullet → gem | **the shooter collects the gem**; the bullet continues |
| Drone → anything | the same as a bullet |
| Tank ↔ enemy tank | both lose the other's Body Damage. Push 10 in single-player, 3 in multiplayer |
| Tank → shape | shape loses Body Damage; the tank loses 3 health, push 10 |
| Tank → gem | +1 gem |

**Exp for a kill**: 25 % of (victim's exp + 10). In single-player, a kill by ramming gave 100 %; in multiplayer it
was 25 % too.

## 5. Drones

Each drone moves toward a target point (`MobMovement`): in every frame it covers `Bullet Speed × 0.1 × frame time` of the
remaining distance. So the distance halves every 6.9 / Bullet Speed seconds (Soultaker 0.87 s, with 10 Bullet Speed points
0.53 s). It moves fast when far away and slowly near the target.

| State | Target point (relative to the tank) | Picture |
|---|---|---|
| Not firing | its own fixed place on a ring of radius 9 × scale² | spins 180° per second |
| Firing | 22.5 × scale ahead in the aim direction, plus a small fixed random offset per drone | points at the target |

Positions are relative to the tank, so the whole group moves with it. Numbers, damage and respawn: `tank-classes.md` §6.

## 6. Shapes and gems

| | Single-player | Multiplayer |
|---|---|---|
| Shape movement | slow drift, up to 0.7 u/s in a random direction, changed every 1–100 s | **none**, they only rotate on the spot |
| When hit or touched | moves away faster (up to 5 u/s, about 3 s) | nothing |
| Gem movement | drift up to 1.4 u/s; pushed away by shapes and AI tanks | none |
| After being destroyed or collected | at once at a new random place with full health | the server sends the new place |

Rotation is only visual: shapes 10–50° and gems 40–80° per second.

**Free place for spawning** (a new random place is tried until this area is empty): shapes and gems 6 × 6 u,
player and AI tanks 10 × 10 u. AI tanks also spawn at least 45 u from the player. The check only notices tanks, and shapes
that are **on the screen** at that moment: shapes and gems outside the screen are switched off (`client-code-flows.md` §8).

## 7. How other players move on the screen

| Transition | Original values | Where |
|---|---|---|
| Position and turn of remote tanks | an update every 0.1 s; each starts a linear 0.3 s slide to the new place | `MultiplayerEnemyMovement` |
| Cannon when firing | 20 % shorter in 0.1 s and back in 0.1 s; restarted at most every 0.1 s | `ShootManager.CanonsAnim` |
| Tank when hit | turns red in 0.1 s and back in 0.1 s | `DamageTween` |
| Camera follows the player | each second it covers about 4 × the remaining distance, so it trails 2–3 u at full speed | `SmoothCameraFollow` |
| Camera angle after a class change | 0.3 s | `IncreaseFieldOfView` |
| Protection text | fades out in 0.5 s | `Protection_Manager` |
| Body while moving | three types by skin: the whole tank turns, only the cannon turns, or the body rolls like a ball | `RotateType` |

The 0.3 s slide means other tanks were shown roughly **0.3 s late**, plus the network delay. That's a lot for aiming. Our
protocol sends 20 updates per second and shows others 0.1 s behind.

## 8. Camera: what a player can see

The game is landscape only. The camera is 30 u high, 20 u behind the tank, tilted 60° down, and **doesn't turn with
the tank**. The visible area is therefore a trapezoid with more view ahead (up on the screen) than behind. Values for
the height of the tanks:

| Screen | Ahead | Behind | Left/right at the top edge | Left/right at the bottom edge | Farthest corner |
|---|---|---|---|---|---|
| 16:9, normal class (60°) | 29 | 20 | ±50 | ±25 | 57 |
| 19.5:9 phone, normal class | 29 | 20 | ±61 | ±30 | 67 |
| 19.5:9, Sniper (62.5°) | 31 | 21 | ±65 | ±32 | 72 |
| 19.5:9, Hard Scope (65°) | 34 | 21 | ±71 | ±33 | 78 |
| 19.5:9, Elite Sniper (70°) | 40 | 22 | ±82 | ±35 | 92 |

Wider phones see more to the sides. That's an advantage which the original didn't limit.

## 9. AI tanks (useful for server bots)

`AIMovement` is a simple, good pattern for our bots (D47, rules in `game-modes.md` §5). Once per second the AI looks for targets within
30 u, and tanks come before shapes:

| State | When | Movement | Fires |
|---|---|---|---|
| NORMAL | no target | wanders: turns 0, 20, 50 or 100° per second, new choice every second | no |
| FARM | a shape is near | goes straight to it at half speed. From 10 u it circles slowly (20 % speed), under 6 u it backs away | yes |
| HUNT | a tank is near | see below | yes |
| RUN | a tank is near and own health is under 20 or under 1/8 | away from the enemy, with a random angle that grows with distance (±20° to ±80°), every 0.5 s | yes, backward |

HUNT direction, measured from the direct line to the enemy. A new angle is chosen every 0.5–4 s:

| Distance | over 15 u | 12–15 u | 8–12 u | 6–8 u | under 6 u |
|---|---|---|---|---|---|
| Angle | −10 to 10° (approach) | 30–50° | 60–90° | 90–130° (circle) | 120° (back away) |

- The aim turns at 300° per second to the enemy's current position. It doesn't aim ahead of a moving enemy, so it's
  beatable.
- Within 5 u of the border it turns back to the inside.
- With drones it attacks for 2 s, then calls them back for 1 s.
- Skill points, class and buff are chosen at random.
- **Our bots** (D129, D130, `realtime-and-rooms.md` §8) follow this table with these additions: a bot sees only what a player at
  its place would see (the view box of its class); it never aims at a tank with spawn protection or without a connection; HUNT
  chooses a new angle at once when the distance band changes, and a band changes only 1 u beyond its border (no zigzag at the
  edge); a bot with the plan BODY drives at the enemy (±10°) at every distance, to ram it. RUN's angle grows from ±20° next to
  the enemy to ±80° at 30 u.

**Not to copy**: AI tanks far from the player don't play. They get random exp and have a 5 % chance to "die"
every second. Their stats are also changed secretly (75 % weaker at low level, 25 % stronger later, and ×1.25 in general).
Their start level has a bug, too. Details: `client-code-flows.md` §9.

## 10. Rules for our server and the new client

The server's Java code of these rules is built and is the reference: `Motion` (rules 1 and 19), `WeaponSystem` (recoil, rule 10),
`ProjectileSystem` (bullets and drones, rules 2, 12, 15; the distance in `BattleRules`) in `backend/game-server` and
`backend/tanio-game`. The C# code of the game client for its prediction (movement, recoil, bullets, drones, walls) is **still
to be written in the game**: the C# library only reads and writes the messages and doesn't simulate (`csharp-client.md` §6).

1. **Tank movement**, per tick of 0.05 s, the same code in Java and C# (C#: still to write, above) so the client can predict its
   own tank:

   ```
   target   = direction × strength × 0.44 × Move stat
   velocity = target + (velocity − target) × 0.899        (0.899 = 0.88 ^ (0.05 / 0.06))
   limit    : |velocity| ≤ (Move stat without buff + recoil value) / 2
   position = position + velocity × 0.05, then clamp to the border
   ```

   A numeric check against Unity's steps gives the same speed and 28.1 instead of 28.2 u after 3 s from standstill.
   "Move stat" is the current final value with buff and bonuses. Only the limit leaves out the buff, but not the bonuses (D88).
2. **Bullets** use the distance formula of §3 from their start tick, not step-by-step speed. Then server and client
   agree exactly, whatever the frame rate.
3. **Swept collision**: the fastest bullets move about 2 u per tick, more than their own size. The server must test
   the whole line between two ticks, not only the end point. Otherwise bullets jump over each other.
4. **Touch start only**: the server remembers which pairs are touching, so damage happens once per contact (§1).
5. **Shapes and gems stand still**, as in the original multiplayer. They cost no traffic until they change.
6. **View area as a box, not a circle.** An entity is sent when it's inside left/right ±66, ahead 34, behind 25, and
   removed 6 u farther out. This covers a 19.5:9 phone. A circle that covers the same corners would be twice as large and
   would send about twice as many entities. Scale the box for Sniper ×1.08, Hard Scope ×1.17, Elite Sniper ×1.37. Wider
   screens than 19.5:9 get no extra view.
7. **Ramming** uses the multiplayer values: push 3, 25 % exp.
8. **Damage isn't cut to whole numbers** against shapes; that was a side effect of the client code.
9. **Bots** use the state table of §9 with normal, honest stats (`game-modes.md` §5).
10. **Recoil**: in the tick of a volley, velocity += the net push of the class (`tank-classes.md` §4), before the limit.
11. **One hit shape per object for everybody**: the server uses the sizes of §1 for the own player's objects, also for other players'
    drones.
12. **Drones** (D89, D90): position relative to the tank, per tick of 0.05 s, on the server and on every client:

    ```
    target   = firing ? 22.5 × scale × aim direction + 1.5 × scale × offset[i] : 9 × scale² × place[i]
    position = target + (position − target) × e^(−0.005 × Bullet Speed)
    ```

    A client with a higher frame rate uses `e^(−0.1 × Bullet Speed × frame time)`. An error halves every 0.5–0.9 s, so
    positions can't drift apart: in a simulation at 60 fps the difference was at most about 0.5 u.
13. **Order in a tick** (D121): weapons before movement. A volley starts at the tank's position before this tick's move, rounded
    as in the protocol; the barrel offsets are turned with the aim: right = (cos a, −sin a), ahead = (sin a, cos a), × scale.
14. **Fire clock** (D87, D121): fire while `clock ≥ period − 1e-9`, then `clock −= period`; afterwards `clock += 0.05`. Without
    firing the clock grows up to the period. The tolerance matters: twenty sums of 0.05 aren't exactly 1.0, and a reload of 0.5 s
    would fire one tick late.
15. **End of a bullet**: at an age of 5 s, or one tick after its distance reached the range. In that tick it stays at the range
    and can still hit.
16. **Drone places**: place i of n lies at i × 360°/n clockwise from up, so its direction is (sin, cos). The offsets of rule 12
    aren't turned with the aim. A drone class gets its first drone one reload after the life starts, then one per reload; a
    destroyed drone comes back one reload later at its place.
17. **Hit shapes and contact order**: a square drone counts as a circle of the same area (r = side / √π). Circle against circle
    uses the relative motion of the tick; a circle against a shape or gem is tested as a line against the box grown by the
    radius. Contacts are handled in a fixed order: bullets by slot, drones by (tank, place), bodies by tank id, inside each group
    by the time of first touch; each pair once.
18. **Protection, push and credit**: a protected tank takes no damage and no push; a bullet or drone that hits it still pays its
    cost, and a body contact with it does nothing to either side. A push goes away from the hitter's centre. When two tanks ram,
    both damages are applied first, then deaths are resolved. Kills, exp and gems go only to the life that fired, so a bullet of
    an ended life gives no credit.
19. **Walls** (Maze, D177): after the move of rule 1 and before the border clamp, the tank's circle is pushed out of the wall
    cells it overlaps. The same code in Java and C# (C#: still to write); `Motion.pushOutOfWalls` is the reference, line by line:

    ```
    two passes; each pass: rows rowOf(z + r) … rowOf(z − r), in each the columns colOf(x − r) … colOf(x + r), at the pass start
    for a wall cell (minX, minZ, maxX, maxZ):
      skip it if the centre is beyond a side and the cell behind that side is a wall too   (no corners at the joins of a wall)
      d² = (x − clamp(x, minX, maxX))² + (z − clamp(z, minZ, maxZ))²;  nothing if d² ≥ r²
      d² > 0:  n = (centre − nearest point) / d,  depth = r − d
      d² = 0 (the centre in the cell or on its side): n = the nearest side whose cell behind is open, in the order left, right,
               bottom, top at a tie, depth = its distance + r; no open side: back to the place before the move, velocity 0
      centre += n × depth;  if velocity · n < 0: velocity −= n × (velocity · n)            (no speed into the wall)
    ```

    colOf(x) = ⌊(x + half) / cell⌋, rowOf(z) = ⌊(half − z) / cell⌋ (row 0 at the top). A tank slides along a wall in every direction;
    a tank moves at most about 1.1 u per tick, so its centre never gets into a wall. Bullets and drones are tested as lines: a
    move that touches a wall cell ends them. The server sends the place after the move in `BulletEnd`, up to one tick of flight
    inside the wall; the client knows the walls and may end the picture at the wall.

## 11. Guide to the files

| File | Content | Relevant for the server |
|---|---|---|
| `BulletMovement.cs` | flight formula, 5 s life | yes |
| `BulletMovement_Singleplayer.cs` | starts own bullets, ends them off-screen | partly |
| `BulletMovement_Multiplayer.cs` | flight of remote bullets | no (client display) |
| `BulletMovement_Shop.cs`, `ShootManager_Shop.cs` | demo tank in the shop: speed 1.5, 3 s life, one shot per 1.2 s | no |
| `BulletLogic.cs` | hits, penetration, exp | yes |
| `BulletInfo.cs`, `CannonInfo.cs` | containers for object references | no |
| `BulletPoolManager.cs`, `MultiplayerBulletPoolManager.cs` | reuse of bullet objects, bullet size and start | only start and size |
| `CannonType.cs` | normal, none, drones | yes |
| `ShootManager.cs` | volley timing, recoil, cannon animation | yes |
| `GameController.cs` | class list, exp curve, buffs, bullet ids, AI activation, top-10 list (every second) | yes |
| `Joystick.cs`, `CustomJoystick.cs` | touch input | input format only |
| `ScreenShotsManager.cs` | developer tool for store screenshots | **no gameplay content** |
| `PlayerMovement.cs`, `StatsManager.cs` | own tank: movement, health, protection, respawn | yes |
| `TriggerDetection.cs` | ramming, touching shapes, gems | yes |
| `MobMovement.cs`, `MobGeneratingManager*.cs` | drones | yes |
| `ShapeLogic.cs`, `DiamondLogic.cs` / `MPShapeLogic.cs`, `MPDiamondLogic.cs` | shapes and gems, single-player / multiplayer | multiplayer versions |
| `MultiplayerEnemyMovement.cs`, `SmoothCameraFollow.cs` | display of others, camera | view area only |
| `AIMovement.cs`, `AIEnemies_Manager.cs` | AI tanks | for bots |
