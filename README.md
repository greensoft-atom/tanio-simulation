# tanio-simulation

Game backend for a diep.io-style multiplayer mobile tank game. The Unity client
(decompiled, in `docs/mobile-client/`) is being reworked to use our own server-authoritative
realtime protocol (WebSocket) and an HTTP API for profile, progression, gems and shop, guilds,
quests, rewards, news and leaderboards.

Stack: Java 1.8.0_292 · MySQL 8.0.28 · nginx 1.18 (only the `http` modules, no `stream`) · RHEL 9 · Maven (offline) · systemd.

**New here? Start with [docs/backend/getting-started.md](docs/backend/getting-started.md)**: the project in five minutes,
then to-do lists for your role (Windows and Eclipse, the dev server, the Unity client, admin and operator).

- Design docs: [docs/backend/](docs/backend/README.md)
- Owner's requirements (verbatim): [docs/backend/requirements-log.md](docs/backend/requirements-log.md)
- Decisions: [docs/backend/decisions.md](docs/backend/decisions.md)
- Open questions: [docs/backend/open-questions.md](docs/backend/open-questions.md)

- Develop on Windows with Eclipse: [docs/backend/windows-eclipse.md](docs/backend/windows-eclipse.md)

How the code is built: [docs/backend/code-guide.md](docs/backend/code-guide.md) · Administration:
[docs/backend/administration.md](docs/backend/administration.md)

Code so far in `backend/`: register, login, token refresh, logout; own profile, gems with history, VIP points, cannon upgrades, levels,
tank classes, shop, inventory, loadout; buying gems with a test payment; nightly checks; events between the services; start config
with maintenance and lowest client version; own devices and logins, deleting the account; nickname, birthday, public card, rules for
the client; admin endpoints for accounts, players, gems, items, offers, payment orders and nicknames. That is Phase 1.

Phase 2, the realtime core: the protocol for the client ([game-protocol.md](docs/backend/game-protocol.md)), the
game-server ([realtime-and-rooms.md](docs/backend/realtime-and-rooms.md)), results and leaderboards
([ranking.md](docs/backend/ranking.md)); steps and targets in `docs/backend/architecture.md` §7. All six steps are built:

| Step | What |
|---|---|
| 2a | the library `backend/tanio-game`: checked game data files ([game-data.md](docs/backend/game-data.md)), protocol reader and writer, join ticket, life result, test vectors for the client ([protocol-vectors.json](docs/backend/protocol-vectors.json)) |
| 2b, 2c | `backend/game-server`: rooms, the tick, FFA, bots, the internal API, results in spool files |
| 2d | `backend/lobby-service`: `POST /api/v1/play` chooses a room and signs the ticket; players online, kick, switches |
| 2e | `backend/ranking-service`: results, statistics, leaderboards; player-service gives exp and gems for every life |
| 2f | `backend/loadtest`: 2,000 test players against the real services, and the tuning it showed ([load-test.md](docs/backend/load-test.md)) |

Phase 3, lobby and guilds, is built (designed in D136–D145; steps and targets in `docs/backend/architecture.md` §7); ✔ = built:

| Step | What |
|---|---|
| 3a ✔ | the lobby socket `/ws/lobby`, presence, friends, blocks, player search ([lobby.md](docs/backend/lobby.md) §2–§8; D146, D147) |
| 3b ✔ | quick chat and emotes, party, playing together, joining a friend ([lobby.md](docs/backend/lobby.md) §9–§10; D148, D149) |
| 3c ✔ | the 2 Teams mode: teams, bases, bots per team, chat and emotes in the room ([game-modes.md](docs/backend/game-modes.md) §6; D150, D151) |
| 3d ✔ | equipment in battle: Level Up, Mine, Camouflage Net, Detection Scope, taken from the inventory once per life ([economy-and-shop.md](docs/backend/economy-and-shop.md) §4.1; D152, D153) |
| 3e ✔ | guilds: create with the fee, join, roles, the claim, guild channel and broadcasts, guild exp from 2 Teams, `[TAG]` in rooms ([guild.md](docs/backend/guild.md) §7; D154–D156) |
| 3f ✔ | release file, `tanio deploy` and rollback, systemd units, backups, the binlog copy, `tanio restore`, runbooks; rehearsed on the dev server ([operations.md](docs/backend/operations.md); D157). The RHEL 9 rehearsal in Docker is done (2026-12-25, D194). Still open: the load test on the production host; then the first public test |

Phase 4, LiveOps and the other modes, is built (designed in D158–D166; steps and targets in `docs/backend/architecture.md` §7);
✔ = built:

| Step | What |
|---|---|
| 4a ✔ | reward boxes: daily login with the VIP bonus, birthday, gift campaigns, boxes from an admin; news without login ([liveops.md](docs/backend/liveops.md) §3, §4, §6; D159, D167) |
| 4b ✔ | quests: the daily set with VIP extra quests, overall chains, progress from life results, claims; admin quests ([liveops.md](docs/backend/liveops.md) §2, §7; D160, D168) |
| 4c ✔ | the web admin page under `/admin/`, only from the admins' IPs: status, accounts, players, payments, offers, quests, campaigns, news, switches, guilds, lobby, events, history ([administration.md](docs/backend/administration.md) §7; D161, D169) |
| 4d ✔ | 4 Teams: Blue, Red, Green and Purple, a base in each corner, with the code of 2 Teams ([game-modes.md](docs/backend/game-modes.md) §7; D162, D170) |
| 4e ✔ | match rooms and Domination: free play, matches with an intermission, dominators, the win bonus, wins, the match results ([game-modes.md](docs/backend/game-modes.md) §8, [ranking.md](docs/backend/ranking.md) §11; D163, D171) |
| 4f ✔ | guild treasury and payouts by the leader, battle commands in team modes, guild tags on profile cards and boards ([guild.md](docs/backend/guild.md) §3, §4, §8, §9; D164, D172, D173) |
| 4g ✔ | Guild War: closed rooms for two guilds, squads in the lobby, the ranked queue by rating, challenges, rating, guild points, treasury income and guild exp from the result, guild boards, back into the room ([game-modes.md](docs/backend/game-modes.md) §9, [lobby.md](docs/backend/lobby.md) §11, [guild-battles.md](docs/backend/guild-battles.md); D165, D174, D175) |
| 4h ✔ | Tag, Maze, Guild Clash. Part 1 ✔: Tag, where a killed tank plays on for the killer's team ([game-modes.md](docs/backend/game-modes.md) §10; D176). Part 2 ✔: Maze, free for all among walls (§11; D177). Part 3 ✔: the Guild Clash room, 3 or 4 guilds, points for kills and the centre, places (§12; D178). Part 4 ✔: the clash queue of the squads and the rewards by place ([guild-battles.md](docs/backend/guild-battles.md) §4, §6; D179) |

Phase 5, guild contests, is built (done 2026-12-23; D180–D186; steps and targets in `docs/backend/architecture.md` §7); ✔ = built:

| Step | What |
|---|---|
| 5a ✔ | system news and contest reward boxes, as events into player-service ([liveops.md](docs/backend/liveops.md) §3, §4; D181) |
| 5b ✔ | seasons in the guild data: season points and board, the season rating, ratings halfway back, tiers ([guild-battles.md](docs/backend/guild-battles.md) §5.1; D182) |
| 5c ✔ | the `DOMINATION` rule set and equal stats for guild matches, challenges at a time ([guild-battles.md](docs/backend/guild-battles.md) §2, §4, [game-modes.md](docs/backend/game-modes.md) §9; D183) |
| 5d ✔ | the contest engine and the season contest with its prizes, the admin endpoints and page, the players' contest list and standings ([guild-battles.md](docs/backend/guild-battles.md) §5, §5.1; D184) |
| 5e ✔ | points events: the admin's draft and publish, points from the lives of guild members, the 10 best members of each guild count, prizes by place (§5.2; D185) |
| 5f ✔ | tournaments: the admin's draft and the registration, rosters, the check-in, the seeds and the bracket (part 1); the squads and matches started by the lobby, the best-of-3 final, places and prizes, the admin's decide and replay (part 2) (§5.3; D186) |

Phase 6, launch readiness, is built (done 2026-12-25; D187–D193; steps and targets in `docs/backend/architecture.md` §7;
the owner's launch steps in [operations.md](docs/backend/operations.md) §11); ✔ = built:

| Step | What |
|---|---|
| 6a ✔ | the room reserve: rooms kept free for the tournament games of the next 10 min ([guild-battles.md](docs/backend/guild-battles.md) §5.3; D188) |
| 6b ✔ | a review of the whole system, each finding fixed or answered: identity and player, ranking and game-server (part 1), the lobby, the contests and the admin page (part 2), operations, scripts and nginx (part 3), then a review of those fixes (D189–D191, D193) |
| 6c ✔ | the data kept and cleaned: a keep time for every growing table, the nightly guild purge, at most 1,000 rows per statement; the launch checklist ([database.md](docs/backend/database.md) §7, [operations.md](docs/backend/operations.md) §11; D192) |

Phase 7, the C# client library for Unity 2019, is built (2026-12-25; D195–D197; [csharp-client.md](docs/backend/csharp-client.md);
steps in `docs/backend/architecture.md` §7); ✔ = built. Left for the owner: run `TanioExample` once in Unity on a phone (§7):

| Step | What |
|---|---|
| 7a ✔ | the design: .NET Standard 2.0, no packages, generated REST types, `UnityWebRequest` in the game, our own socket wrapper |
| 7b ✔ | JSON and the REST client with every call |
| 7c ✔ | the game protocol: every message, the packet reader and writer, tested against the protocol vectors |
| 7d ✔ | the game connection and the step clock |
| 7e ✔ | the lobby socket |
| 7f ✔ | the Unity files and the example; a last review of the whole library (D197) |

## Dev quick start on the dev server (fully offline)

```bash
. env/env.sh              # JDK 1.8.0_292 + Maven 3.9.9 from tools/, offline .m2repo
env/mysql-dev.sh start    # MySQL 8.0.28 on 127.0.0.1:3306 (data in var/mysql)
env/nginx-dev.sh start    # nginx 1.18.0 on :8080 (http) / :8443 (https, self-signed)
env/db.sh setup           # once, and after new code: settings and keys in backend/local
env/db.sh reset all       # create the four dev databases (deletes their data)
env/db.sh check all       # compare them with the schema.sql files
env/build-all.sh          # offline build of all backend projects -> backend/dist
NODES="1" env/loadtest.sh start   # the whole game: 4 services + game-server 1, through nginx :8080 (stop: env/loadtest.sh stop)
```

Details: [docs/backend/build-and-offline.md](docs/backend/build-and-offline.md); step by step for a beginner:
[docs/backend/getting-started.md](docs/backend/getting-started.md) §6
