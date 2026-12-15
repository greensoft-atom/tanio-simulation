# Game Modes

Status: **DESIGN v3.2**. Implements D20, D26 (no Sandbox) and D40 (guild modes). Mode rules are data (`tanio-gamedata/modes/*.json`) plus one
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

- Equipment (`economy-and-shop.md` §4.1) works in every mode **(default, Q17)**. Mines and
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

Modes can be switched on and off in config. Players are spread over fewer modes when the
population is low. A mode is hidden when its queue can't fill a room in reasonable time **[Q6]**.
