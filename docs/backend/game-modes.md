# Game Modes

Status: **DESIGN v3.2**. Implements D20, D26 (no Sandbox), D40 (guild modes) and D47 (order, bots). Mode rules are data (`gamedata/modes/*.json`) plus one
`GameMode` strategy class per mode in game-server. Numbers are starting values, tuned by playtests.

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
