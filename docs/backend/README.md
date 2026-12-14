# Backend design docs

| Doc | Status | Content |
|---|---|---|
| [decisions.md](decisions.md) | final | Decisions D1–D24 |
| [open-questions.md](open-questions.md) | open | Questions Q1–Q10 with proposed defaults |
| [architecture.md](architecture.md) | design v3 | Overview, flows, robustness, deployment, ops, phases |
| [services.md](services.md) | design v3 | Domains → services, communication (REST + outbox events), project layout, scaling |
| [lobby.md](lobby.md) | design v3 | Presence, login activity, friends, party, quick chat/emotes, matchmaking |
| [realtime-and-rooms.md](realtime-and-rooms.md) | design v3 | Traffic-optimized WS protocol, room sizing and engine, anti-cheat |
| [game-modes.md](game-modes.md) | design v3 | FFA, 2/4 Teams, Tag, Maze, Domination, Sandbox; capacity mix |
| [http-api.md](http-api.md) | draft v3 | REST API per service, JWT auth |
| [database.md](database.md) | draft v3 | Schemas per context, hand-edited schema workflow |
| [build-and-offline.md](build-and-offline.md) | implemented (toolchain) | Dev environment, offline Maven, release, Docker proposal |
| [client-protocol.md](client-protocol.md) | legacy reference | Original client's SFS2X protocol and game constants |
