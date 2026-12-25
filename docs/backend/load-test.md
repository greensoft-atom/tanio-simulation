# Load test (step 2f)

Status: **v1.1** (2026-12-25, R33, R43, D135): built and run on the dev server (§5); the run on the production host is still
open (§5.4). Part of Phase 2 (`architecture.md` §7). The targets are D119; the tests below step 2f are in
`realtime-and-rooms.md` §12.

**In one sentence**: a Java program plays like 2,000 phones against the real services on the dev server for 30 minutes, measures
what each phone gets, reads the game-servers' status, and at the end checks every life against `life_result`.

## 1. What is tested

| Target (D119) | Measured by | Where |
|---|---|---|
| Tick of one room p99 ≤ 5 ms | `rooms[].tickP99Ms` of `GET /internal/status`, every 10 s, both nodes | the worst sample and the p99 of all samples |
| Worker busy p99 ≤ 25 ms per 50 ms | `workers[].tickP99Ms` (one round over all its rooms) | the same |
| ≤ 3 KB/s down, ≤ 0.5 KB/s up per player | the test players count the WebSocket payload bytes they get and send | average over the players online |
| Packets p99 ≤ 80 ms apart | every test player notes the time between two packets | p99 and the largest gap |
| GC pauses p99 ≤ 20 ms, heap after a full collection ≤ 1 GB | GC log of each game-server (`-Xloggc`) | the stops of the collections: p99 and max; the heap after any collection, max (at least the live data, so ≤ 1 GB there means ≤ 1 GB after a full one) |
| No result missing or twice, also with a drain | lives started seen by the test players, per account, against `life_result` | the end of the run |
| No ERROR, no protocol error | the logs of all services (`ERROR` lines); messages the test players can't read; closes they didn't ask for | the end of the run |
| Not D119: packets come on time | how much later each packet comes than the best one of its connection (`Lateness`: arrival time − tick × 50 ms), p99 ≤ 100 ms. A room more than 2 ticks behind skips the ticks (it pauses). After a jump of more than 2 ticks: packets back on the time before it waited in a queue and count; 5 packets on one time after coming down mean a pause, and that time is "on time" (D194) | the gaps can't show a delay that stays: 5 s late packets still come 50 ms apart (§5.2) |
| Not D119: the test program keeps up | the time between two `Input`s of a test player, p99 ≤ 75 ms | if it is slower, the run says more about the test program than about the servers |

Also written down for the capacity plan: CPU of every process (from `/proc`), players online, rooms per node, bots.

## 2. Set-up on the dev server

The dev server has 4 cores and 15 GB and runs everything at once: MySQL, nginx, the four services, **two game-server nodes** (as in
production: 2 nodes of 72 rooms, `game-modes.md` §1), and the test program. So the numbers are worse than on the production host
(8 cores without the test program, `architecture.md` §5); the final check is a run on that host before the public test (§5.4).

`env/loadtest.sh` does the set-up, so every run is the same:

| Command | What it does |
|---|---|
| `env/loadtest.sh start` | starts identity, player, ranking, lobby (with node 2) and game-servers 1 and 2 from `backend/dist`, each with its log, the game-servers with a GC log, all in `var/loadtest/<time>/`; notes their process ids; waits until every one answers |
| `env/loadtest.sh run [options]` | runs `backend/dist/loadtest.jar` with the options of §3; the report goes to the same folder |
| `env/loadtest.sh stop` | stops only the processes that `start` noted |

Variables for `start`:

| Variable | Default | Meaning |
|---|---|---|
| `NODES` | `1 2` | the game-servers to start; the lobby knows only them, and `run` reads only their status |
| `GAME_CPUS`, `OTHER_CPUS` | none | `0-1` and `2-3`: the game-servers run only on cores 0 and 1, the services and the test program only on 2 and 3 (`taskset`). MySQL and nginx stay where they are. So one node has two cores of its own, as on the production host, and the test program doesn't take them |
| `GAME_ARGS` | none | more arguments for every game-server, for example `--tanio.game.native-transport=false` |
| `SERVICE_NICE` | 10 | identity, player, ranking and lobby run with this niceness, so a burst of them can't starve the game-servers; in production the game-server units get the higher CPU weight (§5, D135). 0: all the same |

JVM of a game-server: `-Xms2g -Xmx2g -XX:+UseG1GC -XX:MaxGCPauseMillis=10`, plus the GC log. The services get `-Xmx512m`. The
runs confirmed it (§5.3); in production `tanio run` starts the game-servers the same way, the services with 512 MB or 1 GB
(`operations.md` §3).

## 3. The test program (`backend/loadtest`)

A Maven project like the services, never deployed. Plain Java 8 with Netty (the WebSocket client of the game-server tests) and the
protocol classes of `tanio-game`; no Spring.

| Option | Default | Meaning |
|---|---|---|
| `--players` | 2000 | test players (phones). About 97 % of them are online at a time (§3.2), so 2,070 give about 2,000 online |
| `--minutes` | 30 | how long the players play after the start of the first one |
| `--start-per-second` | 10 | new players per second at the start: 2,000 logins cost identity about 70 ms of BCrypt each |
| `--threads` | 2 | Netty threads of all test players together |
| `--identity`, `--lobby` | `http://127.0.0.1:8110`, `…:8140` | login and `/play` go straight to the services: nginx allows 5 logins and 30 `/play` per second and IP (`deploy/nginx`), and all test players have one IP |
| `--ws` | `direct` | `direct`: the WebSocket goes to the node's port (9100 + node); `nginx`: through nginx (`--nginx`, default `http://127.0.0.1:8080`; `https://127.0.0.1:8443` for `wss://` with TLS 1.2, as a phone does; the test trusts the dev server's self-signed certificate) |
| `--drain` | none | `2@25` drains node 2 after 25 minutes; its rooms end after `--drain-minutes` (default 3) |
| `--warmup-seconds` | 60 | the first seconds don't count for the targets: the JIT compiles the hot code and G1 sizes its young generation. A server runs for days, so its first minute says little |

### 3.1 Test accounts

`load00001`, `load00002`, … in the dev `tanio_identity.account`, written by the program with one BCrypt hash of the test password
for all (one hash instead of 2,000). An account that is there already gets the hash again and is unlocked, since a failed run may
have locked it (`INSERT … ON DUPLICATE KEY UPDATE`). They are normal players: `/play` creates them in player-service, their lives
go to ranking and their rewards to the wallet. `env/db.sh reset all` removes them. The program reads the database settings from
`backend/local/tanio.properties`, like the services.

### 3.2 One test player

| Step | What it does |
|---|---|
| Log in | once, `POST /api/v1/auth/login`; `POST /api/v1/auth/refresh` when the access token is older than 25 minutes |
| Play | `POST /api/v1/play` `{mode: FFA, gameDataVersion}` (version from `GET /api/v1/config`), open the WebSocket, `Hello` with the ticket |
| Every 50 ms | `Input`: move in a direction that changes every 2–4 s, aim at the nearest tank it sees (else along the way), fire. A late step isn't made up, as on a phone (`game-protocol.md` §8.2): steps less than 25 ms apart are dropped |
| Skill points, class | spend a free skill point on a random stat; take a random class when one may be chosen. So the rooms get classes with many barrels and drones, as in the real game. At most one of them per 250 ms: the server takes 10 commands per second |
| Death | `Respawn` after 3–10 s, unless the session ends first. A `Leave` waits up to 1 s for the `LifeStart` of a `Respawn` already sent, so no life starts that the player doesn't see |
| Leave | after 2–15 minutes `Leave`; offline for 5–30 s; then `/play` again. Like a phone's WebSocket library, it answers the server's Close frame with its own and closes; a connection still open 3 s after `Leave` is an error |
| Answers it doesn't expect | `Refused`, `Kick`, a close it didn't ask for, an HTTP error, a broken refresh token (then a new login): counted by kind; after 5 s it starts again with `/play`. Not errors: `/play` 503 when every room is full, and from the drained node `Kick SERVER_STOP` and `Refused SERVER_STOPPING` |

The players share 2 Netty threads; each one's `Input` timer runs on the thread of its connection. They read every message of every
packet with the classes of `tanio-game`, as a phone does: a message they can't read is a protocol error.

### 3.3 Report

Every 10 s one line: players online, lives started, packets and bytes per second and player (down, up), the gap between packets
(p99, max), the delay of the packets (p99, max), tick p99 of the slowest room and worker, errors, and the CPU of every process
(MySQL, nginx, each service, each node, the test program). At the end a summary with the targets and whether each is met, written to
`report.txt`. The program ends with exit code 1 if a target is missed, 2 if it couldn't run.

The targets count only after the warm-up (`--warmup-seconds`): the 10 s windows that began after it, the GC log lines stamped after
it (`-XX:+PrintGCDateStamps`). A GC pause is the stop of the application threads for a collection, with the time to reach the
safepoint (`-XX:+PrintGCApplicationStoppedTime`); the other stops (safepoints without a collection) are shown beside them. The test
program writes its own GC log too (`loadtest-gc.log`), so a gap that comes from its pauses can be told apart.

### 3.4 Results check

A `LifeStart` after `Respawn` starts a life, and so does the one in the `Welcome` packet of a new tank. But the `Welcome` packet has
`LifeStart` whenever the tank is alive, also when the connection takes over a tank whose life goes on: after a `Leave` in a fight
the tank stays until 10 s after the last hit, after a lost connection 30 s, and `/play` sends the player back to it. So a
`LifeStart` in a `Welcome` for the room and tank of the player's last connection, whose life was open then, *may* continue that
life. Tank ids rest before a room gives them again, so it nearly always does; the check allows both. At the end every player leaves;
the program waits until both nodes have sent their spool (`spool.files` = 0 in the status), then counts the rows of
`tanio_ranking.life_result` per test account that started after the run's start. Each account must have at least as many rows as
sure lives (fewer is a lost result) and at most as many as sure and maybe lives together (more is a result twice).

A tank that leaves in a fight stays until 10 s after the last hit, and one whose connection broke stays 30 s (`game-protocol.md` §2),
so some results come later. While results are missing and none is there twice, the check counts again every 2 s, for up to 60 s.

### 3.5 Drain

`--drain 2@25` calls `POST /internal/drain` on node 2 with `{minutes: 3}`. Its players keep playing; after 3 minutes their lives end
with `DRAIN`, they are closed, and their `/play` goes to node 1. Node 1 has room for 72 × 18 = 1,296 players, so some get 503 for a
while: that is expected and counted. The results check covers the drained lives too.

## 4. Runs

| Run | Players | WebSocket | Why |
|---|---|---|---|
| A | 2,070 for 30 min, drain of node 2 at minute 25 | direct | the targets of D119 |
| B | 500 for 10 min | through nginx with TLS (`--ws nginx --nginx https://127.0.0.1:8443`) | nginx's CPU per player with TLS, as in production |

## 5. Results (2026-12-22)

On the dev server: 4 Arm cores (Neoverse-N1), 15 GB. All reports are in `var/loadtest/<time>/report.txt` (not in git).

### 5.1 The runs

| Run | Set-up | Room tick p99 | Worker p99 | Gap p99 | GC pauses p99 | Results | Errors of the players | CPU % of a node |
|---|---|---|---|---|---|---|---|---|
| A | 2,070 players, 30 min, drain of node 2 at minute 25. 2 nodes with NIO, 2 I/O threads + 2 workers each; the first version of the test program | 12.3 ms | 65 ms | 148 ms | 74, 54 ms | 1,683 "missing": the test program counted a takeover as a new life | 1,162 `SLOW` kicks at the end of the drain, 208 broken connections, 83 lost | 104, 98 |
| C | 1,035 players, 8 min, warm-up 120 s. 1 node on cores 0–1, the rest on 2–3. NIO, 2 + 2 | 6.28 | 30.2 | 64 | 16.3 | 1,720 of 1,720 | none | 102 |
| D | as C, with epoll | 6.37 | 94.5 in one window, else 17–29 | 62 | 13.1 | 1,815 of 1,815 | none | 92 |
| E | as D, 1 I/O thread + 1 worker, the class list built once | **3.25** | 30.0 in one window, else 16–24 | 65 | 13.0 | 1,722 of 1,722 | none | 84 |
| B | 500 players, 10 min, 2 nodes, WebSocket through nginx with TLS. Epoll, 1 + 2 | **2.76** | **8.9** | **59** | 20.1, 21.4 (G1 goal 20 ms) | 1,165 of 1,165 | none | 29, 24; nginx 49 |
| A2 | as A with the first changes of §5.2: epoll, 1 + 2, G1 goal 10 ms, the lobby's check. The test program took 1.4 cores | 8.30 | 32.2 | 93 | 36.9, 49.6 | **10,342 of 10,342** (476 maybe) | 22 connections reset at the end of the drain, 9 closed late after `Leave`; no `SLOW` kick | 98, 87 |
| A3 | as A2 with the changes of §5.2: 2 I/O threads + 2 workers (the defaults), the close (1 s then), the I/O rule, files of 100 results. The test program took 1.25 cores | 11.3 | 43.0 | 90 | 58.8, 63.0 | **11,043 of 11,043** (444 maybe) | 6 connections reset at the end of the drain; no `SLOW` kick | 98, 95 |
| E2 | as E (1 node on cores 0–1, 1 + 1, 1,035 players, 8 min) with every change of §5.2. The dev MySQL isn't pinned and also runs on cores 0–1 | **3.26** | 47.0 in two windows with a stall, else 18–30 | 63 | 15.6 | 1,707 of 1,707 (26 maybe) | none. 23 `PLAY_NO_ROOM` while the node counted as slow for a moment | 91 |

The delay of the packets (§1, from run A3 on): in A3 p99 113 ms over the run, 50–100 ms while steady, and up to 800 ms for 20 s
after the end of the drain; the I/O of node 1 was then up to 450 ms behind, and the lobby held new players back until it caught up.
In A2, with one I/O thread, the same moment had up to 8 s. In run E2 (1,035 players on 2 cores) p99 45 ms; two short stalls of
the node (one at a whole minute, §5.2) brought it up to 319 ms, and within 30 s it was back under 40 ms.

Traffic per player in every run: 890–920 B/s down, about 220 B/s up (the targets: 3 KB/s and 0.5 KB/s). The heap after a
collection was at most 161 MB (target 1 GB); no full collection. No `ERROR` line in any log of any run.

### 5.2 What the runs showed and what changed

| Finding | Change |
|---|---|
| **The end of a drain** (run A). The 690 players of node 2 came back within seconds, and node 1 was full (72 rooms). Each `/play` still asked player-service for the battle profile and node 1 for a seat; the services took the cores (MySQL 67 %, player-service up to 82 %); node 1's I/O thread fell behind, its players' packets were up to 10 s late, and about 1,200 of them got `SLOW` kicks | When no node has a seat, the lobby answers 503 `PLAY_NO_ROOM` before it asks player-service, and it opens no room on a node whose rooms are all open (`maxRooms` in the node status, `lobby.md` §4.4). The services run with a lower CPU priority (§2 `SERVICE_NICE`; in production §5.3) |
| **Sockets**. With Java's NIO the I/O threads of a node with 1,000 players took 86 % of a core | Netty's epoll on Linux: 69 % (`tanio.game.native-transport`, default true; Windows keeps NIO) |
| **Threads and cores**. A node with 2 I/O threads + 2 workers on 2 cores: room tick p99 6.3 ms; with 1 + 1 on the same cores 3.25 ms. A tick that waits for a core comes late | Each busy thread of a node needs a core (`realtime-and-rooms.md` §5.2); production in §5.3 |
| **The class list**. `TankClasses.children` built a new list with a stream at each call (the bots and the class choice ask often): 13 % of the workers' time in Java Flight Recorder | Built once when the game data loads |
| **GC**. With `MaxGCPauseMillis=20` the pauses were 20–21 ms (run B): G1 meets its goal only on average | Goal 10 ms, half the target |
| **The test program** (the review of step 2f and run A). A takeover counted as a new life; on a full box the program fell behind and its own pauses looked like late packets | §3.2–§3.4 as they are now: sure and maybe lives, late steps dropped, its own target and GC log |
| **The I/O thread fell behind** (run A2). During the drain the players that left node 2 came back on node 1 (1,000 → 1,300 players). Its one I/O thread couldn't keep up on the full server: it was up to 8 s behind, so its players got 8 s old packets, still 50 ms apart; the gaps didn't show it, and the lobby kept sending players there | A node keeps 2 I/O threads (the default). Each node measures how long a probe waits in the queue of its I/O threads (`ioDelayMs` in the status); the lobby places no new players on a node more than 200 ms behind (`realtime-and-rooms.md` §5.2). The test measures the delay of every packet (§1) |
| **Resets at the end of the drain** (run A2). 22 of 680 players read no `Kick`: the server closed the connection at once after its Close frame, their next inputs got a TCP reset back, and the reset deleted the `Kick` before they read it | The server waits up to 3 s for the client's Close (`game-protocol.md` §10). The test program didn't answer the server's Close frame, as a phone's WebSocket library does; it does now. Before that, run A3 still had 6 resets |
| **A result call took longer than 10 s** (run A2). At the end of the drain node 2 sent 680 results; ranking needed more than the read timeout for a file of 500 on the full server. The spool sent it again, ranking found the duplicates: nothing lost | Files of at most 100 results (`realtime-and-rooms.md` §9) |
| **A slow window now and then**. In runs C, D and E the worst worker sample was in a 10 s window with a whole minute (17:30, 17:34, 17:45, 17:55), up to 94 ms, while all others were under 30 ms. The dev server is a virtual machine: in the second after a whole minute its host takes 2–10 % of every core (`mpstat`, column `%steal`), so a worker round there can be up to 100 ms late. Run E2 had two such windows: one at 19:45:00, one at 19:43:40; the dev MySQL isn't pinned and shares the node's cores. No skipped tick, no long GC pause, no log line in either. Not the game-server's code | None in the code. The production host must have cores of its own: `%steal` 0, no burstable virtual machine (§5.3) |

### 5.3 Capacity of the production host (D135)

The cores of the dev server are Arm cores of 2020; the production host (x86_64, D45) is probably faster per core. A run on that host
before the public test measures again with these settings (§5.4).

| Part | Busy cores at 2,000 players | From |
|---|---|---|
| 2 game-servers | 2 × 0.85–0.95 | runs D and E: 84–92 % of a core with 1,035 players |
| nginx with TLS | about 2 | run B: 49 % with 500 players. Two thirds of it is system time: each frame is a read and a write, and a player has 40 frames per second (20 packets down, 20 inputs up). TLS is the smaller part |
| identity, player, ranking, lobby | about 0.5, more for a minute after a drain | run A2 |
| Together | **about 4.5 of 8** | |

| Setting (systemd units of Phase 3) | Value | Why |
|---|---|---|
| Threads of a game-server | 2 I/O + 2 workers (the defaults) | after a drain a node can have 72 × 18 = 1,296 players; one I/O thread was up to 8 s behind with 1,300 (run A2) |
| CPU priority | `CPUWeight=400` for the game-server units and nginx, the default 100 for the services; each node directly in `system.slice` (`Slice=`), else the weight counts only between the two nodes (D194) | a burst of the services can't take the cores from the rooms (run A) |
| CPU pinning | none at first. If the run on the production host shows a room tick p99 over 5 ms: node 1 on cores 0–1, node 2 on 2–3 (`CPUAffinity`), each with 1 I/O thread + 1 worker, nginx and the services on the other 4. The same run then checks the one worker: p99 ≤ 25 ms | runs E and E2: room tick 3.25 ms on 2 cores, but the one worker of E2 had 18–30 ms with 1,000 players, near the target |
| JVM of a game-server | `-Xms2g -Xmx2g -XX:+UseG1GC -XX:MaxGCPauseMillis=10`, GC log | heap after a collection at most 161 MB; pauses p99 13 ms |
| The host | cores of its own: a physical server, or a virtual machine with dedicated cores; `mpstat 1` shows `%steal` 0 | the dev server lost up to 100 ms of every core at whole minutes (§5.2) |

### 5.4 Targets

| Target (D119) | Met | Note |
|---|---|---|
| Room tick p99 ≤ 5 ms | yes: runs E, E2 and B | not on a full box: in runs A, A2 and A3 4 cores carry 2 nodes, the services, the logins and the test program (1.3 cores) |
| Worker p99 ≤ 25 ms | yes: run B; runs E and E2 apart from one or two windows with a stall (§5.2) | the same. One worker with 1,000 players (E2) is near the target: 18–30 ms |
| Traffic | yes: every run | |
| Gap p99 ≤ 80 ms | yes: runs B–E, E2 | the same as the room tick |
| Not D119: delay p99 ≤ 100 ms | yes: run E2 (45 ms) | measured from run A3 on; on the full box 113 ms (A3) |
| GC pauses p99 ≤ 20 ms | yes: runs C–E, E2 (15.6 ms with the goal of 10 ms) | not on a full box: 37–63 ms in A2 and A3, where the collector waits for a core too |
| Results, also with a drain | yes: runs B–E, E2, A2 and A3 | |
| No ERROR, no protocol error | yes: every run | |

**Decision (D135)**: the targets are met where a node has its cores, which the production host gives it (§5.3). Phase 2 is done;
before the public test (end of Phase 3) this test runs once on the production host, with 2,070 players and the settings of §5.3. The
test program then runs on another computer, since it would take 1.5 cores from the host; it reaches identity and the lobby through an
SSH tunnel, because nginx allows 5 logins per second and IP.
