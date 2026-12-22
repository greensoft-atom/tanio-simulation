# Backend design docs

Start with `requirements-log.md` (what the owner asked for, verbatim), then `decisions.md` (what was
decided) and `open-questions.md` (short answers to all questions, and the facts that are still missing).

| Doc | Status | Content |
|---|---|---|
| [requirements-log.md](requirements-log.md) | record | The owner's questions, answers and opinions, verbatim (R1–R32) |
| [decisions.md](decisions.md) | final | Decisions D1–D131 (D111–D119: the design of Phase 2; D120: step 2a; D121–D128: step 2b; D129–D130: step 2c; D131: step 2d) |
| [open-questions.md](open-questions.md) | all answered | Short answers to all questions, facts only the owner can give |
| [architecture.md](architecture.md) | design v3.9 | Overview, flows, robustness, deployment, ops, phases |
| [code-guide.md](code-guide.md) | v2.11 | **How the code is built**: layers, modules, patterns, three requests step by step, where new code goes |
| [administration.md](administration.md) | v1.9, started | **How you run the game**: admin endpoints, database commands, what to do in typical situations |
| [services.md](services.md) | design v3.6 | Domains → services, communication (REST + outbox events), project layout, scaling |
| [progression.md](progression.md) | design v2.1, started | Battle levels/stats/31-class tree/buffs (from the client); player level, grade, cannon features, class unlocks |
| [progression-diagrams.md](progression-diagrams.md) | design v1 | All flows of level, grade, cannon, classes, exp and gems as diagrams |
| [progression-plan.md](progression-plan.md) | confirmed | Why the numbers of levels, grades, prices and gems are like this, time plan per player type; calculated with `economy-model.js` |
| [tank-classes.md](tank-classes.md) | extracted | All 31 tank classes from the client: tree, stats, barrels, recoil, bullets, drones, client bugs, server rules |
| [movement-and-physics.md](movement-and-physics.md) | extracted | Movement of tanks, bullets, drones, shapes; contacts; camera view; AI; formulas for the server |
| [client-code-flows.md](client-code-flows.md) | extracted | How the original client works: start, online connection, one life, exp, stat formula, hits, hidden AI rules, bugs |
| [client-assets.md](client-assets.md) | extracted | Screens, 50 skins, colours, effects, sounds, saved data, store products, work list for our client |
| [economy-and-shop.md](economy-and-shop.md) | design v1.5, started | Blue/red gems, wallet, payment orders, shop catalog, equipment, VIP |
| [guild.md](guild.md) | design v1 | Guild roles, membership, level/stats/board, treasury and payouts, leader commands |
| [guild-battles.md](guild-battles.md) | design v1 | Guild vs guild: ranked wars, challenges, 4-guild clash, contests (season, points event, tournament), rewards, failure handling |
| [liveops.md](liveops.md) | design v1.2 | Daily/overall quests, reward boxes (daily login, birthday, holiday), news |
| [lobby.md](lobby.md) | design v3.5, `/play` built | Presence, login activity, friends, party, guild channel, quick chat/emotes, matchmaking |
| [realtime-and-rooms.md](realtime-and-rooms.md) | v5.4, built up to step 2d | **The game-server** (Phase 2): rooms, threads, the tick, view, bots, results and spool, internal API, operations, tests, load test |
| [game-protocol.md](game-protocol.md) | v1.4, built | **The realtime protocol, the contract for the client**: messages and bytes, connection, prediction, limits, traffic |
| [protocol-vectors.json](protocol-vectors.json) | made by the code | Every message and two packets as fields and bytes, for the client's tests (`game-protocol.md` §12) |
| [game-data.md](game-data.md) | v1.0, built | **The game data files**: every field of classes, levels, movement, bullets, drones, buffs, shapes, modes; checks; how to change a value |
| [ranking.md](ranking.md) | design v1.0 | Results, statistics, leaderboards (periods, seasons), copy of the card, rewards per life in player-service |
| [game-modes.md](game-modes.md) | design v3.2 | FFA, 2/4 Teams, Tag, Maze, Domination, Guild War, Guild Clash; capacity mix |
| [http-api.md](http-api.md) | draft v4.0, started | REST API per service, JWT auth |
| [database.md](database.md) | design v4.4 | Database rules: schemas, changing tables by hand, transactions, events, sizes, settings, backup |
| [database-schema.md](database-schema.md) | in SQL files | All 91 tables on one page and how they belong together. The columns are in `backend/<service>/db/schema.sql` |
| [database-review.md](database-review.md) | done | What was wrong in the earlier database design, and the test results |
| [windows-eclipse.md](windows-eclipse.md) | v1 | **Develop on Windows with Eclipse 2020-06, offline**: setup, daily work, change a table, release |
| [build-and-offline.md](build-and-offline.md) | implemented (build) | Dev server, offline Maven, release, RHEL 9 rehearsal plan |
| [client-protocol.md](client-protocol.md) | legacy reference | Original client's SFS2X protocol and game constants |
