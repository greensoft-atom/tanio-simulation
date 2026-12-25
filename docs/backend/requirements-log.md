# Requirements Log (owner's words)

Every question, answer and opinion from the project owner, **verbatim** (typos kept), in the order
given. This is the source record: `decisions.md` holds what was decided from it, and
`open-questions.md` holds what still needs an answer. When a later entry changes an earlier
one, the later entry wins; the "Result" lines point to the decisions it produced.

---

## R1 · 2026-12-14 08:22 UTC: project brief

```text
game backend developement with java, mysql and nginx.
I want to make game backend project for mobile game multiple players online game ( com.rappidstudios.tankwar, War.io Tanks !, https://play.google.com/store/apps/details?id=com.rappidstudios.tankwar, https://apkpure.com/war-io-tanks/com.rappidstudios.tankwar ).
This game is also similar to depio(diep.io, web browser based game)
And mobile client app's assets was unzipped and decompiled unity project.

My backend server specs:
- redhat linux 9
- java 1.8.0292
- mysql 8.0.28
- nginx 1.18.0

I want to this project to be simple and clear and easy to operate, but correct and defailed features with high performance and capacity and availabilites and robustness, with strong and stable architecture and design and code implementaton patterns.

Please think of it, and please give me your questions.
If you have confirmed items and ideas, please try to write them in proper places.
```

Result: D7, the doc set in this folder.

## R2 · 2026-12-14 09:12 UTC: answers to the first questions

```text
- I want to create own server with java
- mobile client app could be edited and rebuilt and could be managed separately from the origin game app.
- mysql should be database for the whole game world, but not for temprary socket session stream like data.
- I'm assume about 2000 playser online.
- you should suggest proper number for players, shapes, diamonds per room, and how many rooms, how to implement a room, etc.
- backend server is full responsible for critical and cheat checking and playing rule checking things
- current nginx 1.18 has no stream module, and I think it would not possible to add/modify it for nginx on current machine
- we should be fixed on current java, mysql, nginx vesion
- build tool: maven, compatible java1.8.0292, and I want to have all required maven repositories and packaged to be kept in local disk can be working in fully offline internet.
- no git hosting and CI,
- deployment: plain systemd + fat JARs, no docker and no podman
- not need Micrometer + Prometheus

And I think there also should be http api endpoints for client app, such as user character profile page, shopping( cannon, avatar, cannon shape, experience points box), leaderboard, etc for multiple online games.
```

Result: D1–D12, room sizing in `realtime-and-rooms.md` §3.

## R3 · 2026-12-14 10:26 UTC: second answers

```text
- question 8. Build machine: -> yes, agree with you. I want it could be in full offline and project inside locally for dev.
- also, we should have mysql installed on this our own dev server.
- not need domain, client will communicate with server though public ip.
- it's okay for ws:// ( for speed and not complexity) and (http:// and https://)
- Unity could be upgraded to 2019
- the original client's protocol: I'm not sure it sould be reserved kept or not. but I want to optimized traffic amount for my new game and backend.
- login: guest login by username and password, no need google/social, etc. and we shuold use jwt token for authenticated user's access request for backend apis.
- player would have experience stats, required condition for leveling up / increasing his cannon's features
- Gameplay modes; free-for-all and other online modes, you can see them in docs/mobile-client/guides/diep_web.md.
- db persistence layer: I'm not good ant Flyway and not easy to use such migration, let me edit schema and tables flexible, of course It would be updated on persistence codes ( dto, entity, repository, service ..etc java specific coding patterns)

- And I think there should be a lobby, that can be used to track user's login activities and status online/offline, and status which rooms they are in currently, sending emoticon and choosen predifined chat message to users, firends, team members, etc.

I want to this backend project to be not a sinlge huge mono repo style project, I want they could be distributed in domain driven design principle proper for game world implementation, but not too complex microservice architecture. but flexible and scaleable per each needs.
```

Result: D13–D23.

## R4 · 2026-12-14 10:35 UTC: Docker as a test environment

```text
what about use docker for redhat 9 environment and install mysql and java and nginx inside that docker for our dev simulation and testing? but not for  deploy (I'm not using docker for deployment)
```

Result: proposal in `build-and-offline.md` §6. Waiting on approval to install Docker Engine (Q4).

## R5 · 2026-12-14 10:53 UTC: nginx in tools/

```text
I think we should also have nginx inside tools/?
```

Result: D24.

## R6 · 2026-12-14 11:02 UTC: working agreement

```text
you can commit and push by your self into main branch
```

Result: work is committed and pushed to `main` after each finished piece of work.

## R7 · 2026-12-14 22:06 UTC: game features, economy, guild

```text
- REST: spring mvc or spring boot, which is proper and easy to use option?

- My profile page: player can upgrade his cannon features level and stats, and can choose avatar and cannon shape, and can euip items.

- Sandbox: we don't need this feature
- Parties: what did you mean? this is temprary for game/room? I think we need team logic ( guild ) persisted. Of course there would be present/vice-present, join request, accept, invite, exit, kick. etc. And team( guild) would have level and stats and team leaderboard. team leader would share the team's rewards gained in team based matches with every team mebers and he would assing specific amounts to each member. team leader can send broadcast chat/emote messages to team members to control them in battle rooms, etc.
- you may should know more detail about player's grade and level. every 5 times level up would raise the grade 1. and each level up would let the one of the cannon features stats upgradable.
and with every fifteen levels, you get to choose a new tank class with special features.
- regarding the upgrading and progression and tank class and the overall features and their tree, you should read mobile client guides, assetripper's scripts and property and assets files in detail, or you could do web search and scrapping for them.
-  currency: blue gem and red gem
both can be bought with real money, but red gem is more expensive one. blue gem can be earned in some rewards and can be transformed from red gem.
some shop items can be bought by red gem only and some can be bought by blue gem only, and some can be bouth by both gem.
and they can be used to upgrade cannon features grades and level
- we use our own payment api, don't need google pay/ apple pay / other payment services, for now just implement player's wallet management logic after payment call reply ( assume there would be success response from the payment api), and then in game gem usage/rewarding logic.

- shop:
-- exp box: there are several kinds of exp box having variety of exp stats and price that can be applied to player when he buy it.
For your info, player's level can be upgraded by gaining more exp points though matches or by buying them in shop.
-- cannon shapes: there are several cannon shapes, which can be  bought red gem only and blue gem only. And each cannon shape has a restriced buy condition for any specific player level. So any user having lower level than the condition, can not buy that cannon shape.
-- avatar: similar to cannon shapes, it's used for player appearance in game world ( in leaderboard, player list, chat, etc)
-- equipments: items such as level up(can help player to raise his level rapidly in battle rooms ), mine( to damage the enimies when they collide), camouflage net( to hide himeself) and detection scope( to detect hidden enimies and mines)
-- special goods: some kinds of discount seiling items in package box

- quests: daily quest and overal guest
-- quest example: to kill 10 enimies, to take part in FFA for 30 mins, etc. every quest done would give rewards to player.

- rewards: daily login, birthday, holiday rewards. player can claim rewards by click reward box.

- news: system and admins would post news and mobile client would fetch news list and show them in the recent order.

- the high active users ( high consuming gems ) would get bonus, example more daily rewards and more stats increase, etc.
```

Result: D25–D38. New docs: `progression.md`, `economy-and-shop.md`, `guild.md`, `liveops.md`.
New questions: Q11–Q19.

Answers to the two questions in R7:
- **"spring mvc or spring boot?"** Both, because they aren't alternatives. Spring Boot is the
  application framework: it handles startup, configuration, the embedded Tomcat and the fat JAR.
  Spring MVC is the web layer inside it: `@RestController`, request mapping and validation. Every
  service uses Spring Boot 2.7.18 with `spring-boot-starter-web`, which is Spring MVC (D25). The
  other web option, Spring WebFlux, is reactive. It's harder to write and debug, and it brings no
  benefit at 2,000 CCU with JPA/JDBC, which are blocking anyway.
- **"Parties: what did you mean?"** A party was a **temporary** group of 2–4 players formed in
  the lobby so they enter the **same room and team** together. It's in memory only and disappears
  when the members log out. It is not a guild. The persisted team you describe is now the
  **guild** (D27, `guild.md`). Whether to also keep the temporary party is Q11.


## R8 · 2026-12-15 03:29 UTC: guild vs guild and contests

```text
for game mode, I want to have guild vs guild, guild based matches, contests etc.
```

Result: D40–D43. New doc: `guild-battles.md`. New question: Q20.

## R9 · 2026-12-15 03:36 UTC: study the tank class assets

```text
for the canon class upgrades, you can check this resources and their usage in client codes. please have detailed analysis and study and extract them, and write into dodcs.

docs/mobile-client/assetripper/ExportedProject/Assets/Resources/base upgrades/simplecanon
```

Result: `tank-classes.md`, data in `docs/mobile-client/extracted/`. New question: Q21.

## R10 · 2026-12-15 03:42 UTC: study movement and transitions

```text
And for the canon, bullet, enemy, objects movement and transition logic, you can see and learn adn extrac them in c# code scripts files, under docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/

especially such files, 

docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/BulletInfo.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/BulletLogic.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/BulletMovement_Multiplayer.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/BulletMovement_Shop.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/BulletMovement_Singleplayer.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/BulletMovement.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/BulletPoolManager.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/CannonType.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/CannonInfo.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/GameController.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/Joystick.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/ScreenShotsManager.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/ShootManager_Shop.cs
docs/mobile-client/assetripper/ExportedProject/Assets/Scripts/Assembly-CSharp/ShootManager.cs
```

Result: `movement-and-physics.md`; corrections in `tank-classes.md`, `realtime-and-rooms.md` and `client-protocol.md`.
New question: Q22.

## R11 · 2026-12-15 04:01 UTC: study the whole client

```text
And please read and seek and study the client code scripts and assets resources for more detailed and concrete infomation and values and logics and code algorithem flows, under docs/mobile-client
```

04:03 UTC:

```text
I've upgraded opus model effort to extra-high, please work in effortly
```

Result: `client-code-flows.md`, `client-assets.md`, data in `docs/mobile-client/extracted/game-data.json`. Corrections:
health at level 1, skins are one slot, results are saved when a player leaves. New questions: Q23, Q24.

## R12 · 2026-12-15 04:27 UTC: default answers for the open questions

```text
I want you answer default answers for open questions so far, as it to be reasonable and meaningfull
```

Result: D44–D65 answer Q3–Q24. They were chosen by the assistant, not by the owner. Changed compared with the earlier
proposals: bots are on in rooms with few players (D47), one class choice as a start gift (D53), daily limit for guild
income (D57), mine damage in percent (D58), tournaments with equal stats (D61), bullet range depends on the class (D62).

## R13 · 2026-12-15 04:50 UTC: check the database design

```text
yes, please check db related info and structure and archtiecture in detail. 
just check and review and documentation, not coding yet.
```

05:25 UTC (about the restore test):

```text
restore loading is so long? why long? what do you think?
```

Result: `database-review.md` (findings and tests), `database-schema.md` (all tables), `database.md` rewritten, D66–D73. No code was written.

## R14 · 2026-12-15 05:37 UTC: grade, level and stats

```text
okay, but for now,

regarding to grade/level/stats:

player and cannon, features has grade or level or stats values.

Please tell me about them what you know and what you think of them as much as you can, in detail and concretely.

let me read and confirm or fix or discuss.
```

Result: explained in the chat; open points Q25–Q29 in `open-questions.md`. Nothing is changed until the owner has answered.

## R15 · 2026-12-15 05:53 UTC: answers about grade, level and stats

The numbers belong to the five questions in the chat: 1 = Q25, 2 = Q26, 3 = Q27, 4 = Q28, 5 = Q29.

```text
1 both, 2 agree you idea, but not grade add real power,  3. not sure what meant, 4. yes, 5. okay for now but can be configured through db table or configs.

Anyway I want you think more carefully and practically concrete and economic and mathematically and progressionaly reasonable, recommend me usable and adaptable and understandable ideas, and you can show me that in full of diagrams and flows
```

Result: D74–D77. Q27 is explained again in `progression-plan.md`, together with a new plan for levels, prices and gems
(Q27, Q30–Q33 wait for the owner). The plan was also shown as a page with diagrams and a calculator.

## R16 · 2026-12-15 09:33 UTC: the progression plan is confirmed

The answer to the five changes in `progression-plan.md` (Q27, Q30–Q33).

```text
all yes, and please update the related docs with new plan, and please write the diagram in .md fiile.
```

Result: D78–D82. All docs use the new numbers. The diagrams are in `progression-diagrams.md`.

## R17 · 2026-12-15 09:47 UTC: project structure and IDE

```text
okay, ready for coding and db schema works? if so I want to discuss how to compose project and how to use them in IDE. please let's discuss
```

Result: proposal in the chat: one main `pom.xml`, separate services, VS Code on the dev server.

## R18 · 2026-12-15 12:58 UTC: Eclipse on Windows

```text
I want to use eclipse 2020-06 (4.16), I want to develop and build and deploy workflows to be simple as possible as we can. maven based ( offline )  or  referrence dependecy jars in classpath, or any ways.

I want to develop in windows os, and export release fat JARs and deploy them on to redhat 9 OS and run them.

Of course you can work codings and your down run tests, debuggind, building, runnings on this machine, vs code and this claude session. 

But I want to pull this code on my windows and include/import them in eclipse and run.

What do you think?
```

Result: proposal in the chat: Maven instead of JARs in the classpath, 8 projects instead of 13, start with four of them. Replaces
the VS Code proposal. Two questions: does the Windows PC have internet, and is MySQL on that PC OK?

## R19 · 2026-12-15 13:14 UTC: go ahead, no internet on Windows

```text
yes, windows has no internet access
```

Result: D83–D86. First code: `tanio-common`, `identity-service` (register, login) and `player-service` (own profile), SQL files of all
four databases, Eclipse run configurations, the ZIP for Windows and the guide `windows-eclipse.md`.

## R20 · 2026-12-20 02:30 UTC: check cannons, bullets and movement again

```text
please check client code for canon types and bullet types and movmment again in detail
```

Result: all values in `tank-classes.md` and `movement-and-physics.md` were checked again against the client code, the prefabs
and the scenes, and they were correct. New in the docs: there is only one bullet type; net recoil per class (four classes are
pushed forward); when a bullet takes its stats; frame-rate effects on fire rate; how hits worked in multiplayer; drone speed and
hit boxes. Two new client bugs (`client-code-flows.md` §11, bugs 9 and 10). D87.

## R21 · 2026-12-21 09:30 UTC: more about drones and Soultaker

```text
more detail about Drones and Soultaker
```

Result: `tank-classes.md` §6 is now detailed: life of a drone, hits, simulated damage, online messages. Two more client bugs
(`client-code-flows.md` §11, bugs 11 and 12). Three proposals wait for an answer: Q34–Q36 in `open-questions.md`.

## R22 · 2026-12-21 09:44 UTC: drones and Agility

"All yes" answers the three drone proposals (Q34–Q36). "Keep as original" answers the question whether Agility gives the full
+40 % top speed or about +20 % as in the original.

```text
all yes, and please keep as original
```

Result: D88–D90.

## R23 · 2026-12-21 09:50 UTC: code structure, layers and patterns

```text
before coding, please let me know the code structure and architecture of the service, each layer, each coding pattern well known, etc
```

Result: new file `code-guide.md`, checked against the code. It lists four weak points (§11); two of them should be fixed before the
next feature.

## R24 · 2026-12-21 10:00 UTC: modules first, database management, administration

Answer to the proposal of the new module order (R23).

```text
modules first, coding works is not urguent for me, but I want to stable and easy and clear and enough featured but not too complex code architecture and db management and administration endpoints
```

Result: D91 and D92 are done: new module order in `player-service`, automatic check of the structure rules, the database command
`check`. D93 is a proposal: `administration.md`, only designed, not coded.

## R25 · 2026-12-21 10:15 UTC: go ahead with the administration design

```text
yes, I agree detailed and enough admin design, please go ahead
```

Result: D93 confirmed, D94. Coded: token refresh, logout, password change; in every service status, admin history and settings; for
accounts search, details, ban, unban, logout and password reset. Automatic tests of the whole services with a real MySQL.

## R26 · 2026-12-21 12:00 UTC: go ahead with events, cannon upgrades and wallet

Answer to the proposal "events between the services, the cannon upgrades and the wallet, including their admin endpoints".

```text
yes, please go ahead as your thought, but be correct and detailed and concrete and clean
```

Result: D95–D97. Coded: events between services (outbox and inbox), so a ban works in `player-service` within a second; wallet with
history and converting; VIP points; upgrades of the 8 cannon features; repeated requests are answered once; repeat after a deadlock;
nightly deletion of old rows. For admins: player search, player page, gem history, give or take gems, dead events. 86 automatic
tests, plus a live test with two instances of each service, hard stops and a receiver that was down.

## R27 · 2026-12-21 13:10 UTC: review of the work so far

```text
could you review current works done so far, for readability and clearity and maintainable?
```

Result: review by the author and by an independent reader. 11 open points in `code-guide.md` §11 (no. 10–20), four of them confirmed
with a test. No code was changed.

## R28 · 2026-12-21 13:30 UTC: repair the 11 points, then build the shop

Answer to the question "Shall I fix all 11 points now, including removing the repeated columns from the table document, and start the
shop after that?".

```text
fix all 11 point and start the shop after tha
```

Result: D98–D99, all 11 points are repaired (`code-guide.md` §11). Then the shop: catalog, purchase, inventory, loadout, exp and level-ups,
tank classes, and the admin endpoints for items, purchases and offers (D100–D102).

## R29 · 2026-12-22: build the payment

Answer to the question "Shall I build the payment part next, as it is designed there?" (orders for gem packs with a test payment,
the admin endpoints for orders, a nightly check of all gem balances; `economy-and-shop.md` §3).

```text
Yes, please go ahead, but please keep code to be clean and easy to read and maintainable and scaleable and administratable
```

Result: D103–D105. Gem packs, orders, the test payment, the signed message of the payment API, a job that asks about open orders, the
admin endpoints for orders (list, details, accept, refuse) and the switch `payment.enabled`. Every night the job `nightly-checks`
compares all gem balances with their history and looks for payments and events that need a person (`economy-and-shop.md` §3,
`database.md` §11).

## R30 · 2026-12-22: the other items of phase 1

Answer to the question "Next, I suggest the small items left in phase 1: the config the client loads at start (`GET /config`), the
level rules for the client, changing the nickname, and the route for a player's public stats. Shall I do these next?".

```text
yes, please go ahead with items in phase 1
```

Result: D106–D110, phase 1 is complete. `GET /config` with the switches for maintenance and the lowest client version; the own
devices, the own logins and deleting the account; nickname with a word filter, birthday, the public card, the rules for the client;
the admin nickname reset. nginx sends the stats of a player to ranking-service, and the dev MySQL locks like production.

## R31 · 2026-12-22: design of phase 2

Answer to the end of the message about R30: "Please confirm decisions D106–D110 … Next is phase 2, the realtime core: the network
protocol, the game server, the free-for-all mode, bots, and match results going to ranking and rewards. It's a big new area, so I'd
write its design first, as we did before. Shall I start with that design?".

```text
okay, agree, but be carefull and be intelligent and be clean and clear and concrete and please be professional expertise level.
```

Result: D106–D110 are confirmed. The design of Phase 2: D111–D119, the new `game-protocol.md` (the contract for the client) and
`ranking.md` (results, statistics, boards, rewards per life), `realtime-and-rooms.md` v4.0 (the game-server), the matchmaking of
Phase 2 in `lobby.md` §4.1–§4.3, the six steps and the targets in `architecture.md` §7. No code was changed.

An independent review of the design found 3 blockers, 7 important and 8 small points; all were checked and fixed before the commit.
The biggest changes: `Volley` carries class and level; a reconnect is `/play` and a takeover (no resume message); input numbers
start again on every connection; slow players are found by the tick in `Input`; the lobby remembers unused tickets, so one account
can't have tanks on two nodes; no fixed player exp per kill (kill farming); `ProfileChanged` carries `hidden` (D113–D118).

## R32 · 2026-12-22: step 2a, the library tanio-game

Answer to the end of the message about R31: "Please confirm decisions D111–D119 … Shall I start coding step 2a?".

```text
yes, go ahead step 2a
```

Result: D111–D119 are confirmed. Step 2a is built (D120): the library `tanio-game` with the game data files and their checks
(`game-data.md`), the protocol reader and writer with all messages of `game-protocol.md`, the join ticket, the life result, and the
test vectors for the client (`protocol-vectors.json`). The class tree moved from `tanio-common` to `tanio-game`; player-service
reads the same `classes.json` as the game-server, and `GET /config` takes the game data version from `version.json` (the setting
`gamedata.version` is deleted by a change file).

## R33 · 2026-12-22: step 2b, and all further steps without stopping

Answer to the end of the message about R32: "Do you agree with decision D120, and shall I start step 2b, the game-server itself
(connections, rooms, the tick, FFA)?".

```text
yes, go ahead st3p 2b.

And please go to the all steps and phase by your review and decision and checking and design and critical thinkings and correct implementation, keep those in your mind.

Please go none stop workings
```

Result: D120 is confirmed. The assistant goes through the steps of `architecture.md` §7 one after the other without waiting: it
designs what is missing, decides (decisions "chosen by the assistant"), reviews each step critically, tests, documents, commits and
pushes. It stops only for what needs the owner (money, outside accounts, facts only the owner knows).

Later in the same round the owner added:

```text
and also, you should commit and push by your self.
```

Result: the assistant commits and pushes every step itself, as already agreed in R6, after a scan for secrets.

## R34 · 2026-12-22: can the work go on with the editor window closed?

Asked during step 3a:

```text
can I close this vscode window and this claude session could be closed? I want your all doing works and jobs and further schedules works to be done by yourself, background if this window forced to closed.
```

Answer: no. Closing the editor window ends the assistant's session; the files on disk stay, so nothing is lost, but the work
stops. To let it go on without the window: close the window first (so two sessions never change the same files), then on the
server start a terminal multiplexer (`tmux new -s claude`), go to the project folder and resume the same conversation with the
Claude Code command line (`claude --resume`, the program inside the editor extension's folder), with the same permission mode;
detach with Ctrl-b d and come back with `tmux attach -t claude`. Cloud sessions can't do this work, as it needs this server's
MySQL and offline tools. Result: no change to the plan; the assistant keeps working through Phase 3 as agreed in R33.

## R35 · 2026-12-23: go on through all phases

Asked after step 3d, when the assistant had stopped at the end of its turn:

```text
what is going on? please to ahead to the all phases by your self
```

Answer: step 3d (equipment in battle) was done and pushed; the assistant had ended its turn after a timer tool told it to, and
didn't continue on its own. Result: the assistant goes on with steps 3e (guilds) and 3f (release) and then the later phases of
`architecture.md` §7 without waiting, as agreed in R33. It still asks only for what needs the owner, such as the OK to use Docker
for the RHEL 9 rehearsal in 3f.

## R36 · 2026-12-25: go ahead with all phases after Phase 5

Asked after Phase 5 was done, when the assistant offered three things to do next (the room reserve for tournaments, a design
for a new Phase 6, a review of the whole system before launch):

```text
please go ahead with all phases
```

Answer: all three, as one Phase 6 "launch readiness" (D187): 6a the room reserve for tournaments (D188), 6b a review of the
whole system with its fixes, 6c the data kept and cleaned, and a launch checklist. Result: the assistant designs and builds
Phase 6 in the way of R33 (its own decisions, a review of each step, tests, docs, commit and push) and asks only for what needs
the owner.

## R37 · 2026-12-25: go on by yourself

Sent during step 6b, while the reviews of the whole system ran:

```text
go on all phases by your self
```

Answer: yes, as in R33, R35 and R36. Result: no change to the plan; the assistant goes on with 6b and 6c without waiting.

## R38 · 2026-12-25: Docker for the RHEL 9 rehearsal

After Phase 6, to the question whether Docker may be used on the dev server for the RHEL 9 rehearsal:

```text
yes, you can use docker for RHEL 9 rehearsal
```

Answer: the open question 2 is answered. Result: Docker Engine (the Ubuntu package `docker.io`) is installed on the dev server, and
the rehearsal of `build-and-offline.md` §6 runs: a RHEL 9 container (UBI 9 with systemd) as the app host, as root with the user
`tanio`, nginx 1.18 built there from source, and the release deployed with `tanio deploy`. Docker stays on the dev server only (D10).
Install, releases, rollback and restart under load, backup, restore and a reboot all work (`operations.md` §10.2). It found and
fixed the CPU weight of the game nodes, two faults of `tanio` and the rights of the restore user (D194). Two JVM crashes on aarch64
are open: on an aarch64 production host a newer 8u build is needed (`open-questions.md` §2 row 1).

## R39 · 2026-12-25: a C# client library

After the RHEL 9 rehearsal:

```text
okay, so done? Then I want you help me to write some client side c# code scripts for all ws messaging and api calls, what do you think?
```

Answer: yes, as Phase 7: one C# library for every REST call, the lobby socket and the game socket, generated from the services'
OpenAPI where it can be, and tested against the protocol vectors and the running dev servers (`csharp-client.md`, D195). The
.NET SDK for building and testing it on the dev server is in `tools/dotnet` (outside git, like the JDK; Unity doesn't need it).

## R40 · 2026-12-25: Unity 2019 and .NET 4.x

```text
assume that we use Unity 2019 and about .NET 4.5
```

Answer: the library targets .NET Standard 2.0 with C# 7.3, which Unity 2019 runs in both of its API levels (.NET 4.x and
.NET Standard 2.0), with Mono and IL2CPP. No packages and no reflection, so IL2CPP needs no `link.xml` (`csharp-client.md` §1).

## R41 · 2026-12-25: NativeWebSocket?

```text
What about using NativeWebSocket for ws library for Unity c# client?
```

Answer: not as the default. On Android and iOS NativeWebSocket (2.0.8) is a thin layer over the same `ClientWebSocket` that the
library uses; what it adds is WebGL. It keeps 4xxx close codes, but it doesn't give the close reason, a send error or a connect
timeout, and its queue has no limit. So the library has its own small wrapper behind `IWebSocket`; NativeWebSocket can be put
behind the same interface with a small adapter if a WebGL build is ever wanted (`csharp-client.md` §1).

## R42 · 2026-12-25: UnityWebRequest?

```text
for http call, what about using UnityWebRequest?
```

Answer: yes, for the game. It uses the phone's own network stack, needs no extra code in the build and is Unity's own API. It
works only on the main thread, so the transport moves each call there. The tests on the dev server, where there is no Unity, use
`HttpClient` behind the same `IHttpTransport` (`csharp-client.md` §1, §7).

## R43 · 2026-12-25: a guide for beginners, and a check of all docs

```text
Please check all docs and write all needs for new beginners for this project in detail and in kindly and easy to read and easy to follow to dos.
```

Answer: a new page, `getting-started.md`: the project in five minutes, the words, a path per role (Windows and Eclipse, the dev
server, the Unity client, admin and operator), to-do lists with what you should see, the first changes, the rules, how work goes
from the offline PC back to the dev server, problems and which doc answers what. Every doc was checked against the code by four
independent readers; what was out of date is corrected (D198).

## R44 · 2026-12-26: keep the whole Windows Maven folder in Git

```text
added windows local m2 repo folder, don't ignore it. we need it to keep in this repo
yes, I wan to keep all files in eclipse_mysql/local_m2/.m2, please do not ignore them completely
do not think complex, just do what I asked, please do not ignore any files in that folder
I've pushed that local_m2 from another machine
```

Answer: `.gitignore` now ends with `!/eclipse_mysql/local_m2/.m2/**`, so nothing in that folder is ignored. The owner's push had
no JARs (the rule `*.jar` skipped them); the same 535 JARs were added from the dev server, each one checked against its `.sha1`
file (D199).
