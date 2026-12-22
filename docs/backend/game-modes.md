# Game Modes

Status: **DESIGN v3.3**. Implements D20, D26 (no Sandbox), D40 (guild modes), D47 (order, bots) and D142 (2 Teams in detail, §6).
Mode rules are data (`gamedata/modes/*.json`) plus one `GameMode` strategy class per mode in game-server. Numbers are starting values,
tuned by playtests.

## 1. Mode list

| Mode | Teams | Players / room | Map | Win / end | Respawn | Rewards |
|---|---|---|---|---|---|---|
| **FFA** | none | 20 | 400 × 400 open | endless; your life ends on death | yes (new life, about half the level like the original client, `progression.md` §2.1) | yes |
| **2 Teams** | 2 (Blue, Red) | 20 (10 + 10) | 400 × 400, bases in 2 corners | endless; per-life score | yes, in the team base | yes |
| **4 Teams** | 4 (Blue, Red, Green, Purple) | 24 (4 × 6) | 480 × 480, base in each corner | endless | yes, in the team base | yes |
| **Tag** | 2 | 20 | 400 × 400 | a match: ends when one team holds all players, or after 10 min (larger team wins) | a killed player respawns **in the killer's team** | yes, plus a win bonus |
| **Maze** | none | 16 | 320 × 320, wall grid from a layout file | endless | yes | yes |
| **Domination** | 2 | 20 | 480 × 480, 4 dominators | a match: a team controlling all 4 dominators for 60 s, or holding the most at 15 min | yes, in the team base | yes, plus a win bonus |
| **Guild War** | 2 guilds | 10 (5 + 5), up to 20 (10 + 10) in challenges and tournaments | 400 × 400, a base per guild | a match: first to 30 kills (10 v 10: 60), or Domination rules; 10 min limit | yes, in the guild's base | yes, plus guild rewards |
| **Guild Clash** | 4 guilds | 20 (4 × 5) | 480 × 480, a base per guild, 1 dominator in the centre | a match: first to 100 points or 10 min | yes, in the guild's base | yes, plus guild rewards |

Guild War and Guild Clash are **closed** matches: each side is one guild's squad. Ranked wars, challenges,
tournaments and the other contests are described in `guild-battles.md`.

Team bases (2/4 Teams, Domination, guild modes): a safe zone. Enemies inside take heavy damage per second (base
defense), and players regenerate quickly. No friendly fire in any team mode.

Dominator: a stationary high-HP turret. When destroyed, it switches to the team that dealt the most
damage in the last 10 s and respawns at full HP for that team, shooting at enemies.

## 2. Mode engine in game-server

```java
interface GameMode {
    ModeConfig config();                         // sizes, map, team count, rewards on/off
    TeamId assignTeam(Room room, JoinRequest j); // balance; parties stay together
    Vec2 spawnPoint(Room room, Tank tank);       // base / random free point
    boolean canDamage(Tank a, Entity b);         // friendly-fire rules
    void onKill(Room room, Tank killer, Tank victim);   // Tag: switch victim's team
    void onTick(Room room, long tick);           // dominators, base defense, timers
    Optional<MatchEnd> checkEnd(Room room);      // Tag/Domination: winner; others: never
}
```

- Equipment (`economy-and-shop.md` §4.1) works in every mode (D58), except in contests with equal stats. Mines and
  camouflage respect teams: teammates see them, enemies don't.
- Endless modes (FFA, Teams, Maze) report a **life result** per life.
- Match modes (Tag, Domination, Guild War, Guild Clash) also report a **match result** (team, win/loss, duration, guildId
  per participant) when the match ends. Team results feed guild exp and treasury (`guild.md` §3). The room then resets and starts a new match after a 15 s intermission.
- Maze walls are static colliders in the spatial hash. Bullets stop at walls. The layout files are
  shared with the client.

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
| Modes | FFA and 2 Teams. Never in match modes, guild modes or contests |
| Number | a room with at least 1 human is filled up to **8 tanks**. A room without humans has no bots |
| When humans join | a bot that dies doesn't come back while the room has 8 or more tanks. So bots normally don't disappear in front of a player. A room has at most `seats` (20) tanks: if a human joins a full room, the bot with the lowest level leaves at once (D129) |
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
