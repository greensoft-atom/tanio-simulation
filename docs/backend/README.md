# Backend design docs

**New here? Start with [getting-started.md](getting-started.md)**: the project in five minutes and to-do lists for your role.
The record of the project is `requirements-log.md` (what the owner asked for, verbatim), `decisions.md` (what was decided) and
`open-questions.md` (short answers to all questions, and the facts that are still missing).

| Doc | Status | Content |
|---|---|---|
| [getting-started.md](getting-started.md) | v1 | **Start here**: the project in five minutes, the words, to-do lists per role (Windows and Eclipse, the dev server, the Unity client, admin and operator), the first changes, the rules, problems, which doc answers what |
| [requirements-log.md](requirements-log.md) | record | The owner's questions, answers and opinions, verbatim (R1–R44) |
| [decisions.md](decisions.md) | final | Decisions D1–D199 (D111–D119: the design of Phase 2; D120: step 2a; D121–D128: step 2b; D129–D130: step 2c; D131–D132: step 2d; D133–D134: step 2e; D135: step 2f; D136–D145: the design of Phase 3; D146–D147: step 3a; D148–D149: step 3b; D150–D151: step 3c; D152–D153: step 3d; D154–D156: step 3e; D157: step 3f; D158–D166: the design of Phase 4; D167: step 4a; D168: step 4b; D169: step 4c; D170: step 4d; D171: step 4e; D172–D173: step 4f; D174–D175: step 4g; D176–D179: step 4h; D180–D186: the design of Phase 5; D187: the design of Phase 6; D188: step 6a; D189–D191: step 6b; D192: step 6c; D193: the review of the 6b fixes; D194: the RHEL 9 rehearsal in Docker; D195: the C# client library; D196: its sockets; D197: its last review; D198: the beginners' guide and the check of all docs; D199: the Windows Maven folder in Git) |
| [open-questions.md](open-questions.md) | all answered | Short answers to all questions, facts only the owner can give |
| [architecture.md](architecture.md) | v4.3, Phases 1–7 built | Overview, flows, robustness, deployment, ops, phases |
| [code-guide.md](code-guide.md) | v2.13 | **How the code is built**: layers, modules, patterns, three requests step by step, where new code goes |
| [administration.md](administration.md) | v2.9, built | **How you run the game**: admin endpoints, database commands, what to do in typical situations |
| [services.md](services.md) | v4.2, built | Domains → services, communication (REST + outbox events), project layout, scaling |
| [progression.md](progression.md) | v2.2, built | Battle levels/stats/31-class tree/buffs (from the client); player level, grade, cannon features, class unlocks |
| [progression-diagrams.md](progression-diagrams.md) | v1.1 | All flows of level, grade, cannon, classes, exp and gems as diagrams |
| [progression-plan.md](progression-plan.md) | confirmed | Why the numbers of levels, grades, prices and gems are like this, time plan per player type; calculated with `economy-model.js` |
| [tank-classes.md](tank-classes.md) | extracted | All 31 tank classes from the client: tree, stats, barrels, recoil, bullets, drones, client bugs, server rules |
| [movement-and-physics.md](movement-and-physics.md) | extracted | Movement of tanks, bullets, drones, shapes; contacts; camera view; AI; formulas for the server |
| [client-code-flows.md](client-code-flows.md) | extracted | How the original client works: start, online connection, one life, exp, stat formula, hits, hidden AI rules, bugs |
| [client-assets.md](client-assets.md) | extracted | Screens, 50 skins, colours, effects, sounds, saved data, store products, work list for our client |
| [economy-and-shop.md](economy-and-shop.md) | v1.7, built | Blue/red gems, wallet, payment orders, shop catalog, equipment, VIP |
| [guild.md](guild.md) | v1.7, built | Guild roles, membership, level/stats/board, treasury and payouts, leader commands; what Phase 3 builds; the treasury as built |
| [guild-battles.md](guild-battles.md) | v1.6, built (4g–6a) | Guild vs guild: ranked wars, challenges, 4-guild clash, contests (season, points event, tournament), rewards, failure handling |
| [liveops.md](liveops.md) | v1.6, built | Daily/overall quests, reward boxes (daily login, birthday, holiday), news |
| [lobby.md](lobby.md) | v4.3, built | Socket, presence, login activity, friends, blocks, party, playing together, quick chat/emotes, matchmaking |
| [realtime-and-rooms.md](realtime-and-rooms.md) | v6.1, built | **The game-server** (Phase 2): rooms, threads, the tick, view, bots, results and spool, internal API, operations, tests, load test |
| [load-test.md](load-test.md) | v1.1, run on the dev server | **The load test** (step 2f): the test program, the runs, what they changed, the capacity of the production host |
| [game-protocol.md](game-protocol.md) | v1.10, built | **The realtime protocol, the contract for the client**: messages and bytes, connection, prediction, limits, traffic |
| [protocol-vectors.json](protocol-vectors.json) | made by the code | Every message and two packets as fields and bytes, for the client's tests (`game-protocol.md` §12) |
| [game-data.md](game-data.md) | v1.2, built | **The game data files**: every field of classes, levels, movement, bullets, drones, buffs, shapes, modes; checks; how to change a value |
| [ranking.md](ranking.md) | v1.8, built | Results, matches, statistics, leaderboards (periods, seasons), copy of the card, rewards per life in player-service |
| [game-modes.md](game-modes.md) | v4.1, built | FFA, 2/4 Teams, Tag, Maze, Domination, Guild War, Guild Clash; capacity mix |
| [http-api.md](http-api.md) | v4.1, built | REST API per service, JWT auth |
| [database.md](database.md) | v4.7 | Database rules: schemas, changing tables by hand, transactions, events, sizes, settings, backup |
| [database-schema.md](database-schema.md) | in SQL files | All 94 tables on one page and how they belong together. The columns are in `backend/<service>/db/schema.sql` |
| [database-review.md](database-review.md) | done | What was wrong in the earlier database design, and the test results |
| [windows-eclipse.md](windows-eclipse.md) | v1.1 | **Develop on Windows with Eclipse 2020-06, offline**: setup, daily work, change a table, release |
| [build-and-offline.md](build-and-offline.md) | v1.1, built | Dev server, offline Maven, release, RHEL 9 rehearsal in Docker |
| [operations.md](operations.md) | built (3f), rehearsed on RHEL 9 | **The app host**: release file, first installation, deploy and rollback, backups and the binlog copy, restore, runbooks, the rehearsal |
| [csharp-client.md](csharp-client.md) | v1.3, built (Phase 7) | **The C# library for the Unity client**: REST, lobby socket, game socket; targets, layout, threads, tests, steps |
| [client-protocol.md](client-protocol.md) | legacy reference | Original client's SFS2X protocol and game constants |
