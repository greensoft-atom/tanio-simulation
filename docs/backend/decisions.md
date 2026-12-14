# Decisions

Each decision is final until replaced by a later entry. Date format: YYYY-MM-DD.

| ID | Date | Decision | Consequence |
|---|---|---|---|
| D1 | 2026-12-14 | We write **our own game server in Java**. No SmartFoxServer. | We define our own realtime protocol (`realtime-and-rooms.md`). |
| D2 | 2026-12-14 | **The client can be edited and rebuilt**, and is managed separately from the original app. | No compatibility with the old SFS2X protocol is needed. `client-protocol.md` remains the reference for game rules and message meanings. |
| D3 | 2026-12-14 | **MySQL is the database for all persistent game data**: accounts, profiles, inventory, wallet, shop, leaderboards, match results, config. It's **not** used for transient realtime data (sockets, positions, room state, node heartbeats). | Realtime state stays in game-server and lobby memory. Node status is pulled over internal HTTP, not stored in MySQL. |
| D4 | 2026-12-14 | Capacity target: **2,000 concurrent players**. | Sizing in `realtime-and-rooms.md` §3. |
| D5 | 2026-12-14 | **The server is authoritative** for all critical logic: movement, shooting, hits, damage, death, exp/levels/upgrades, pickups, rewards, purchases. | The client sends only inputs and intents. Its game logic has to be reworked (prediction + rendering of server state). |
| D6 | 2026-12-14 | nginx 1.18 has **no `stream` module** and can't be changed. | All public traffic goes through nginx's `http` module: REST over HTTP(S), realtime over **WebSocket** (HTTP Upgrade). No UDP. |
| D7 | 2026-12-14 | Versions are **fixed**: Java 1.8.0_292, MySQL 8.0.28, nginx 1.18.0, on RHEL 9. | Every library is pinned to a Java 8 compatible line (`build-and-offline.md`). |
| D8 | 2026-12-14 | Build with **Maven**. All dependencies and plugins are kept **on local disk** and the build works **fully offline**. | Project-local repository plus a bundled Maven distribution (`build-and-offline.md`). |
| D9 | 2026-12-14 | **No git hosting and no CI.** | Build and release are scripted locally (`build-and-offline.md` §5). |
| D10 | 2026-12-14 | Deploy as **plain systemd + fat JARs**. No Docker, no Podman. | `architecture.md` §6. |
| D11 | 2026-12-14 | **No Micrometer or Prometheus.** | Health and status endpoints plus structured logs plus a CCU history table (`architecture.md` §7). |
| D12 | 2026-12-14 | Provide an **HTTP API for the client**: profile, shop (cannon, avatar, cannon shape, exp box), leaderboard, etc. | `http-api.md`. |
| D13 | 2026-12-14 | Dev toolchain **inside the project, fully offline**: JDK 1.8.0_292, Maven 3.9.9, MySQL 8.0.28 under `tools/`, dependencies under `.m2repo/`. Nothing installed system-wide. | `build-and-offline.md`. The dev server is Ubuntu 24.04 **arm64**, so the dev JDK and MySQL are arm64 builds of the same versions. |
| D14 | 2026-12-14 | **MySQL 8.0.28 runs on the dev server**, user-local, from the project directory. | `tools/mysql`, data in `var/mysql`, script `env/mysql-dev.sh`. |
| D15 | 2026-12-14 | **No domain.** Clients use the public IP. `ws://` for realtime; both `http://` and `https://` are allowed for the API. | HTTPS on a bare IP uses a self-signed certificate pinned in the client. |
| D16 | 2026-12-14 | The client will be **upgraded to Unity 2019** (.NET 4.x). | TLS 1.2 is possible; `ws://` stays the default for simplicity and speed. |
| D17 | 2026-12-14 | **Don't keep the original SFS2X protocol.** Use our own protocol, **optimized for traffic**. | `realtime-and-rooms.md` §2. `client-protocol.md` is kept only as a reference for game rules. |
| D18 | 2026-12-14 | **Login with username + password** (no social login). **JWT** authorizes API requests. | identity-service issues RS256 JWTs; other services only verify them. |
| D19 | 2026-12-14 | **Persistent player progression**: player exp/level, with conditions for levelling up and for upgrading cannon features. | player-service, progression module (`services.md`). |
| D20 | 2026-12-14 | **Game modes**: FFA plus the other diep-style modes: 2 Teams, 4 Teams, Tag, Maze, Domination, Sandbox. | `game-modes.md`. |
| D21 | 2026-12-14 | **No Flyway or other migration tool.** The schema is plain SQL files that you edit directly. Java persistence code (entity, repository, DTO, service) is updated to match. | `database.md`. Hibernate `ddl-auto=validate` catches mismatches between entities and tables at startup. |
| D22 | 2026-12-14 | **Lobby**: tracks login activity and online/offline status, shows which room a player is in, and sends emoticons and predefined chat messages to users, friends, and party/team members. | lobby-service (`lobby.md`). |
| D23 | 2026-12-14 | **Domain-driven, modestly distributed**: separate, independently buildable and deployable projects per domain, but not a complex microservice architecture. No message broker; each part scales independently. | `services.md`. Supersedes the single-repo module layout in the earlier `architecture.md` v2. |
| D24 | 2026-12-14 | **nginx 1.18.0 lives in `tools/` too**, with no `stream` module (same as production). The routing config in `deploy/nginx/` is shared by dev and production. | Dev nginx listens on :8080 (http) and :8443 (https, self-signed) because it runs as a normal user. Script: `env/nginx-dev.sh`. |
