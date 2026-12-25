# Getting Started: a Guide for New Team Members

Status: **v1** (2026-12-25, R43, D198). Welcome! This page is your map of the project. You don't have to read all 36 docs
first. Find your role in §3 and do its to-do lists from top to bottom. Each step says what you should see when it worked (✔) and
what to do when it didn't (✘). Tick the boxes as you go. When a step fails in a way this page doesn't describe, write down the
whole message and tell the team: then this page gets better for the next person.

## 1. The project in five minutes

**What it is.** The server side of a multiplayer tank game for phones, in the style of diep.io. A player drives a tank, shoots
shapes and other tanks, gets exp and grows during a battle, and keeps progress between battles: levels, gems, tank classes, items
and a guild. The target is about 2,000 players online at the same time.

**Where it comes from.** The game first had a Unity 2017 client made by another studio. Its decompiled code is in
`docs/mobile-client/`, and we studied it to keep its rules (`tank-classes.md`, `movement-and-physics.md`, `client-code-flows.md`).
Its old online part (SmartFox) is replaced by our own servers and protocols. The server decides everything
("server-authoritative"): the phone only sends input and shows what the server sends.

**The programs.**

```
 phone: the Unity game + our C# library (client/)
   │ REST /api/v1 (JSON)          lobby socket /ws/lobby (JSON)          game socket /ws/game/<n> (binary)
   ▼
 nginx: one address for everything (dev :8080 http and :8443 https, production :80 and :443)
   ├─► identity-service :8110 ─► MySQL tanio_identity   accounts, login, tokens, the start config
   ├─► player-service   :8120 ─► MySQL tanio_player     profile, levels, gems, shop, payments, quests, rewards, news
   ├─► ranking-service  :8130 ─► MySQL tanio_ranking    life results, statistics, leaderboards
   ├─► lobby-service    :8140 ─► MySQL tanio_social     who is online, friends, party, guilds, contests, choosing a room
   └─► game-server ×N   :9100+n   (no database)         rooms and battles, 20 steps per second
```

The four web services are Spring Boot programs. The game-server is a Netty program that keeps its battles in memory. Each web
service has its own database and never reads the tables of another one: it asks over HTTP or receives an event.

**One battle, step by step.**

1. The app asks `GET /api/v1/config` (no login needed): the lowest app version, maintenance, the version of the game data.
2. Login at identity-service gives an access token (30 minutes) and a refresh token. The C# library refreshes by itself.
3. `GET /api/v1/me` at player-service gives the profile. The very first call creates the player.
4. The app opens the lobby socket `/ws/lobby`: now the player is online, and friends, party, chat and guild news arrive there.
5. `POST /api/v1/play` at lobby-service chooses a room on a game-server and gives a one-time ticket.
6. The app opens the game socket `/ws/game/<n>`, sends `Hello` with the ticket and gets `Welcome`. Then the server sends the
   battle 20 times per second and the app sends its input.
7. When a tank dies, the game-server writes the result of that life. ranking-service counts it (statistics, boards), and
   player-service gives exp and gems for it.

**What is built.** All seven phases (the steps are in `README.md` and `architecture.md` §7):

| Phase | What |
|---|---|
| 1 | accounts and login, profile, levels, cannon upgrades, gems, shop, inventory, payments with a test payment, admin endpoints |
| 2 | the realtime core: the game protocol, the game-server with bots, `/play`, results and leaderboards, a load test with 2,000 test players |
| 3 | the lobby socket, friends, party, quick chat, 2 Teams, equipment in battle, guilds; release files, deploy, backups |
| 4 | daily rewards, quests, the web admin page, 4 Teams, Domination, the guild treasury, Guild War, Tag, Maze, Guild Clash |
| 5 | guild contests: seasons, points events, tournaments |
| 6 | launch readiness: a review of everything, data cleaning, the launch checklist, the RHEL 9 rehearsal in Docker |
| 7 | the C# library for Unity 2019: every REST call, the lobby socket, the game socket |

What is still open: §14.

**Fixed versions.** They match the production server. Never change one without the owner.

| Tool | Version |
|---|---|
| Java | 1.8.0_292: no Java 9+ API, so no `var`, no `List.of` |
| Spring Boot, Netty | 2.7.18, 4.1.115.Final |
| MySQL | 8.0.28 |
| nginx | 1.18.0 |
| Server | RHEL 9 with systemd. Each program is one "fat JAR" (a JAR with all its libraries inside); no Docker in production |
| Build | Maven, fully offline; no CI |
| IDE on Windows | Eclipse 2020-06 on a PC without internet |
| Game client | Unity 2019.4; the library is .NET Standard 2.0 with C# 7.3 |

**Folders.**

| Folder | What |
|---|---|
| `backend/` | the Java code: ten Maven projects. The parent `tanio-backend`, the five programs (`identity-service`, `player-service`, `ranking-service`, `lobby-service`, `game-server`), `tanio-common` (shared technical code), `tanio-game` (game data and protocol), `tanio-test` (test tools) and `loadtest` |
| `backend/<service>-service/db/` | `schema.sql` (all tables), `seed.sql` (start data), `changes/` (SQL for databases that already have data) |
| `backend/eclipse/` | the Eclipse run configurations (`1 setup`, `all services`, …) |
| `client/` | the C# library for Unity, its tests and the Unity files |
| `deploy/` | what goes to production: the `tanio` command, systemd units, nginx files, the admin web page |
| `env/` | scripts for the dev server |
| `eclipse_mysql/` | the installers of Eclipse 2020-06 and MySQL 8.0.28 for Windows (7-Zip parts), and in `local_m2/.m2` the Maven libraries, for the PC without internet |
| `docs/backend/` | all docs, this one too |
| `docs/mobile-client/` | the decompiled original client: only to read |
| not in Git | `tools/` (JDK, Maven, MySQL, nginx, .NET), `.m2repo/` (Maven libraries), `var/` (data, logs), `backend/local/` (your settings and keys), `backend/dist/` (built JARs) |

## 2. Words you will meet

| Word | Meaning |
|---|---|
| CCU | players online at the same moment |
| service | one of the four web programs: identity, player, ranking, lobby. In commands it is the short name (`player`), in folders the long one (`player-service`) |
| game-server, node | the battle program. Several can run; they are node 1, 2, …, each on port 9100 + its number |
| room | one battle on a game-server, with its players and bots |
| tick | one step of a battle; there are 20 per second |
| mode | the kind of battle: FFA (free for all), 2 Teams, 4 Teams, Tag, Maze, Domination, Guild War, Guild Clash (`game-modes.md`) |
| life | one tank from its start to its death. The server keeps one result per life |
| bot | a tank played by the server, so that rooms with few players aren't empty |
| access token, refresh token | the login. The access token (a JWT, 30 minutes) goes with every call; the refresh token gets a new pair |
| ticket | a one-time pass for the game socket, from `POST /api/v1/play` |
| lobby socket | the JSON WebSocket `/ws/lobby`: online status, friends, party, chat, guild news, match found |
| event, outbox | how services tell each other what happened: a row in the sender's own database, sent later and retried until it's done |
| internal API | calls between our programs under `/internal/`, with the header `X-Internal-Token`. nginx blocks them from outside |
| spool | files where a game-server keeps the life results until ranking-service has taken them |
| `schema.sql`, `seed.sql` | the whole current design of one database, and its start data |
| change file | an SQL file in `db/changes/` that changes a database with data (production). Its name is listed in `order.txt` |
| setting | a number or text in the table `setting` that an admin can change while the game runs |
| game data | JSON files with the battle numbers (tank classes, bullets, modes). Server and client use the same files (`game-data.md`) |
| `Idempotency-Key` | a header that makes a paid request safe to send again: the same key never pays twice |
| release file | `tanio-<version>.tar.gz`: everything for production in one file |
| deploy, rollback | install a release file on the server; go back to the one before |
| drain | a game-server takes no new players and lets its rooms end, before a restart |
| dev server | the Linux machine with all tools in the project folder, for builds, tests and the whole game |
| bundle | a Git file that carries commits to or from a PC without internet (`tanio-code.bundle`) |
| R12, D150 | numbers in the docs: R is something the owner said (`requirements-log.md`), D is a decision (`decisions.md`) |
| phase, step | the work was done in phases 1 to 7, each with steps a, b, c, … (`architecture.md` §7) |

## 3. Find your path

| You are … | Do |
|---|---|
| a Java developer on a Windows PC with Eclipse, without internet | §4, then §5, then §8 |
| a Java developer on the Linux dev server | §6, then §8 |
| a Unity (C#) developer of the game client | §7 (and §6 if you start the servers yourself) |
| the person who runs the game (admin) or the servers (operator) | §9 |
| everybody | §10 (rules), §11 (before you share your work), §12 (problems), §13 (which doc answers what), §14 (what is open) |

## 4. Windows and Eclipse: set up once (about two hours)

You work without internet, so everything comes from the dev server and from the code. More detail is in `windows-eclipse.md`;
this list is the short way, with checks.

**Get these first.**

- [ ] Git for Windows and 7-Zip.
- [ ] JDK 1.8.0_292, 64-bit. It must be a JDK, not a JRE. (It isn't in our files.)
- [ ] `tanio-windows-pack.zip`, about 1.1 GB: the Maven libraries, Lombok and the code. Ask the team to make a new one on the dev
  server with `env/windows-pack.sh`; it lands in `var/windows/`. An old ZIP has old code and may miss a library.
- Eclipse and MySQL come with the code, in the folder `eclipse_mysql/` (step 4).

**Steps.**

- [ ] **1. Unpack the ZIP**, for example to `C:\work\pack`.
- [ ] **2. The code.** Open a command window in that folder (`cd C:\work\pack`) and type
  `git clone -b main tanio-code.bundle C:\work\tanio-simulation`. Use a short folder name: some file names in
  `docs/mobile-client` are very long.
  ✔ `C:\work\tanio-simulation` has the folders `backend`, `client`, `deploy`, `docs`, `eclipse_mysql` and `env`.
- [ ] **3. Your name for Git**, once per PC: `git config --global user.name "Your Name"` and
  `git config --global user.email "you@example.com"`. ✘ Without it, your first commit says "Please tell me who you are".
- [ ] **4. Eclipse and MySQL.** They are in `C:\work\tanio-simulation\eclipse_mysql`, as 7-Zip parts: open the `.001` file
  with 7-Zip and extract it; 7-Zip joins the parts by itself.
  - `eclipse\eclipse-jee-2020-06-R-win32-x86_64_2.7z.001` gives `eclipse-jee-2020-06-R-win32-x86_64.zip`. Unpack that ZIP into
    `C:\`. ✔ `C:\eclipse\eclipse.exe` exists.
  - `mysql\mysql-installer-community-8.0.28.0.7z.001` gives `mysql-installer-community-8.0.28.0.msi`. Run it, choose the setup
    type *Server only*, and remember the root password that you give it.
    ✘ If it says that the *Microsoft Visual C++ 2019 Redistributable (x64)* is missing, it can't download it without internet:
    bring `vc_redist.x64.exe` from a PC with internet, run it, and start the MySQL installer again.
- [ ] **5. Maven libraries.** Copy the folder `.m2` of the unpacked ZIP into `C:\Users\<you>\`. If a `settings.xml` is already
  there, keep a copy of it first.
  ✔ `C:\Users\<you>\.m2\repository` and `C:\Users\<you>\.m2\settings.xml` exist. The settings keep Maven offline.
- [ ] **6. Lombok.** Eclipse must be closed. Double-click `lombok.jar` of the ZIP, or type in the command window
  `"C:\<your JDK folder>\bin\java" -jar lombok.jar`. Choose your Eclipse folder (`C:\eclipse`), press *Install / Update*.
  ✘ Without it, Eclipse shows errors like "The method getId() is undefined" everywhere.
- [ ] **7. Start Eclipse** (`C:\eclipse\eclipse.exe`). As the workspace, choose a new folder outside the code, for example
  `C:\work\workspace`. ✘ "A Java Runtime Environment … must be available": add two lines at the top of `C:\eclipse\eclipse.ini`,
  first `-vm`, then on the next line `C:\<your JDK folder>\bin\javaw.exe`, and start it again.
- [ ] **8. Eclipse settings** (*Window → Preferences*):
  - *Java → Installed JREs*: *Add…* the JDK 1.8.0_292 and tick it.
  - *General → Workspace → Text file encoding*: *Other: UTF-8*. The start data contains Korean text.
- [ ] **9. Import.** *File → Import → Maven → Existing Maven Projects*, root directory `C:\work\tanio-simulation\backend`, *Finish*.
  ✔ Ten projects appear: `tanio-backend`, `tanio-game`, `tanio-common`, `tanio-test`, `identity-service`, `player-service`,
  `game-server`, `lobby-service`, `ranking-service`, `loadtest`. Wait until the progress bar at the bottom right is gone: then the
  *Problems* view shows no errors. (`loadtest` only runs on the dev server.)
- [ ] **10. MySQL like production.** Open Notepad with *Run as administrator* (the file can only be saved like that), then open
  `C:\ProgramData\MySQL\MySQL Server 8.0\my.ini` (`ProgramData` is hidden: type the path). Add these lines under `[mysqld]`, save,
  and restart the Windows service *MySQL80* (in *Services*):
  ```ini
  transaction-isolation      = READ-COMMITTED
  innodb_lock_wait_timeout   = 5
  innodb_rollback_on_timeout = ON
  innodb_print_all_deadlocks = ON
  ```
- [ ] **11. Your settings.** *Run → Run Configurations… → Java Application → `1 setup` → Run*. The first time, it creates
  `backend\local\tanio.properties` and the login keys, and then says that MySQL doesn't accept the login. That's normal: open
  the file, write your MySQL root password after `tanio.db.password=`, save, and run `1 setup` again.
  ✔ The second run ends with `MySQL 8.0.28 answers. Next step: db-reset all`.
  ✘ `Access denied for user`: the password is wrong. A backslash in it must be written twice: `\\`.
- [ ] **12. The databases.** Run `2 db reset all`.
  ✔ Four lines: `tanio_identity: created with 9 tables`, and the same for `tanio_player` (34), `tanio_ranking` (13) and
  `tanio_social` (38). They come one by one, as each database is done; this can take a few minutes, so wait for all four.
- [ ] **13. Check them.** Run `3 db check all`. ✔ Four lines that end with `: OK, the same as schema.sql`.

`backend\local\` stays on your PC and never goes into Git: it holds your password and your login keys.

## 5. Windows: your first hour with the running game

- [ ] **Start everything.** *Run → Debug Configurations… → Launch Group → `all services` → Debug*. After about 30 seconds all five
  programs run. ✔ Each one's *Console* shows `Started …Application in … seconds`.
  ✘ "Port 8110 was already in use": one still runs. Stop it (the red square in the *Debug* view) and start again.
- [ ] **Make a player.** Open `http://localhost:8110/swagger-ui.html`. Open the call `POST /api/v1/auth/register`, press
  *Try it out*, put `{"username": "player_1", "password": "password1"}` into the box and press *Execute*. Then the same with
  `POST /api/v1/auth/login` and `{"username": "player_1", "password": "password1", "clientVersion": "1.0.0"}`.
  Copy the `accessToken` of the answer. A username has 4 to 20 of `a-z`, `0-9` and `_`; a password 8 to 64 characters.
- [ ] **See the profile.** Open `http://localhost:8120/swagger-ui.html`, press *Authorize*, paste only the token (without the
  word `Bearer`), then call `GET /api/v1/me`. ✔ 200, with your `accountId` and level 1. This first call created the player.
- [ ] **Become an admin.** Register `admin_1` the same way. Then open the *MySQL 8.0 Command Line Client* from the Start menu
  (or MySQL Workbench), type `UPDATE tanio_identity.account SET role = 'ADMIN' WHERE username = 'admin_1';` and log in again:
  only a new token has the role. The admin calls are in the sections of the Swagger page whose names start with `admin:`.
- [ ] **Try gems, upgrades, the shop and payments.** Follow the short walkthroughs below the table in `windows-eclipse.md` §3.
- [ ] **Look into a game-server.** In a command window:
  `curl -H "X-Internal-Token: <value>" http://localhost:9101/internal/status`. The value is `tanio.internal-token` in
  `backend\local\tanio.properties`. ✔ JSON that starts with `{"node":1,` and lists its rooms. (`curl` comes with Windows 10.)
- [ ] **Run the tests.** Start MySQL first, so that the database tests run too. Right-click a project → *Run As → JUnit Test*.
  ✔ All green. `CodeRulesTest` in `tanio-common` checks the structure rules of the code. The `…ApiTest` classes make their own
  `tanio_test_…` databases, so your data stays.
- [ ] **Read** (about an hour): `code-guide.md` §1–§4, §6 and the worked example in §7. Afterwards you know where each kind of
  code goes.

Windows has no nginx, so each service has its own port here. That's fine for Swagger and the tests, but the Unity library needs
one address for everything (§7): for the game client, use the dev server.

## 6. The Linux dev server

The project folder on the dev server has every tool in `tools/` (JDK, two Mavens, MySQL, nginx, the .NET SDK) and every Maven
library in `.m2repo/`. They aren't in Git. Ask the team for the server's address, an SSH login and the place of the project
folder; all commands below are typed in that folder.

**One dev server runs one game.** Its ports are fixed (MySQL 3306, nginx 8080 and 8443, the services 8110–8140, the game-server
9101), so everybody on it shares the same databases and the same running game. Before you reset a database, build, or stop the
game, tell the others: a reset deletes their test data, and a build or a stop ends the game for everybody.

**On the team's dev server** (it is set up already):

- [ ] `. env/env.sh`, in every new shell. ✔ `java -version` says 1.8.0_292, `mvn -v` says 3.9.9.
- [ ] `env/mysql-dev.sh status` and `env/nginx-dev.sh status`. ✔ Both say `running`. ✘ After a reboot: `env/mysql-dev.sh start`
  and `env/nginx-dev.sh start`.
- [ ] `curl -s -o /dev/null -w '%{http_code}\n' http://127.0.0.1:8140/actuator/health`. ✔ `200`: the game runs.
  `000`: it doesn't; start it (the table below) when nobody needs it stopped.

**On a new machine** (once): copy the whole project folder from the dev server, with `tools/` and `.m2repo/`
(`build-and-offline.md` §1). The tools in `tools/` are for the CPU of the dev server (`uname -m`: aarch64); another CPU needs its
own JDK, MySQL, nginx and .NET SDK (`build-and-offline.md` §2, §4). Then:

- [ ] `. env/env.sh`, then `env/mysql-dev.sh init`, `env/mysql-dev.sh start` and `env/nginx-dev.sh start`.
- [ ] `env/db.sh setup`: the MySQL user `tanio_dev`, `backend/local/` and the login keys. Again after new code: it only adds
  what is missing.
- [ ] `env/db.sh reset all`: the four databases. ✔ Four lines `tanio_…: created with … tables`.
- [ ] `env/db.sh check all`. ✔ Four lines that end with `: OK, the same as schema.sql`.
- [ ] `env/build-all.sh`: build and test everything. ✔ `backend/dist/` has six JARs. The tests that need MySQL are skipped when
  MySQL doesn't run, and the build says so.

**Every day.**

| You want to | Command |
|---|---|
| build everything, with the tests | `env/build-all.sh` |
| build one service and what it needs | `env/build-all.sh -pl player-service -am` |
| start the whole game: 4 services and game-server 1 | `NODES="1" env/loadtest.sh start`. The name comes from the load test, but it is the normal start. ✔ It prints `identity is up`, `player is up`, `ranking is up`, `lobby is up`, `game-1 is up`. The logs are in `var/loadtest/current/` |
| stop it | `env/loadtest.sh stop`: it stops only what `start` started |
| see the game-servers | `env/tanio.sh status`. Its first lines say `inactive`: that is normal on dev (there are no systemd units). Look for `healthy`, then the part `== node 1` with its rooms and players |
| a MySQL shell | `env/db.sh sql player` (or `identity`, `ranking`, `lobby`) |
| make a database new (deletes its data) | `env/db.sh reset player` |
| run a change file and keep the data | `env/db.sh apply player <file>` |
| test the C# library | `env/client.sh test`; with the game running also `env/client.sh live` |
| a release file | `env/release.sh 1.0.3` (a new version for every build) |
| a new package for Windows | `env/windows-pack.sh code` (only the code, about 880 MB), or `env/windows-pack.sh` (also the Maven libraries, about 1.1 GB) |

Two rules:

- **Every build and every release first empties `backend/dist`**, and the running game uses the JARs there. So stop the game
  first (`env/loadtest.sh stop`), build, and start it again.
- **Never `mvn install`**: it would put our own JARs into `.m2repo/`, and a later build could take an old one from there instead
  of the code.

**Try it**, with the game running. Use your own name instead of `player_1`: on the team's dev server it may exist already.

```bash
curl -s -X POST http://127.0.0.1:8080/api/v1/auth/register -H 'Content-Type: application/json' \
     -d '{"username":"player_1","password":"password1"}'; echo
TOKEN=$(curl -s -X POST http://127.0.0.1:8080/api/v1/auth/login -H 'Content-Type: application/json' \
     -d '{"username":"player_1","password":"password1","clientVersion":"1.0.0"}' \
     | python3 -c 'import json,sys; print(json.load(sys.stdin)["accessToken"])')
curl -s http://127.0.0.1:8080/api/v1/me -H "Authorization: Bearer $TOKEN"
```

✔ The first command prints `{"accountId": …}` (or `AUTH_USERNAME_TAKEN` when the name exists), the last one your profile as JSON.
Port 8080 is the dev nginx, so this is the same way the phone goes.

**The admin page and Swagger from your own PC.** On dev, the admin page and the admin API answer only to the dev server itself
(127.0.0.1). So open a tunnel: `ssh -L 8080:127.0.0.1:8080 -L 8110:127.0.0.1:8110 -L 8120:127.0.0.1:8120 <you>@<dev server>`.
Then `http://127.0.0.1:8080/admin/` is the admin page, and `http://127.0.0.1:8110/swagger-ui.html` the Swagger page of identity
(8120 player). Make your admin as in §5, with `env/db.sh sql identity` and
`UPDATE account SET role = 'ADMIN' WHERE username = 'admin_1';`.

## 7. The Unity client (C#)

The library in `client/` gives the game every REST call, the lobby socket and the game socket, without any package. Unity
compiles it itself, so you need no .NET SDK on your PC.

**Read first** (about three hours):

- [ ] `csharp-client.md`: the library. How to make the client, the token rules, both sockets, threads, the Unity files.
- [ ] `http-api.md`, the part *Conventions*: the URLs, the token, and the error answer `{"error": {"code", "message", "requestId"}}`.
- [ ] `lobby.md` §2 and §3: the lobby socket, its messages and close codes.
- [ ] `game-protocol.md` §1, §2 and §8: the game socket, the connection, and what the client does between two server updates.
- [ ] `game-data.md` §1: the battle numbers. The client ships the same files.
- [ ] Later, for the screens and the old behaviour: `client-assets.md` and `client-code-flows.md`.

**Set up.**

- [ ] Unity 2019.4 with Android and/or iOS build support.
- [ ] The library files. Either on the dev server `env/client.sh pack`, then take `client/dist/`: `Tanio.Client.dll` (with its
  `.pdb` and `.xml`) and `unity/*.cs`. Or the source: `client/Tanio.Client/` without `bin/` and `obj/`, and `client/unity/`.
- [ ] Put them into `Assets/Plugins/Tanio/` of the Unity project.
- [ ] *Edit → Project Settings → Player → Other Settings*:
  - *Api Compatibility Level*: .NET Standard 2.0 or .NET 4.x; both work.
  - *Scripting Backend*: Mono or IL2CPP. IL2CPP needs no `link.xml`: the library uses no reflection.
  - *Version* (at the top of the Player page): 1.0.0 or higher. The server refuses older apps (the setting `client.min-version`);
    a new project may say 0.1, and then the login answers `CLIENT_TOO_OLD`.

**A server to talk to.**

- The library needs **one address with nginx in front** (`TanioOptions.BaseUrl`): every REST call and both sockets go through
  it. On the dev server that's port 8080 (http) or 8443 (https).
- [ ] In the Unity Editor use http on port 8080: `http://<dev server>:8080` if your network reaches it (ask the team for the
  address), otherwise the tunnel of §6 and `http://127.0.0.1:8080`. The 8443 of the dev nginx has a self-signed certificate,
  which fails in the Editor too.
- [ ] The game must run there (§6, "start the whole game"), and you need a player (§6, "Try it", or the register call).
- A phone refuses plain `http` by default (Android 9+, iOS), and it doesn't trust a self-signed certificate. So the first runs
  are in the Editor; the test on a phone is still open (§14).

**The first run.**

- [ ] Make an empty scene with an empty object, and add the component `TanioExample` (`client/unity/TanioExample.cs`).
- [ ] In the Inspector, fill in `BaseUrl`, `Username` and `Password` of your player. `Mode` (FFA) and `GameDataVersion` (1, the
  same as `gameDataVersion` of `GET /api/v1/config`) are right already.
- [ ] Press Play and read the Console. ✔ "Tanio: logged in as …", "Tanio lobby: hello, …", "Tanio game: welcome to room …";
  after 20 seconds the example leaves the game.
  ✘ "Tanio: no connection": a wrong `BaseUrl`, or the game doesn't run. "refused: CLIENT_TOO_OLD": the *Version* above.
- [ ] Read `TanioExample.cs` once. It is the whole way in less than 200 lines, and the pattern for your own game code.

**Rules for the game code.**

| Rule | Why |
|---|---|
| make `TanioApi` on the main thread (`Awake` or `Start`) | it keeps Unity's main thread and calls the game back only there |
| call `Poll()` of both sockets in every `Update` | the messages wait in a queue until then. If you don't call `Poll()`, they pile up: at 1,000 the lobby socket closes, and it connects again when you call `Poll()` |
| keep `TanioApi` and `LobbyConnection` in an object that lives through scene loads | one login and one lobby socket for the whole app |
| `Dispose()` the sockets in `OnDestroy` | in the Editor, sockets live on after Play mode ends |
| don't read our types with `JsonUtility` or Newtonsoft | the generated code reads and writes them; IL2CPP breaks reflection |
| the server decides; the client only predicts its own tank | `game-protocol.md` §8 |

When a backend developer changes a REST call, the generated C# files change with it (§8). Take the new library files then.

## 8. Your first change in the backend

First read the table "Where does my code go?" in `code-guide.md` §6: it goes from "I want to …" to the right place.

**A new endpoint for players.**

1. A controller method and a `…Request` class in the `api` package of the module; the rules in its `application` service
   (`code-guide.md` §2).
2. A test: a class that extends the `ApiTest` of the service (`code-guide.md` §10).
3. Build with the tests, with MySQL running. Three tests may stop you, each with a message that says what to do:
   - `CodeRulesTest`: the code breaks a layer or module rule.
   - `RoutesTest`: nginx doesn't send the new path to this service; see `deploy/nginx/tanio-routes.conf`.
   - `OpenApiTest`: `client/api/<service>.json` differs from the code. Write it again, then make the C# files again.
     On the dev server (here for player-service; write the service that you changed):
     ```bash
     . env/env.sh && cd backend
     mvn $MAVEN_ARGS -q test -pl player-service -am -Dtest=OpenApiTest -Dsurefire.failIfNoSpecifiedTests=false \
         -Dtanio.openapi.write=true
     cd .. && env/client.sh gen && env/client.sh test
     ```
     In Eclipse: run the `OpenApiTest` of that service once (*Run As → JUnit Test*). Then *Run → Run Configurations… → JUnit →
     OpenApiTest → Arguments*, put `-Dtanio.openapi.write=true` into *VM arguments*, and *Run*. Remove the argument again
     afterwards: while it is there, the test never fails. Then, in `C:\work\tanio-simulation`, `python client\tools\gen_api.py`
     if your PC has Python 3; if not, run `env/client.sh gen` on the dev server after your commits arrive there (§11).
4. The endpoint in `http-api.md`; an admin endpoint also in `administration.md` (module `admin`).

**A table change.**

1. Edit `backend/<service>-service/db/schema.sql`, and `seed.sql` for start data. (The lobby's database is `tanio_social`.)
2. For databases that already have data: a change file `backend/<service>-service/db/changes/<date>_<what>.sql` with the
   `ALTER`, and its name on a new last line of `changes/order.txt`. No Flyway or other tool (D21).
3. The Java entity.
4. Make your dev database new (this deletes its data): in Eclipse `db reset player` (or `identity`, `ranking`, `lobby`), on the
   dev server `env/db.sh reset player`. Start the service, then `3 db check all` (dev server: `env/db.sh check all`).
   ✔ No differences. To test the change file itself on a database with data: `env/db.sh apply player <file>` on the dev server.
5. A new table gets one line in `database-schema.md`; a table that keeps growing gets a keep time (`database.md` §7).

More in `windows-eclipse.md` §4 and `database.md` §3.

**A number of the game.**

- A battle number (speed, damage, a mode's rule): the files in `backend/tanio-game/src/main/resources/gamedata`. After the first
  release, also raise the number in `version.json` by 1 (`game-data.md` §2). The client ships the same files.
- Any other number (a price, a limit, a reward): the table `setting` or a rule table, never a constant in Java. An admin can
  change a setting while the game runs.

**Something another service must know.** An event class in `io.tanio.common.events` and `outbox.publish(…)` in the same
transaction; the receiver handles it in its module `events` (`code-guide.md` §6).

## 9. Running the game: admin and operator

**Admin** (the game itself):

- [ ] The web page `https://<host>/admin/`, only from the admins' IP addresses. Log in with an admin account. (On dev: §6.)
- [ ] Read `administration.md` §5, "I want to …": it answers most daily questions. A player forgot the password, paid but got no
  gems, cheats; open a mode; a sale at the weekend; a short maintenance; a new app version in the stores.
- [ ] Every change asks for a reason; it is kept in the admin history.

**Operator** (the servers):

- [ ] Read `operations.md` §1–§6 (the release file, the folders, the first installation, a release, rollback, every day) and
  §7–§9 (backups, restore, when something goes wrong).
- [ ] Every day: `sudo tanio status` shows `healthy` on every line. The logs are in `/var/log/tanio/`.
- [ ] A release: `sudo tanio deploy tanio-<version>.tar.gz`; back with `sudo tanio rollback`. Not during a tournament.
- [ ] Before the first players: the launch checklist, `operations.md` §11.

## 10. Rules that are never broken

| Rule | Why |
|---|---|
| Java 8 only | production runs 1.8.0_292. The build refuses another JDK |
| a service never reads the tables of another service | it asks over HTTP or receives an event (`services.md` §2) |
| a module only uses modules below it; the layers go `api` → `application` → `domain` | `CodeRulesTest` stops the build otherwise (`code-guide.md` §2, §3) |
| no migration tool: `schema.sql`, change files and `order.txt` | D21 |
| gems change only through `WalletService`; things are given only through `RewardService` | the history must match the balance; a nightly check compares them |
| game numbers live in settings, rule tables or game data, not in Java | they can change without new code |
| a request that costs something takes an `Idempotency-Key` | a lost answer must never pay twice |
| no `@Data` on the classes of `api` | it would write passwords into the log. `CodeRulesTest` stops it; `SecretsTest` reads the log |
| nothing secret in Git: `backend/local/`, passwords, keys | the keys of your PC never go to production: production makes its own keys |
| a new library only with the owner | everything must build offline: `env/maven/warmup/pom.xml`, `env/m2-fill.sh` once with internet, a new Windows ZIP (`build-and-offline.md` §4) |
| the lobby runs as one instance | who is online and the parties live in its memory |
| `requirements-log.md` keeps the owner's words exactly; a decision gets a new row in `decisions.md` | the reasons stay findable |

## 11. Before you share your work

- [ ] Start MySQL first, so that the database tests run too. Then the build with all tests must be green: `release build` in
  Eclipse (stop your running services first: the build deletes the classes they use), or `env/build-all.sh`.
- [ ] After a table change: `3 db check all` shows no difference, and the change file is in `order.txt`.
- [ ] The docs are updated: the doc of the topic, `http-api.md` for an endpoint, a new row in `decisions.md` for a decision.
- [ ] No password, token or key in the commit: look at `git diff --cached` before you commit.
- [ ] A short commit message: what changed and why.

**From the Windows PC back to the dev server** (there is no internet between them):

- [ ] **1. Get the newest code first.** Ask for `env/windows-pack.sh code` on the dev server and take
  `var/windows/tanio-code.bundle`. Put it in place of your old one: `git remote -v` shows where that is (Git remembers the file
  that you cloned from). Then `git pull --rebase`. Your commits now come after the newest ones.
- [ ] **2. Pack your commits**: `git bundle create C:\work\my-work.bundle origin/main..main`. Only your new commits go in.
  "Refusing to create empty bundle": there is nothing new to send.
- [ ] **3. Copy** `my-work.bundle` to the dev server, for example with WinSCP.
- [ ] **4. Take them** on the dev server, in the project folder: `git bundle verify ~/my-work.bundle`, then
  `git pull --ff-only ~/my-work.bundle main`. ✘ "Not possible to fast-forward": the dev server got newer commits meanwhile;
  do steps 1 to 4 again.
- [ ] **5. Share** them: push from the dev server, and make a new code bundle for the other PCs (`env/windows-pack.sh code`).

**New code on the Windows PC**: put the new `tanio-code.bundle` in place of the old one (step 1) and `git pull`. Then in Eclipse
select all projects and press **Alt+F5** (*Maven → Update Project*), run `1 setup` (it only adds new settings) and
`3 db check all`. A new project must be imported once (§4, step 9). Details: `windows-eclipse.md` §3, row "get new code".

## 12. When something goes wrong

| You see | Why, and what to do |
|---|---|
| `The method getX() is undefined` | Lombok isn't installed in this Eclipse (§4, step 6) |
| `No compiler is provided in this environment` | Eclipse uses a JRE: add the JDK in *Installed JREs* (§4, step 8) |
| `Cannot access central … in offline mode` | a Maven library is missing: is `.m2\repository` in your user folder? Was a library added? Then you need a new ZIP |
| `1 setup`: `Error: Could not find or load main class io.tanio.common.dev.DevTool` | Eclipse hasn't compiled the projects yet (`DevTool` is in `tanio-common/src/test/java`). Is *Project → Build Automatically* ticked? Does the *Problems* view show red errors (§4, steps 5, 6, 8)? To build at once and see the real error as text: right-click `tanio-backend` → *Run As → Maven build…* → *Goals* `test-compile`, tick *Offline* → *Run*. `BUILD SUCCESS`: run `1 setup` again |
| `Missing artifact io.tanio:tanio-game:jar:1.0.0-SNAPSHOT` (or `tanio-test`, `tanio-common`), then `The project cannot be built until build path errors are resolved` | a project of ours isn't in your Eclipse workspace, so Eclipse looks for it as a JAR in `.m2`, where our own JARs never are. Import the missing projects (§4, step 9: the ones you have are greyed out, tick the others), then **Alt+F5** on all projects and *Project → Clean…*. Still there: right-click the project → *Maven → Enable Workspace Resolution*. Never fix it with *Maven install* |
| `Config data resource … tanio.properties … does not exist` | run `1 setup` (dev server: `env/db.sh setup`) |
| `tanio.internal-token is missing`, or another setting is missing at the start | run `1 setup` again: it adds new settings and keeps yours |
| `Access denied for user` | the password in `backend/local/tanio.properties` is wrong; a backslash is written `\\` |
| `Unknown database`, or `Schema-validation: missing table` / `missing column` | the database is older than the code: `db reset <service>` in Eclipse or `env/db.sh reset <service>` (dev data is lost); on the dev server you can also `env/db.sh apply <service> <file>` with the missing change file |
| `Port 8110 was already in use` | the service still runs: stop it first |
| `Receiver player doesn't take events` | player-service doesn't run. No problem: the events wait and go out when it's back |
| player-service stops with "Cannot map `null` into type `int`" after a pull | an old built file: *Project → Clean… → Clean all projects* |
| login answers `CLIENT_TOO_OLD` | the app's version is lower than `client.min-version` (1.0.0 at the start) |
| login answers `MAINTENANCE` | the setting `maintenance` is 1: only admins can log in |
| 401 `AUTH_REQUIRED` | the token is missing or older than 30 minutes: log in again (the C# library refreshes by itself) |
| 404 for `/admin/` or `/api/v1/admin/…` through nginx | your IP isn't an admin IP. On dev only 127.0.0.1 is: use the tunnel of §6 |
| a new endpoint works on its port but is 404 through nginx | nginx doesn't route it: `deploy/nginx/tanio-routes.conf`; `RoutesTest` shows it |
| `OpenApiTest` fails | `client/api/` must be written again (§8) |
| `env/loadtest.sh start` says "Port … is in use" | the game runs already, or something else uses the port: look with `env/tanio.sh status` before you stop anything |
| "… didn't answer within 90 s" | read that program's log in `var/loadtest/current/` |
| the build says the MySQL tests were skipped | MySQL doesn't run: `env/mysql-dev.sh start`, or start the Windows service *MySQL80* |

More: `windows-eclipse.md` §6, `operations.md` §9, `csharp-client.md` §5 and §6.

## 13. Which doc answers my question?

| I want to know … | Read |
|---|---|
| what the owner asked for, in their own words | `requirements-log.md` |
| why something is the way it is | `decisions.md` (search for the D number) |
| how the code is built and where my code goes | `code-guide.md` |
| which service does what, and how they talk | `services.md`, `architecture.md` |
| every REST endpoint | `http-api.md`; the exact list on the Swagger page of each service |
| the tables | `database-schema.md`, then `backend/<service>-service/db/schema.sql` |
| database rules: changes, transactions, keep times, backups | `database.md` |
| the lobby socket, friends, party, matchmaking | `lobby.md` |
| the bytes of the game socket | `game-protocol.md`, `protocol-vectors.json` |
| how the game-server works inside | `realtime-and-rooms.md` |
| the modes | `game-modes.md` |
| the battle numbers | `game-data.md`, `tank-classes.md`, `movement-and-physics.md` |
| levels, gems, the shop, VIP | `progression.md`, `progression-plan.md`, `progression-diagrams.md`, `economy-and-shop.md` |
| guilds, guild battles, contests | `guild.md`, `guild-battles.md` |
| quests, daily rewards, news | `liveops.md` |
| results and leaderboards | `ranking.md` |
| what an admin can do | `administration.md` |
| the production server: install, release, backup, restore | `operations.md` |
| the dev server, offline Maven, the Docker rehearsal | `build-and-offline.md` |
| Windows and Eclipse in detail | `windows-eclipse.md` |
| the load test and how many players one server takes | `load-test.md` |
| the C# library | `csharp-client.md` |
| how the original client works | `client-code-flows.md`, `client-assets.md`, `client-protocol.md` |
| the facts that only the owner can give | `open-questions.md` §2 |

The list of all docs with their status: `README.md` in this folder.

## 14. What is still open

| What | Who | Where |
|---|---|---|
| the game client itself: the screens, drawing the battle, the movement code in C#, using the library | the Unity team | `client-assets.md` §8, `movement-and-physics.md` §10, `csharp-client.md` |
| run `TanioExample` once on a phone: the dev server over https, `PATCH`, a switch between Wi-Fi and LTE during a game | the owner | `csharp-client.md` §7 |
| the first steps in Eclipse on Windows (the import, Lombok, the run configurations, MySQL for Windows) were never run by us on a real PC | the first Windows user | `windows-eclipse.md` §7 |
| the facts only the owner has: `uname -m` and `nginx -V` of the production host; the country, time zone and currencies; the real payment API; new art | the owner | `open-questions.md` §2 |
| SELinux and firewalld on the production host | the operator | `operations.md` §11, step 2 |
| the load test on the production host, before players come | the operator | `load-test.md`, `operations.md` §11, step 6 |
