# tanio-simulation

Game backend for a diep.io-style multiplayer mobile tank game. The Unity client
(decompiled, in `docs/mobile-client/`) is being reworked to use our own server-authoritative
realtime protocol (WebSocket) and an HTTP API for profile, progression, gems and shop, guilds,
quests, rewards, news and leaderboards.

Stack: Java 1.8.0_292 · MySQL 8.0.28 · nginx 1.18 (http only) · RHEL 9 · Maven (offline) · systemd.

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

Next: Phase 3, lobby and guilds, and the deployment on RHEL 9 (`docs/backend/architecture.md` §7).

## Dev quick start on the dev server (fully offline)

```bash
. env/env.sh              # JDK 1.8.0_292 + Maven 3.9.9 from tools/, offline .m2repo
env/mysql-dev.sh start    # MySQL 8.0.28 on 127.0.0.1:3306 (data in var/mysql)
env/nginx-dev.sh start    # nginx 1.18.0 on :8080 (http) / :8443 (https, self-signed)
env/db.sh setup           # once, and after new code: settings and keys in backend/local
env/db.sh reset all       # create the four dev databases (deletes their data)
env/db.sh check all       # compare them with the schema.sql files
env/build-all.sh          # offline build of all backend projects -> backend/dist
```

Details: [docs/backend/build-and-offline.md](docs/backend/build-and-offline.md)
