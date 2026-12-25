# Client Code Flows: How the Original Game Works Inside

Status: **EXTRACTED** (client facts, §1–§11) plus rules for our game (§12, checked 2026-12-25, R43). Requirement R11.
Source: the C# scripts in `docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp` and the values saved
in the scenes. `File.cs:123` means line 123 of that file.

| Topic | Where |
|---|---|
| Flows: start, online connection, life, exp, stats, hits, AI | this doc |
| Screens, skins, colours, sounds, saved data, client work list | `client-assets.md` |
| Movement, bullets, collisions, camera, AI states | `movement-and-physics.md` |
| The 31 classes and drones | `tank-classes.md` |
| Message list of the original protocol | `client-protocol.md` |
| All numbers in one file | `docs/mobile-client/extracted/game-data.json`, made by `extract_game_data.py` next to it |

## 1. Main findings

1. **Online mode is switched off in the shipped version 1.5.0.** The online button, the server region setting and the
   difficulty setting are inactive in `MainScene`, and no script turns them on. The button's code and the complete
   `MultiplayerScene` still exist. So players of this version only played against AI tanks.
2. **The client decides almost everything** in online mode: hits, damage, death, exp for the killer, class and gems on
   the account. All of it moves to our server (D5).
3. **All progress is stored on the phone, unprotected** (`PlayerPrefs`): gems, skins, stat upgrades, best scores.
4. A run is lost when the player leaves: the score and gems of a life are only saved **after dying** (§4).
5. The code has bugs that we shouldn't copy (§11).

## 2. Scenes and app start

| Order | Scene | What it does |
|---|---|---|
| 0 | `PreloadedScene` | Creates the objects that live as long as the app: leaderboard login (`ALManager`), AdMob, Chartboost, Unity Ads. Then loads `MainScene` at once |
| 1 | `MainScene` | Menu, shop, settings, tutorial **and** the single-player game |
| 2 | `MultiplayerScene` | The online game |

`MainScene` starts like this:

```
FirstSave_SetUp.Awake      first run: creates all saved keys with default values
Ui_Manager.Awake           first run: server region = EU for Google Play, USA for Amazon and iOS
AIEnemies_Manager.Awake    creates and places 25 AI tanks
Shapes_Manager.Awake       creates 1,000 shapes:  60 % cube, 25 % pyramid, 15 % icosphere
Diamonds_Manager           creates 100 gems
Ui_Manager.Start           shows the selected skin, connects the buttons, "Loading" for 0.5 s
"Play"                     saves the name (max 16 characters), finds a free place, starts a life (§4)
```

The AI tanks already play behind the menu.

## 3. Going online

`Ui_Manager.PlayMultiPlayer` → `ConnectionScreen.Connect` (`ConnectionScreen.cs:83`):

```
"Connecting..." popup, the Cancel button calls Abort()
TCP connect to the region's server        failed → error popup 1
login as guest in zone "Diep"             failed → error popup 3
CLIENT.VALIDATE {STORE, VERSION "1007"}   0 → "server down" popup, 1 → "update required" popup
UDP init, and at the same time join the first room that isn't full
                                          no free room → popup 2, join failed → 4, UDP failed → 5
both done → load MultiplayerScene
MPUi_Manager.Start → Play (:151)
   find a free random place               the client chooses its own spawn position
   PlayerMovement.InitializeValues        sends CLIENT.UPGRADE, then CLIENT.RESPAWN
   MessageHandler.Begin                   sends CLIENT.JOINED {name, position, exp, skin, stars}
```

- **Odd order**: the server receives `UPGRADE` and `RESPAWN` before `JOINED`, because the same start code is used for
  the first life and for a restart.
- While playing, the client sends position 10 times, health/exp 10 times and the drone target up to 16 times per second.
- Going to the background, quitting or pressing the Android back button ends the game **at once** (`MessageHandler.cs:62`,
  `MPUi_Manager.cs:403`). Only the game-over screen survives the background. There's no reconnect.

Our flow is different: login with JWT, lobby, join ticket, WebSocket (`architecture.md`). A short background break must
not end the run, because on phones that happens often (a call, a message). Our reconnect window covers this.

## 4. One life: start, death, restart, revive

```
InitializeValues (PlayerMovement.cs:192)          start or restart
   load the 8 shop stat upgrades
   protection on: 10 s, ends at the first move or shot
   L = level of the last life (1 at the first start)
   reset: Simple tank, no buff, 0 points, level 1, exp 0
   EarnExp(total exp of level (L − 1) / 2)        → the new start level, with its skill points
Die (PlayerMovement.cs:242)
   remove drones · score = exp · effect and sound · hide the tank
   HUD fades out in 0.6 s → save gems and best score → after 1 s the game-over screen fades in (1.2 s)
```

**Start level after a death** = (old level − 1) / 2, rounded down, at least 1:

| Died at level | 5 | 10 | 15 | 20 | 30 | 31 | 45 | 50 | 60 | 70 |
|---|---|---|---|---|---|---|---|---|---|---|
| Starts again at | 2 | 4 | 7 | 9 | 14 | **15** | 22 | 24 | 29 | 34 |
| Exp kept | 5.6 | 33 | 117 | 200 | 477 | 591 | 1,691 | 2,136 | 4,364 | 5,909 |

From level 31 on, a restarted player can choose a class immediately. From level 61 on, they can choose two classes
(level 30 and higher).

| | Restart | Revive |
|---|---|---|
| How | free button | watch a video; free for players who bought "no ads" |
| Level, exp | start level from the table | **kept** |
| Class, buff, skill points | reset; points of the new level can be spent again | **kept** |
| Health, place, protection | full, new random place, 10 s | the same |
| How often | always | once, then only again after a restart |

**Leaving without dying** (`MPUi_Manager.Menu`, :313) sets score and gems of the running life to 0 without saving them.

Other rules at the game-over screen:

| Rule | Value | Code |
|---|---|---|
| Gems for watching a video | score / 1,000, at least 10, at most 40 | `MPGameOver_Gui.SetRewardNumber` |
| Full-screen ad | every 2nd death, or when 300 s passed since the last one | `MPUi_Manager.cs:565` |
| "Watch a video" popup (online only) | at the 1st, 6th, 11th … death | `MPUi_Manager.cs:489` |
| "Rate this app" popup | death at level 30 or higher, until one answer is given | `GameUi_Manager.cs:200` |

## 5. Exp and levels

`UpgradeManager.EarnExp` (:376) adds the exp and runs `LevelUp` as often as needed. What a level-up does, and the
choice of class and buff: `tank-classes.md` §2.

**The curve has steps down.** Exp per level grows evenly inside a band of ten levels, then starts low again in the next
band (`GameController.ExpPerLevel`, :402):

| Band | Exp for the first level-up | Exp for the last level-up | Total at the end |
|---|---|---|---|
| 1–9 | 5.6 | 50 | 250 |
| 10–19 | 22.7 | 227 | 1,500 |
| 20–29 | 63.6 | 636 | 5,000 |
| 30–39 | 91 | 909 | 10,000 |
| 40–49 | 182 | 1,818 | 20,000 |
| 50–59 | 273 | 2,727 | 35,000 |
| 60–69 | 455 | 4,545 | 60,000 |

Level 10 → 11 costs less than half of level 9 → 10. It feels like a small reward after each tenth level. The full table
for levels 1–70 is in `game-data.json` (`progression.levels`).

**How fast is it?** One average shape gives 35 exp and has 26 health. Without any tank kill, level 15 needs about 17
shapes, level 30 about 144, level 45 about 366 and level 70 about 1,730.

## 6. How a stat value is calculated

`StatsManager.ApplyMultipliers` (:402) calculates every stat new each time it's read:

```
1  base of the class + skill points × per-point value     (max health: + 10 per level)
2  × (1 + buff)
3  + fixed shop upgrade                                   after the buff, so the buff doesn't increase it
4  AI tanks only: × (1 − weakness)  × difficulty factor    (§9)
```

Example: Terminator with 10 Bullet Damage points, Frenzy buff and the highest shop upgrade:
(2 + 10 × 2) × 1.4 + 6 = **36.8**. Without skill points: 2 × 1.4 + 6 = 8.8, so two thirds come from the shop.

- **Max health**: a new tank has exactly its base. Simple has **60** at level 1 and 60 + 10 × (level − 1) later. After a
  class choice the code adds 10 × level instead, so the difference is always 10 health.
- If max health grows, current health keeps its **percentage**. The buff also heals by the added amount.
- **Regeneration** starts 5 s after the last damage and adds `regen %` of max health per second until full or hit again.

**Shop upgrades** (`UpgradeStats.cs`), bought with gems and permanent:

| Level | Price | Health | Heal | Body dmg | Bullet speed | Bullet dmg | Reload | Move | Penetration |
|---|---|---|---|---|---|---|---|---|---|
| 1 | 100 | +10 | +0.3 | +2 | +0.5 | +1 | +0.1 | +0.3 | +0.1 |
| 2 | 225 | +20 | +0.7 | +6 | +1.2 | +2.5 | +0.2 | +0.7 | +0.3 |
| 3 | 400 | +35 | +1.2 | +10 | +2 | +4 | +0.3 | +1.2 | +0.5 |
| 4 | 600 | +60 | +2 | +15 | +3 | +6 | +0.4 | +2 | +0.75 |

One stat costs 1,325 gems, all eight 10,600. The **stars** shown over a tank come from the sum of these levels: 1–15 one star,
16–31 two, 32 (everything) three.

## 7. Hits in online mode

The **client that shoots** finds the hit and sends its damage. The **client that is hit** decides its own death. The server
passes messages on, counts the penetration, and owns shapes and gems. (The server's code isn't available; its part is
concluded from the messages.)

**Bullet hits a tank** (`BulletLogic.cs:162`, `MultiplayerController.cs:219`):

```
shooter    own bullet touches tank B  →  CLIENT.SHOOT_ENEMY {B, damage, bullet, direction}
server     → SERVER.RECEIVE.DAMAGE to all;  if the bullet's penetration is used up → SERVER.DISABLE.BULLET
tank B     protected or dead → ignores it
           push 3 in the bullet direction, health − damage, red flash, regeneration stops for 5 s
           health 0 → CLIENT.DIED {killer, exp = 25 % of (own exp + 10)}
server     → SERVER.ENEMY.DIED to all,  SERVER.USER.EARN.EXP to the killer
others     tank B flashes red; its health bar changes with the next 10/s update
```

| Event | What differs |
|---|---|
| Bullet hits a **shape** | `HIT_SHAPE {damage, bullet}` → the server keeps the health and answers with the new percentage, or a new place and exp for the player |
| Tank hits a **shape** | the same with bullet −1; the tank loses 3 health locally. If it dies from that: killer −1, exp 0 |
| Two **tanks** touch | each client reports its own body damage to the other, so both take damage (push 3) |
| Bullet meets an **enemy bullet or drone** | `BULLET_HIT_BULLET {a, b}`; the server compares the penetration values |
| Bullet or tank touches a **gem** | `HIT_DIAMOND` → `USER.GOT.DIAMOND` (+1) and a new place for the gem |

Consequences:
- The shooter's bullet **doesn't stop by itself** online. It waits for `DISABLE.BULLET`, so with delay it flies through the
  target and can hit a second one.
- A modified client can send any damage and can simply never die.
- Other players' shots are **silent**: only the cannon animation plays.

## 8. Objects outside the screen are switched off

`ShapeEnabler`, `MPShapeEnabler` and `DiamondEnabler` turn the collider and the movement of a shape or gem **on only
while the own camera sees it**. This saves phone performance, but it has side effects:
- Bullets pass through shapes that the shooter can't see.
- The search for a free spawn place doesn't notice shapes off the screen, so a tank can appear on top of one.
- The search also ignores gems, bullets and drones (layer mask 9–11: shapes, player, enemies).

On our server every object always exists. The free-place check must use the complete room grid.

## 9. AI tanks behind the scenes

The visible behaviour (states, distances, angles) is in `movement-and-physics.md` §9. This is the hidden part.

**Who is active**: once per second the game sorts the AI tanks by distance. Active are all within 30 u, and the nearest 5
within 50 u (`GameController.cs:443`). The others don't move or fight; they run "auto farm":

```
every second:   5 %  → "dies" and starts again somewhere else
                else → random exp: 25 % nothing · 25 % 0–25 · 25 % 25–100 · 20 % 100–250 · 5 % 250–500
```

That's about 70 exp per second with an average life of 20 s. The names and scores in the top-10 list come from this.

**Start level has a bug** (`AIMovement.cs:229`). The code takes the player's level **plus** a random value that already
contains the player's level, so it aims at twice the level (92 %: 2 × level − 10 … + 9, 8 %: even higher). But `EarnExp` refuses
everything from player level + 10 on (:378), and then the AI tank starts at level 1:

| Player level | AI tanks starting at level 1 | The others |
|---|---|---|
| 1 | 59 % | 2–10 |
| 10 | 54 % | 10–19 |
| 15 | 77 % | 20–24 |
| 20–59 | **100 %** | – |
| 60 and more | 0 % | all at level **70** |

**Hidden strength** (`StatsManager.SetPenalty`, :460):

| Situation | Factor on all stats |
|---|---|
| AI level 1 → 30 | from about 28 % up to 100 % |
| After the player reached level 50 | from 100 % up to 125 % within 300 s |
| Difficulty (Beginner / Intermediate / Ranked) | × 0.75 / × 1 / × 1.25. New installs always use Ranked |
| Shop upgrades | random level 0–4 per stat (Ranked), 0–2 (Intermediate), none (Beginner) |

40 % of the AI tanks wear a random skin. The rest have the default body in one of 10 colours. The 95 names in
`GameValues_Manager.Names` include politicians; write a new list for our bots.

## 10. Scores and leaderboard

- Score = exp, without decimals. Shown as `950`, `1.5k`, `2.3m` (`PrettyScore`).
- The list at the side shows the top 10 of the room, sorted once per second by the client itself. Your own name is only
  in it if you are in the top 10.
- Best scores are saved separately for Beginner, Intermediate, Ranked and online. Only the **Ranked** (single-player)
  score goes to the Google/Apple leaderboard. The achievement list is empty.

## 11. Bugs in the client

| # | Bug | Code | What we do |
|---|---|---|---|
| 1 | **Test keys work in the released game**: with a keyboard or emulator L = +1 level, M = maximum level, O = die, F = auto fire | `UpgradeManager.cs:89`, `PlayerMovement.cs:63` | remove them; the server ignores the client's level anyway |
| 2 | **Hats can be charged twice**: at start, the saved state is loaded for classic and legendary skins, but not for hats (legendary is loaded two times). A bought hat looks locked again and costs the price again | `PlayerPrefs_Players.PlayersLoad_Status` | ownership lives on the server |
| 3 | AI start level (§9) | `AIMovement.cs:229` | bots get a planned level |
| 4 | AI spends points on Penetration depending on its Movement points | `UpgradeManager.cs:715` | not copied |
| 5 | Collecting a gem plays the "select" sound; `Consumable.ogg` is never heard | `Audio_Manager.Consumable` | fix in the client |
| 6 | "Later" in the rating popup means never | `GameUi_Manager.cs:223` | new popup |
| 7 | Bullet ids are made by joining user id and counter as text: two players can get the same id, and long sessions crash | `GameController.cs:140` | ids come from the server |
| 8 | Hexa Guard can't be chosen | `tank-classes.md` §7 | fixed in our data |
| 9 | **Bullet end floods the server**: after 5 s, an own bullet in multiplayer isn't hidden, but sends `CLIENT.DISABLE_BULLET` again in every frame until the server answers. That's about 6 messages per bullet at 60 fps and 100 ms ping | `BulletMovement.cs:42` | the server ends bullets itself |
| 10 | **Agility gives only about half its top speed** (+20–27 % instead of +40 % for most classes): the speed limit isn't recalculated when a buff is chosen | `StatsManager.cs:184`, `:386` | kept on purpose: our limit leaves out the buff (D88) |
| 11 | **Drones attack without firing**: if a drone tank dies while firing, the flag "firing" stays on. The next time the player chooses a drone class, the drones fly ahead until the player fires and releases once | `MobGeneratingManager.Stop`, `PlayerMovement.StopShooting` | the server uses only the current fire button |
| 12 | **Second start of drones**: when a drone class starts again in the same session, the old drones appear all together, and then each one jumps back to the ring once | `MobGeneratingManager.cs:70`, `:190` | one rule for every start |

## 12. Rules for our game

1. **Health**: one rule for all classes, `base + 10 × (level − 1)`. Simple starts with 60 as in the original, and the odd
   extra 10 after a class choice disappears.
2. **Respawn level** = max(start level, floor((level − 1) / 2)), calculated by the server. The start level of a room is 1, in
   Guild War and Guild Clash 15 (`game-modes.md` §9, §12); after the end of a match the next life starts at the start level.
3. **Exp and gems are saved for every ending of a life**: death, leaving, disconnect, server stop. The result event
   (`ResultRecorded`) is written when the life ends, whatever the reason.
4. **Order of the bonuses**: ours is a percentage on class base + skill points, before the buff (`progression.md` §4.2), not the fixed
   amount after the buff. The example in §6 shows why.
5. **Spawn check** on the server with all shapes, gems and tanks of the room (and the walls in Maze), not only the visible ones.
   Mines don't count. After many tries the tanks don't count either, so a place is always found (`SpawnSystem.tankPlace`).
6. **Hit results come from the server.** The client may show its own bullet hitting at once (effect only). Damage, death and
   exp wait for the server.
7. **Exp curve**: keep the original with its steps. It's proven and gives fast progress at the start.
8. **No revive and no ads in version 1** (D64). A revive is strong, because it keeps everything. If it comes later: for red gems, once
   per life, never in match or guild modes.
