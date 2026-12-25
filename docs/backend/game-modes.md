# Game Modes

Status: **v4.1** (2026-12-25, R43), all eight modes built. Implements D20, D26 (no Sandbox), D40 (guild modes), D47 (order,
bots), D142 (2 Teams in detail, §6; built in step 3c, D150), D162 (4 Teams, §7; built in step 4d, D170), D163 (match rooms and
Domination, §8; built in step 4e, D171), D165 (Guild War rooms, §9; built in step 4g, D174; the rule set `DOMINATION` in step
5c, D183) and D166 (Tag, §10; built in step 4h, D176; Maze, §11, D177; Guild Clash rooms, §12, D178).
Mode rules are data (`gamedata/modes/*.json`) plus a `GameMode` class in game-server (some modes share one, §2). Numbers are
starting values, tuned by playtests.

## 1. Mode list

| Mode | Teams | Players / room | Map | Win / end | Respawn | Rewards |
|---|---|---|---|---|---|---|
| **FFA** | none | 20 | 400 × 400 open | endless; your life ends on death | yes (new life, about half the level like the original client, `progression.md` §2.1) | yes |
| **2 Teams** | 2 (Blue, Red) | 20 (10 + 10) | 400 × 400, bases in 2 corners | endless; per-life score | yes, in the team base | yes |
| **4 Teams** | 4 (Blue, Red, Green, Purple) | 24 (4 × 6) | 480 × 480, base in each corner | endless | yes, in the team base | yes |
| **Tag** | 2 | 20 | 400 × 400 | a match: ends when one team holds all players, or after 10 min (larger team wins) | a killed player respawns **in the killer's team** | yes, plus a win bonus |
| **Maze** | none | 16 | 320 × 320, a grid of walls (§11) | endless | yes | yes |
| **Domination** | 2 | 20 | 480 × 480, 4 dominators | a match: a team controlling all 4 dominators for 60 s, or holding the most at 15 min | yes, in the team base | yes, plus a win bonus |
| **Guild War** | 2 guilds | 10 (5 + 5), up to 20 (10 + 10) in challenges and tournaments | 400 × 400, a base per guild | a match: first to 30 kills (10 v 10: 60), or the most kills at 10 min, then 2 min overtime; or the rule set `DOMINATION` in challenges and tournaments (§9) | yes, after 5 s, in the guild's base | yes, plus guild rewards |
| **Guild Clash** | 3 or 4 guilds | 20 (4 × 5) | 480 × 480, a base per guild, 1 dominator in the centre | a match: first to 100 points or 10 min | yes, in the guild's base | yes, plus guild rewards |

Guild War and Guild Clash are **closed** matches: each side is one guild's squad. Ranked wars, challenges,
tournaments and the other contests are described in `guild-battles.md`.

Team bases (2/4 Teams, Domination, guild modes): a safe zone. Enemies inside take heavy damage per second (base
defense), and players regenerate quickly. No friendly fire in any team mode.

Dominator: a stationary high-HP turret. When destroyed, it switches to the team that dealt the most
damage in the last 10 s and respawns at full HP for that team, shooting at enemies.

## 2. Mode engine in game-server

```java
interface GameMode {                              // mode/GameMode, as built
    Mode mode();
    boolean enemies(int tankA, int tankB);        // friendly fire: things of two tanks hurt each other only if true
    void step(World world);                       // the mode's step of every tick: dominators, tags, points
    List<ModeTank> newTanks();                    // tanks of the mode itself: the dominators (default: none)
    void tankHit(Tank victim, Tank attacker, double amount);    // damage by a team, for the dominators (default: nothing)
    boolean keepsAlive(Tank victim, Tank killer);               // a dominator changes hands instead of dying (default: false)
    static GameMode of(Mode mode, World world, int starters, RuleSet ruleSet);   // the class of a mode, below
}
```

| Class | Modes |
|---|---|
| `FfaMode` | FFA and Maze (the walls are in the world, `World.walls`) |
| `TeamsMode` | 2 Teams and 4 Teams |
| `TagMode`, `DominationMode`, `GuildWarMode`, `GuildClashMode` | one mode each; `DominationMode` also plays Guild War by the rule set `DOMINATION` |

The team of a new tank is chosen by the room at the reservation (`Room.teamFor`), the spawn place by `sim/SpawnSystem`; base
defense is `sim/BaseSystem`. The four match modes also implement `MatchGoal` (`winnerNow`, `winnerAtTime`, `score`, `goal`,
`place`, `overtime`), and `match/Match` keeps the phases and the books (§8).

- Equipment (`economy-and-shop.md` §4.1) works in every mode (D58), except in contests with equal stats. Mines and
  camouflage respect teams: teammates see them, enemies don't.
- Endless modes (FFA, Teams, Maze) report a **life result** per life.
- Match modes (Tag, Domination, Guild War, Guild Clash) also report a **match result** (team, win/loss, duration, guildId
  per participant) when the match ends. Team results feed guild exp and treasury (`guild.md` §3). An open match room (Tag,
  Domination) then starts a new match after a 15 s intermission; a guild room (Guild War, Guild Clash) closes after its end
  screen (§9).
- Maze walls are a static grid of the mode file: tanks are pushed out of them, shots end at them. The game-server sends
  the grid in the Welcome packet, so a new layout needs no new client (§11, D177).

## 3. Capacity mix at 2,000 CCU (planning assumption)

| Mode | Share | Players | Rooms |
|---|---|---|---|
| FFA | 46 % | 920 | ~52 |
| 2 Teams | 14 % | 280 | ~16 |
| 4 Teams | 10 % | 200 | ~10 |
| Tag | 8 % | 160 | ~9 |
| Maze | 7 % | 140 | ~10 |
| Domination | 7 % | 140 | ~8 |
| Guild War | 5 % | 100 | ~10 |
| Guild Clash | 3 % | 60 | ~3 |
| **Total** | | **2,000** | **~118** → capacity 2 nodes × 72 rooms |

A 32-guild tournament adds up to 16 rooms for a short time (~134 in total).

This is the mix at full size. At the start, fewer modes are open (§4).

## 4. Which modes open when (D47)

Every open mode divides the players. With too many modes, all rooms are half empty. So the modes open in steps:

| Step | Open modes | When **(default)** |
|---|---|---|
| 1 | FFA, 2 Teams | first public test, end of Phase 3 |
| 2 | + 4 Teams, Domination, Guild War | Phase 4, from about 300 players online at peak time |
| 3 | + Tag, Maze, Guild Clash | from about 800 players online at peak time |

- An admin switches a mode on or off while the game runs (`/admin/lobby`, mode toggles). Running rooms finish normally.
- Bots don't count as players in these numbers.
- Guild War can have opening hours at first (for example 2 × 2 h per day), so that guilds meet each other.
- Leaderboard **seasons** last 4 weeks and change on Monday at 00:00 of the game day zone.

## 5. Bots in rooms with few players (D47)

A new player who lands in an empty room has nothing to do and will probably leave for good. So bots fill the room until humans
arrive.

| Rule | Value **(default)** |
|---|---|
| Modes | FFA, 2 Teams and 4 Teams (`bots.allowed` in the mode file). Never in Maze, match modes, guild modes or contests |
| Number | a room with at least 1 human is filled up to **8 tanks**. A room without humans has no bots |
| When humans join | a bot that dies doesn't come back while the room has 8 or more tanks. So bots normally don't disappear in front of a player. A room has at most `seats` (20; 4 Teams 24) tanks: if a human joins a full room, the bot with the lowest level leaves at once (D129) |
| 2 Teams | a new bot goes to the smaller team |
| Strength | the same rules as a player: starts at level 1, earns exp, same damage and speed. No hidden help, no persistent bonus, no equipment |
| Behaviour | the state table in `movement-and-physics.md` §9 |
| Marking | a small robot icon next to the name. Players should know it |
| Reward for killing a bot | half the battle exp (`exp.botKillShare`, `game-data.md` §3.3); player exp only through `earned` (D117); counts for quests, but not on the kills board |
| Boards | bots appear in the top 10 inside the room, never in ranking-service |

A bot is a tank inside the game-server whose `BotBrain` sets the same input as a client (built in step 2c, D129). The room
doesn't need special rules for it, and the same code is useful for development before the client is ready.

## 6. 2 Teams in detail (Phase 3, step 3c, D142; as built: D150)

| Rule | Value **(default)**, in `modes/teams2.json` |
|---|---|
| Teams | Blue (1) and Red (2). 20 seats, at most 10 per team. The lobby fills up to 9 humans per team (18); the 10th seat of a team is for joining a friend (`lobby.md` §10) |
| Team at join | the game-server chooses it in the reservation, because it knows the exact numbers: **every placement goes to the smaller team** (fewer humans and held seats) if all k accounts of the reservation fit there below the soft cap of 9; else the other team if they fit there; else `ROOM_FULL`, and the lobby tries the next room. A tie → the smaller sum of the battle levels of the team's humans, then Blue. A party is one reservation, so it is never split: all its accounts get one team. If one of them has a tank in the room, that team (up to 10); tanks on both teams → `ROOM_FULL`, because **a tank never changes its team**. A reservation with `withAccount` (joining a friend, `lobby.md` §10) goes to the team of that account's tank, up to 10; a joiner whose own tank is on the other team gets `ROOM_FULL`. Held seats of the accounts move to the chosen team; held seats that all have one team keep it (up to 10). A player who takes its tank over keeps its team; a ticket whose hold ran out gets the team with the fewest humans and held seats that has a seat. The answer names the team (D151) |
| Map | 400 × 400, as FFA |
| Bases | squares of 60 × 60 u in two opposite corners: Blue (−200, −200) to (−140, −140), Red (140, 140) to (200, 200). No shape or gem touches a base |
| Spawn | a free point inside the own base |
| Base defense | an enemy tank inside a base loses 25 % of its max health per second (unless it still has its spawn protection); such a death has no killer (`killerKind` 3, no kill credit, no exp for anybody). **No shooting into or out of a base**: a bullet or drone whose move of a tick crosses the border of any base (in, out, or over a corner) ends there, before it can hit. Also a new bullet whose muzzle is on the other side of a border than the centre of its tank, and a drone whenever the line from its tank to it crosses a border (a drone tank that walks into a base leaves its drones behind, D151). Such a bullet is in `BulletEnd`, such a drone comes back after a reload. So nobody can fire safely from inside it |
| Healing | own tanks inside the own base get 10 % of their max health back per second |
| No friendly fire | bullets and drones pass through teammates; teammates push each other but deal no body damage |
| Bots | **bots even out the teams**: each team has max(humans and held seats of the larger team, `bots.fill-to` / 2) tanks, at most 10, and bots fill the gap (`bots.fill-to` 8 = 4 per team). So 9 humans against 4 play with 5 bots on the smaller side; when humans leave, bots come (one every 2–5 s, to the team that lacks most), and a human who joins (or a held seat) replaces that team's lowest bot at once. Bots don't go for tanks inside a base and turn away from an enemy base. `bots.enabled` off: no new bots; the present ones stay until they die or their team is above its number |
| Kills, score, exp, results | as FFA; the life result also has the team (`team`, not stored by ranking-service) |
| Quick chat, emotes | in every mode: room channel to everyone; in a team mode also the team channel (`game-protocol.md` §4, §5.1) |
| Room status | humans, bots and held seats per team (`teams` in `GET /internal/status`), on the admin page too. The lobby chooses rooms by their total (18 = 2 × 9) and skips a room where no team has the k seats below 9; the game-server still decides and may refuse with `ROOM_FULL` |
| Protocol | `Welcome.mode` 2, the own team and the bases in new fields of `Welcome`; `RosterAdd.team` 1 or 2; `killerKind` 3 = base in `LifeEnd` and `TankDeath`. Colours: D65. Details in `game-protocol.md` §3.5, §4, §5.1 |
| Switch | `mode.TEAMS2.enabled` (starts at 0): an admin opens the mode (`administration.md`) |
| Guild | from step 3e: +1 guild exp per kill of a member (`guild.md` §7) |

## 7. 4 Teams in detail (Phase 4, step 4d, D162)

The rules of 2 Teams (§6) for four teams, with one code for both.

| Rule | Value **(default)**, in `modes/teams4.json` |
|---|---|
| Teams | Blue (1), Red (2), Green (3), Purple (4). 24 seats, at most 6 per team; the lobby fills up to 5 humans per team (20), the 6th seat is for joining a friend |
| Team at join | the smallest team where all k accounts of the reservation fit below the soft cap of 5; a tie → the smaller level sum, then the lower team number; a party is never split, a tank never changes its team; `withAccount` goes to that tank's team up to 6 |
| Map | 480 × 480; a base of 60 × 60 u in each corner: Blue bottom left, Red top right, Green top left, Purple bottom right |
| Bases, healing, no friendly fire | as in 2 Teams |
| Bots | each team has max(humans and held seats of the largest team, `bots.fill-to` / 4) tanks, at most 6 (`bots.fill-to` 8 = 2 per team) |
| Protocol | `Welcome.mode` 3, the own team, four bases; `RosterAdd.team` 1–4 |
| Switch | `mode.TEAMS4.enabled` (starts at 0) |

**As built (step 4d, D170)**: one code for both team modes. `gamedata/modes/teams4.json` has the numbers; `TeamsMode`, the bases,
the placement, the bots per team and the room status were written for any number of teams in step 3c, so 4 Teams needed the file,
the switch in `GameMode` and tests for four teams (`FourTeamsTest`, `FourTeamRoomTest`, the lobby's `RoomChooserTest`).

| Part | As built |
|---|---|
| Map and things | 480 × 480 (`mapHalfSize` 240), 550 shapes and 17 gems: the numbers of 2 Teams for 1.44 × the area |
| Bases | Blue (−240, −240) to (−180, −180), Red (180, 180) to (240, 240), Green (−240, 180) to (−180, 240), Purple (180, −240) to (240, −180) |
| A party | at most 4 (`lobby.md`), so it always fits into an empty team below the soft cap of 5 |
| Game data version | stays: the new file changes nothing of the other modes. A node of an older release doesn't list `TEAMS4` in `playable`, so the lobby sends 4 Teams players only to nodes that have it |
| Protocol | no new field: mode 3, teams 3 and 4, and four bases in `Welcome` (vectors `Welcome 4 Teams`, `RosterAdd 4 Teams`) |
| To open it | an admin sets `mode.TEAMS4.enabled` to 1 (the web page: Switches → lobby); at about 300 players online at peak time (§4) |

## 8. Match rooms and Domination (Phase 4, step 4e, D163)

**Phases of a match room**: `WAITING` (free play until each team has `match.minHumans` connected humans; D171: with normal results)
→ `RUNNING` (up to the time limit) → the end → `INTERMISSION` (15 s, scoreboard, no damage, no movement) → `RUNNING` again with every
player in a new life at level 1 in its base, or `WAITING` if a team has too few humans. A draining room closes after the intermission.

| Rule | Value **(default)** |
|---|---|
| Joining | at any time; in the intermission the player waits (a tank that can't move) for the next match; the smaller team, as in 2 Teams |
| Bots | none (D47) |
| Equipment | per visit, as in endless modes (`economy-and-shop.md` §4.1) |
| The end | every account in the room gets a final result with `MATCH_END`, also a dead or waiting one (an empty life of 0 s), with match id, team, `won` (null for a draw) and `qualified`. From step 4f (D172) an account that played in the match and left the room before its end (left, lost the connection, was kicked) gets an empty one too, never qualified: a guild member who left the losing team still lost (`guild.md` §3) |
| Counted | every team had at least `match.minHumans` (3) connected humans for at least half of the match; else nobody wins anything |
| Qualified | the match counted, the player was active ≥ 60 s in it (`match.minActiveSeconds`) and is in the room at the end. Decided once by the game-server; player-service, ranking and lobby all use it |
| Win bonus | +100 player exp (`battle.win-bonus-exp`), `PLAY_MATCHES` and `WIN_MATCHES`, `player_stats.wins` and the `wins` board, +10 guild exp per member (`guild.exp-per-win`): only for qualified final lives |
| Match result | in each final life result, through the node's spool to ranking `POST /internal/results` (D171): `match_result`, `match_participant`; `GET /me/match-results` |
| Drain or stop | the match ends with `DRAIN`, without a winner; the result is still written |

**Domination** (`modes/domination.json`):

| Rule | Value **(default)** |
|---|---|
| Teams | Blue and Red, 20 seats, soft cap 9 per team |
| Map | 480 × 480, bases in two opposite corners, dominators A–D at (−120, 120), (120, 120), (−120, −120), (120, −120) |
| Dominator | a tank of the room that never moves, aims at the nearest enemy in its range and can't die: at 0 health it goes to the team that dealt it the most damage in the last 10 s and comes back with full health. A neutral one doesn't shoot. No exp and no kill for it |
| Win | a team holds all 4 for 60 s; at 15 min the team holding more, then the team with more dominator-seconds, else a draw |
| Protocol | `ModeState` (0x73): phase, seconds left, per team its dominators; dominators in the roster with a flag |
| Switch | `mode.DOMINATION.enabled` (starts at 0) |

**As built (step 4e, D171)**: `match/Match` keeps the phases and the books of a match room, `mode/DominationMode` the dominators and
the goal (`MatchGoal`), and `Room` runs them in its tick: the phase changes before the simulation, the books and the end after the
lives of the tick.

| Part | As built |
|---|---|
| Mode file | `domination.json`: half size 240, 20 seats (soft cap 18, 9 per team), 550 shapes, 17 gems, bases Blue (−240, −240) to (−180, −180) and Red (180, 180) to (240, 240), no bots. `match`: `timeLimitSeconds` 900, `intermissionSeconds` 15, `minHumans` 3, `minActiveSeconds` 60, `forfeitSeconds` 30. `domination`: A–D, `tankClass` BigDefender, `level` 45, `healthFactor` 8, `range` 40, `captureWindowSeconds` 10, `holdAllSeconds` 60. Game data, not settings: the game-server decides and has no setting table |
| Free play | normal lives and results (item uses are taken from the inventory, as everywhere). When the match starts they end with `MATCH_START` (8), results without a match part; a life that began in that tick just starts again. No match starts while the node drains |
| The intermission | no simulation and no bots: nothing moves. Respawn, AddStat, ChooseClass, ChooseBuff and UseItem are ignored. A player who joins gets a tank at level 1 in its base; with the next match it starts again, without a result (nothing happened in that life; the client gets a second `LifeStart`) |
| The end | `GOAL` (the mode's goal), `FORFEIT` (a team without a connected human for 30 s loses; if no team is left, a draw), `TIME` (the mode's winner at the limit), `DRAIN` (the room stops: drain end, shutdown, error; nobody wins, never counted). The lives that ended earlier in the tick count first. Mines are cleared at the start and at the end; bullets in flight end within 5 s |
| Final lives | an alive tank's life ends with `MATCH_END` (7), with `LifeEnd` on its screen; a dead or waiting player gets an empty life (start = end, battle level 0), only for ranking. The match part has the kills, the exp earned and the active seconds of all the account's lives in this match for its team: an account that comes back on the other team starts again. `LifeEnd.respawnLevel` is 1. Who left before the end gets none, also a tank that still stands after a `Leave` during a fight (its life ends with `LEFT`) |
| Dominators | tanks with the bot flag and `Tank.dominator`: "Dominator A" … "D", team 0 = neutral, max health × 8 (a bonus of +700 %). `MovementSystem` never moves them, the mode puts them back every tick. Damage by a team is kept per second for 10 s; at 0 health `keepsAlive` gives the dominator to the team with the most of it (none: the killer's team). No kill and no exp for a dominator or its killer. It neither triggers a mine nor takes a blast: a part of the map. Not in the leaderboard, not a bot of the room status |
| Goal | all 4 held for 60 s → `GOAL`. At the limit: more held, then more dominator-ticks, else a draw (winner 0) |
| Protocol | `ModeState` (0x73) after the roster, with the leaderboard: in the Welcome packet and in every tick in which it changed, so every second while a clock runs; `RosterEntry.flags` 3 = bot + dominator; `LifeEnd.reason` 7 and 8 (`game-protocol.md` §10) |
| Tests | `MatchTest`, `DominationModeTest`, `DominationRoomTest` (free play and the start, goal, intermission and the next match, empty final lives, forfeit, a join in the intermission, drain, the time limit), ranking `MatchResultsApiTest` |
| To open it | an admin sets `mode.DOMINATION.enabled` to 1 (the web page: Switches → lobby), at a peak time: a room needs 6 humans to start |

## 9. Guild War rooms (Phase 4, step 4g, D165; as built: D174)

A Guild War room is **closed**: the lobby opens it for one guild match with its lineup, and only the accounts on it may enter, each
on its side. It plays one match and closes. Squads, the queue, challenges, the rating and the rewards are the lobby's
(`guild-battles.md` §3–§7, step 4g part 2).

**Phases**: `WARMUP` (30 s from the opening, nothing takes damage) → `RUNNING` (10 min) → `OVERTIME` (2 min, only after a tie
by `KILLS`) → `INTERMISSION` (the end screen, 15 s) → the room closes and every player gets `Kick` `ROOM_CLOSED`.

| Part | As built |
|---|---|
| Mode file | `guild-war.json`: half size 200, 20 seats (10 per team), 380 shapes, 12 gems, bases Blue (−200, −200) to (−150, −150) and Red (150, 150) to (200, 200), no bots. `match`: `timeLimitSeconds` 600, `intermissionSeconds` 15 (the end screen), `minHumans` 1, `minActiveSeconds` 60, `forfeitSeconds` 30, `overtimeSeconds` 120. `guildMatch`: `warmUpSeconds` 30, `startLevel` 15, `respawnDelaySeconds` 5, `showUpPercent` 60. `kills`: `perPlayer` 6. `domination`: for the rule set `DOMINATION` (below) |
| Opening | `POST /internal/reservations` with a `lineup` (`realtime-and-rooms.md` §10): the guild match id, `friendly`, per side its team, guild and starters. Only a lineup opens a room of a guild mode; `/play` never places anybody there (`PLAY_MODE_CLOSED`) |
| Who enters | the accounts of the lineup, on their side, at any time until the end screen; also while the node drains or the mode is switched off. The room holds no seats: an empty one stays open while its match is on, and ends it itself (`VOID`); one that nobody entered sends no result. A new ticket (a reservation with `roomId` and the account) answers with the side; anybody else gets `409 NOT_LISTED`, and the join of an account that isn't on it is refused (`ROOM_CLOSED`) |
| Warm-up | no damage to tanks or shapes, from bodies, bullets, drones or bases; equipment is blocked; gems can't be taken; shots fly; shapes still push. Nobody gets exp before the match. The lives of the warm-up go on into the match (no `MATCH_START`) |
| Start level | every life starts at battle level 15, with its skill points and a class choice; `LifeEnd.respawnLevel` is half the level, never below 15 |
| Respawn | `Respawn` within 5 s of the death waits: the life starts when the 5 s are over (if the player is connected). `LifeEnd.respawnSeconds` tells the client what is left (also in the Welcome after a reconnect; 0 at the match end) |
| End of the warm-up | a side needs 60 % of its starters connected, rounded up (5: 3, 10: 6). Both sides: the match runs. One side: it wins by `FORFEIT`. None: `VOID` |
| Goal (`KILLS`) | a kill is a death by a tank of the other side (its bullets, drones, body or mine); a base, a shape or a tank that left gives none. The first side to 6 × the starters of the larger side (5 v 5: 30) wins (`GOAL`). At 10 min the side with more kills (`TIME`); a tie goes into 2 min overtime, where the next kill wins (`TIME`); still a tie: a draw |
| Forfeit in the match | a side without a connected player for 30 s loses (`FORFEIT`); no side left: `VOID` |
| Counted | a played match counts (`GOAL`, `TIME`, `FORFEIT`, also a forfeit at the end of the warm-up), unless it is friendly (a challenge: nobody wins anything). `VOID` and `DRAIN` never count. Every life of a challenge has `friendly` (`realtime-and-rooms.md` §9): no quest and no board counts it; exp and gems as usual |
| Final lives | as in §8, with the match part's `guildMatchId`; its start is the start of the warm-up. After a forfeit at the end of the warm-up nobody has active seconds, so nobody is qualified: no personal win bonus; the lobby pays the guild by its own rules |
| Result | ranking passes every guild match on to the lobby in `MatchRecorded` with `guildMatchId`, also one that didn't count (`ranking.md` §11). The lobby's team income (`guild.md` §3) skips guild matches |
| Protocol | `ModeState.phase` 3 `WARMUP` and 4 `OVERTIME`, `ModeState.goal` (the kills that win), `TeamState.score` = kills (by `DOMINATION`: below); `LifeEnd.respawnSeconds` (`game-protocol.md` §5) |
| Code | `match/Lineup`, `match/Match` (the phases `WARMUP` and `OVERTIME`), `mode/GuildWarMode` (the goal), `World.peaceful` (the warm-up), `Room` (the closed seats, the warm-up, the respawn delay, the end screen) |
| Tests | `GuildWarRoomTest` (the lineup only, the warm-up, the goal and the end of the room, forfeit, `VOID`, friendly, overtime and a draw, a rejoin, everybody gone, a drain in the warm-up, an empty room while the node drains), `MatchTest`, `InternalApiTest`, `BrokenGameDataTest`, ranking `MatchResultsApiTest`, player `QuestApiTest` |
| Switch | `mode.GUILD_WAR.enabled` (starts at 0): the lobby opens guild matches only while it is on (step 4g part 2) |
| Rule set `DOMINATION` (step 5c part 1, D183) | the lineup's `ruleSet` (`KILLS` without one). Three dominators of the `domination` part of `guild-war.json`, W (−110, 110), C (0, 0) and E (110, −110), as far from both bases, with the rules of §8: they fire, and at 0 health go to the side that dealt the most damage; a side that holds all three for 60 s wins (`GOAL`); at 10 min the side that holds more, then the one that held them longer, else a draw: **no overtime**. `ModeState.dominators` has them and `TeamState.score` = the dominators held, `goal` 0 (the client draws them as in Domination: client work). Only the lobby's challenges and tournaments use it (`guild-battles.md` §2); code: `GameMode.of`, `DominationMode` with the mode `GUILD_WAR`, `MatchGoal.overtime`; test `GuildWarRoomTest` |

## 10. Tag (Phase 4, step 4h, D166; as built: D176)

An open match room (§8) of two teams in which the teams change: a tank killed by the other team plays on for the killer's team.
The match ends when one team has every player of the room.

| Rule | As built, in `modes/tag.json` |
|---|---|
| Room | 400 × 400 (`mapHalfSize` 200), 20 seats (10 per team, the lobby fills up to 9 per team: 18), 380 shapes, 12 gems, no bots (D47) |
| Bases | two corners as in 2 Teams, Blue (−200, −200) to (−140, −140), Red (140, 140) to (200, 200), but only **where a team spawns** (`teams.spawnAreas`): no base defense, no healing, shots and drones pass their borders, mines may lie in them. With safe bases the last players of a team could wait in theirs until the time limit |
| Free play | `WAITING` until the room has 2 × `match.minHumans` (6) connected humans, on any team; normal lives, a kill changes no team |
| Start | the teams are **dealt again** for every match (the last one ended with one team): the players by battle level, the highest first, in the order Blue, Red, Red, Blue, Blue, Red, …, so both teams have as many and about as strong; then every player starts a new life at level 1 in its team's corner. A party may be split: in Tag the teams change anyway |
| Tag | while the match runs, a tank killed by a tank of the other team (its bullets, drones, body or a mine) is on the killer's team at once, in the tick of the kill: the team the killer had at the kill, so two tanks that kill each other in one tick swap; its next life starts in that team's corner; its mines and its bullets in flight are gone (with the new team they would hurt and tag its old teammates). A tagged tank tags for its new team. A death by a shape, or by a tank that left the room, changes nothing |
| Joining | at any time, as in 2 Teams: the smaller team. During a match that is the team that is losing. A held seat takes the smaller team at the join (the teams may have been dealt again since the reservation). A team may get more than its 10 seats by tags: a player whose tank is in the room gets back to it on any team, but a friend's join into a full team is refused (`ROOM_FULL`) |
| Goal | one team has every player of the room (alive, dead or waiting): `GOAL`. A team whose last player leaves loses that way too. At 10 min the team with more players wins (`TIME`); as many: a draw. No overtime |
| Forfeit | as in §8: a team without a connected player for 30 s loses |
| Counted | the room had 2 × `match.minHumans` connected humans for at least half of the match (the teams shrink and grow, so a team's own count says nothing) |
| Results | each player **wins or loses with its first team of the match**: a tagged player doesn't win with its new team. The match part of the final life has that first team, and the kills, exp and active seconds of all its lives in the match, on both teams. Each life result has the team of that life. Qualified and the win bonus as in §8 |
| Protocol | mode 4; `TeamChange` (0x77, `game-protocol.md` §5.1) to everyone: who is on another team now, the own tank too; `ModeState.teams`: `humans` = connected, `score` = all players of the team |
| Switch | `mode.TAG.enabled` (starts at 0): an admin opens it at about 800 players online (§4) |

**As built (step 4h, D176)**: `mode/TagMode` (the tag in step 11 from the deaths of the tick, the deal in `matchStarted`, the goal),
`match/Match` with `changingTeams` (the books keep the first team, the humans are counted for the room), `ModeRules.Teams.spawnAreas`
and `safeBases()` (`BaseSystem`, `ItemSystem` and the bots use only safe bases), `EndedLife.team` (the team of the life, for its
result), `WorldEvents.teamChanged` and `RoomMessages.TeamChange`. Tests: `TagRoomTest` (free play, the deal, a tag with its mine,
the goal and the first teams, held seats after the deal, a return to a team over its seats, the time limit and the deal by level,
no base defense, a match that doesn't count), `TagModeTest` (two tanks that kill each other swap, the bullets of a tagged tank
end, no tag outside a match), `MatchTest`, `GameDataTest`, `BrokenGameDataTest`, `ProtocolVectorsTest`. The game data version
stays: the new file and field change nothing for the client of the other modes; a node of an older release doesn't list `TAG` in
`playable`.

## 11. Maze (Phase 4, step 4h, D166; as built: D177)

Free for all on a smaller map with walls: corridors and open places, easier to ambush and be ambushed.

| Rule | As built, in `modes/maze.json` |
|---|---|
| Room | 320 × 320 (`mapHalfSize` 160), 16 seats (the lobby fills up to 14), 150 shapes, 8 gems, no bots (they would need ways around the walls, D47); no teams, no matches: life results as in FFA |
| Walls | `maze.rows`: 16 rows of 16 cells of 20 u (`maze.cellSize`), from the top of the map (+z) down, each from the left (−x); `#` a wall, `.` open. The first layout has 72 walls (28 %), is the same when turned around or mirrored, and has no dead ends |
| Checks | at the start (`GameData`): only and always in Maze; rows × cellSize = the map (a whole number of u); 4 to 64 rows, as many cells per row; cellSize 10 to 40 u, at least 2 × (the largest tank radius + tankSpawn.freeDistance) and 2 × the largest shape or gem; tankBorder at least mapHalfSize − cellSize / 4; at least half of the cells open; every open cell can be reached from every other; no bots |
| Tanks | after each move a tank is pushed out of the walls it overlaps, and its speed into the wall becomes 0, so it slides along it in every direction, also over the joins of a wall's cells (`movement-and-physics.md` §10, rule 19, the same code in the client) |
| Shots | a bullet or drone whose move of the tick touches a wall ends there (bullets in `BulletEnd`, drones come back after a reload), also a new bullet whose way from the tank's centre to the muzzle touches one and a drone whose line from its tank does: no shots through a wall, as at a base border (§6) |
| Not stopped | mine blasts, ramming and the view: the view box sees over walls, as in the original game |
| Places | tanks start at freeDistance (5 u) from walls, shapes and gems don't touch them; if no try is free, the middle of a random open cell |
| Protocol | mode 5; `Walls` (0x47, `game-protocol.md` §5.1) right after the `Welcome`: the grid as a bitmap. The game data version stays |
| Switch | `mode.MAZE.enabled` (starts at 0): an admin opens it at about 800 players online (§4) |

**As built (step 4h, D177)**: `ModeRules.Maze` (the grid and its checks), `world/Walls` (cells, circle, square and way tests, an
open cell, the message), `World.walls` (`Walls.NONE` in the other modes), `Motion.pushOutOfWalls` (rule 19), `BaseSystem.shots`
(walls stop shots like base borders), `SpawnSystem` (no place on a wall), `FfaMode` for Maze, `RoomMessages.Walls` and `RoomInfo`.
Tests: `WallsTest` (also the exact sides), `MazeTest` (sliding, the joins of a wall in four directions, a centre inside a wall
and inside a block, a bullet and a muzzle at a wall, drones, places), `MazeRoomTest` (the Welcome packet, lives away from walls,
life results), `GameDataTest`, `BrokenGameDataTest`, `ProtocolVectorsTest`.

## 12. Guild Clash rooms (Phase 4, step 4h, D166; as built: D178)

A closed room (§9) of **3 or 4 guilds** on the map of 4 Teams, with one dominator (§8) in the centre. Points come from kills and
from holding the centre; the first guild to 100 points wins, and every guild gets a place. Squads, the clash queue and the rewards
by place are the lobby's (`guild-battles.md` §2–§6, step 4h part 4).

| Rule | As built, in `modes/guild-clash.json` |
|---|---|
| Room | 480 × 480 (`mapHalfSize` 240), 20 seats (5 per team), 550 shapes, 17 gems, the 4 bases of 4 Teams, no bots. `match`: `timeLimitSeconds` 600, `intermissionSeconds` 15 (the end screen), `minHumans` 1, `minActiveSeconds` 60, `forfeitSeconds` 30, `overtimeSeconds` 0. `guildMatch`: as Guild War (30 s warm-up, level 15, respawn after 5 s, 60 % to show up) |
| Sides | one guild per team, 3 or 4 (`Mode.fewestSides`): the lobby opens it with 4 squads, or with 3 after a wait. With 3, one team stays empty: it isn't in `ModeState.teams` and gets no place |
| Centre | one dominator, `C` at (0, 0), as in Domination (`BigDefender`, level 45, health × 8, range 40, capture window 10 s): it changes hands at 0 health and never dies. `holdAllSeconds` is 0: holding gives points, it doesn't end the match |
| Points (`clash`) | `pointsPerKill` 1 for a kill of a tank of another side (its bullets, drones, body or mine, or the centre while the side holds it; a base or a shape gives none); 1 point per `secondsPerPoint` 5 s of holding the centre. The seconds add up over the match: 3 s, lost, then 2 s more is a point |
| Goal | the first side to `goal` 100 points wins (`GOAL`); two sides at it in the same tick: the one with more, as many: on. At 10 min the side with the most points (`TIME`); a tie at the top is a draw. No overtime |
| End of the warm-up | as in §9: a side needs 60 % of its starters connected. Two or more sides: the match runs, and a side that didn't come plays with 0 points (its starters may still come). One side: it wins by `FORFEIT`. None: `VOID` |
| Forfeit in the match | a side without a connected player for 30 s is **out** for the rest of the match, also if its players come back: no more points, the centre is neutral again if it held it, it can't win. The last side still in wins (`FORFEIT`); none: `VOID`. The empty team has no player from the start, so it is out first and never wins |
| Places | every final life (also an empty one and that of a player who left) has `match.place` and `match.teamScore`, the points of its side: the winner is 1st; every other side comes after the winner and the sides ahead of it, a side still in ahead of a side that is out, else more points ahead, so sides alike share a place (1, 2, 2, 4). After `VOID` or `DRAIN`: no place |
| Counted | as in §9: a played match that isn't friendly |
| Protocol | mode 8; `ModeState.teams`: the sides of the lineup, `score` = points; `ModeState.goal` = 100; `ModeState.dominators`: the centre. No new message, the game data version stays |
| Switch | `mode.GUILD_CLASH.enabled` (starts at 0): the lobby's clash queue (step 4h part 4, D179, `lobby.md` §11) is open only while it is on |

**As built (step 4h part 3, D178)**: `ModeRules.Clash` and its checks (also `domination.holdAllSeconds` 0 only in Guild Clash),
`mode/Dominators` (the dominators of Domination and of the centre, taken out of `DominationMode`; `release` for a side that is
out), `mode/GuildClashMode` (the points, the goal, `MatchGoal.place` and `sideOut`), `Match.isOut` (a team that gave up stays
out), `Mode.fewestSides` (the internal API and `RoomManager` take 3 or 4 sides), `Lineup.hasSide` (`ModeState` lists only the
sides), `Room.placed` (`MatchPart.place` and `teamScore`; `MatchPart.problem` checks them). A body contact that kills both tanks
credits each kill to the killer's team before the contact (`DamageSystem`), so a centre that changes hands in it scores for its
old side. Tests: `GuildClashModeTest` (the centre, kills only in the match, a kill by the centre and by a mine, none by a base,
the seconds of holding, the goal, two sides at it in one tick, a draw, shared places, a side that is out, a tank and the centre
killing each other), `GuildClashRoomTest` (3 guilds with an empty team, the goal and the places in the final lives, a forfeit at
the end of the warm-up, a side that is out, `VOID`, a drain, a draw at the time limit), `MatchTest`, `InternalApiTest`,
`GameDataTest`, `BrokenGameDataTest`, `LifeResultTest`; `DominationModeTest` and `DominationRoomTest` unchanged.
