# Operations: release, deploy, backups, restore

Status: built in step 3f (D145, D157). Rehearsed on the dev server with user units and on RHEL 9 in Docker (§10, D194).

One command does the work on the app host: **`tanio`** (`deploy/bin/tanio` in the repository, `bin/tanio` in every release).

| Command (as root: `sudo tanio …`) | What it does |
|---|---|
| `tanio status` | the release, every instance and its health, the backup and the binlog copy, every game node |
| `tanio deploy <file> [--drain-minutes N] [--new-databases]` | checks and unpacks a release file, applies its change files, switches, restarts in order (§4) |
| `tanio rollback [--drain-minutes N]` | back to the release before, restarts in the same order (§5) |
| `tanio restart [all\|identity\|player\|ranking\|game\|lobby] [--drain-minutes N]` | restarts in the order of a deploy, game nodes drained |
| `tanio drain <node> [minutes]` · `tanio kick <node> <accountId>` · `tanio bots <node> on\|off [fill-to]` | game nodes (`administration.md` §4.6) |
| `tanio threads <service> <instance>` | Java's thread dump of a busy or stuck instance into its journal (§9) |
| `tanio backup` | one dump of all four databases now; the timer runs it every night (§7). Runs as the user `tanio` |
| `tanio restore <dump> --to <cnf> [--until "YYYY-MM-DD HH:MM:SS" \| --until-position <file>:<pos> \| --dump-only]` | into an empty MySQL, the fast way, then the binlog (§8). Runs as the user `tanio` |
| `tanio binlog`, `tanio run <service> <instance>` | used by the systemd units, not by hand |

On the dev server `env/tanio.sh` runs the same script with the settings of `backend/local`.

## 1. The release file

**`tanio-<version>.tar.gz`**, one folder `tanio-<version>/` inside:

| Path | What |
|---|---|
| `lib/` | the five fat JARs (`identity-service.jar`, `player-service.jar`, `ranking-service.jar`, `lobby-service.jar`, `game-server.jar`) and `restore-split.py` |
| `bin/tanio` | the command above |
| `systemd/` | the units (§2) and `nginx.service.d/tanio.conf` |
| `nginx/` | `tanio-common.conf`, `tanio-routes.conf` (installed by deploy), `upstreams-prod.conf` (copied by hand once, §3) |
| `admin/` | the web admin page (`administration.md` §7); nginx serves it from `/opt/tanio/current/admin/` |
| `db/<service>/` | `schema.sql`, `seed.sql`, `changes/*.sql` of identity, player, ranking and lobby |
| `VERSION`, `SHA256SUMS` | the version; a SHA-256 for every file. Deploy refuses the file if one doesn't match |

How to make it:

| Where | How |
|---|---|
| Windows, Eclipse | run `release build` (builds and tests everything), then `4 release file` and type the version |
| dev server | `env/release.sh <version>` (builds and tests, then packs); `--no-build` packs the JARs that are in `backend/dist` |

- The version: letters, digits, `.`, `_`, `-`, up to 40 characters, for example `1.0.3`. **A new build always gets a new
  version.** Deploy refuses a file whose version is on the server already with other files.
- The file is about 200 MB. The build prints its SHA-256: compare it on the server after the copy (`sha256sum <file>`).
- Text files get Linux line ends, also when Eclipse on Windows makes the file. `bin/tanio` and `restore-split.py` are executable.

## 2. The app host: folders and files

| Path | Owner, mode | What |
|---|---|---|
| `/opt/tanio/releases/<version>/` | root, 0755 | the unpacked releases; the newest 5 stay, and always `current` and `previous` |
| `/opt/tanio/current`, `/opt/tanio/previous` | root | symlinks to a release; switched atomically |
| `/opt/tanio/current/admin/` | root, 0644 | the web admin page; nginx serves it under `/admin/` (`administration.md` §7) |
| `/opt/tanio/deploy.log`, `/opt/tanio/positions.log` | root | everything deploy, rollback and restart printed; the binlog position before the change files of each release (§4) |
| `/usr/sbin/tanio` | root | symlink to `/opt/tanio/current/bin/tanio` (`sudo` on RHEL 9 finds commands only in `/usr/sbin`, `/usr/bin`, `/sbin`, `/bin`) |
| `/etc/tanio/tanio.properties` | root:tanio 0640 | the services' settings: database, secrets, game nodes (§3) |
| `/etc/tanio/jwt-private.pem`, `jwt-public.pem` | root:tanio 0640 | the token keys, made on this host (never the ones of a PC) |
| `/etc/tanio/tanio.env` | root:tanio 0640 | shell variables of `tanio` and the units: instances, heaps, Java (§3) |
| `/etc/tanio/mysql-admin.cnf` | root 0600 | MySQL user `tanio_admin`: change files and new databases; only `sudo tanio deploy` reads it |
| `/etc/tanio/mysql-backup.cnf` | root:tanio 0640 | MySQL user `tanio_backup`: dumps, the binlog copy, positions |
| `/var/lib/tanio/<service>-<n>/` | tanio 0750 | working folder of an instance; a heap dump lands here after an OutOfMemoryError |
| `/var/lib/tanio/spool/game-server-<n>/` | tanio | results that ranking didn't take yet (`realtime-and-rooms.md` §9) |
| `/var/log/tanio/<service>-<n>.log` | tanio 0750 | plain text logs; 100 MB per file, 14 days, at most 3 GB per instance |
| `/var/log/tanio/gc-<service>-<n>-<start time>.log*` | tanio | GC logs, one set per start, 5 × 20 MB; removed after 14 days |
| `/var/backups/tanio/dumps/`, `…/binlog/` | tanio 0700 | the nightly dumps and the copied binlog, 14 days (§7); `binlog-before-<date>/` after a restore |
| `/etc/systemd/system/tanio-*.service`, `tanio.target`, `tanio-backup.timer` | root | installed by deploy from the release |

Units and ports (all on 127.0.0.1; nginx is the only door, `architecture.md` §5):

| Unit | Port | Instances (tanio.env) |
|---|---|---|
| `tanio-identity@<i>` | 8110 + i − 1 | `TANIO_IDENTITY` (2) |
| `tanio-player@<i>` | 8120 + i − 1 | `TANIO_PLAYER` (2) |
| `tanio-ranking@<i>` | 8130 + i − 1 | `TANIO_RANKING` (2) |
| `tanio-lobby` | 8140 | `TANIO_LOBBY` (1) |
| `tanio-game@<n>` | 9100 + n | `TANIO_NODES` ("1 2") |
| `tanio-backup.timer` → `tanio-backup` | – | every night at 03:00 UTC |
| `tanio-binlog` | – | always running |

All units run as the user `tanio`, restart after a crash (`Restart=on-failure`, the binlog copy always) and start at boot
(`tanio.target`). The game nodes and nginx get `CPUWeight=400`, the web services the normal 100 (D135).

## 3. First installation (once)

**On the MySQL host** (MySQL 8.0.28, `database.md` §9 for the other settings):

1. In `my.cnf`: `server-id=1`, `log-bin=binlog`, `binlog_expire_logs_seconds=1209600` (14 days), `require_secure_transport=ON`.
2. The users, each only from the app host (`database.md` §4). Strong passwords, different ones:

```sql
CREATE USER 'tanio_admin'@'<app host>' IDENTIFIED BY '…';
GRANT ALL ON `tanio\_%`.* TO 'tanio_admin'@'<app host>';
CREATE USER 'tanio_backup'@'<app host>' IDENTIFIED BY '…';
GRANT SELECT, SHOW VIEW, TRIGGER, LOCK TABLES, EVENT ON `tanio\_%`.* TO 'tanio_backup'@'<app host>';
GRANT RELOAD, PROCESS, REPLICATION CLIENT, REPLICATION SLAVE ON *.* TO 'tanio_backup'@'<app host>';
CREATE USER 'tanio_identity'@'<app host>' IDENTIFIED BY '…';
GRANT SELECT, INSERT, UPDATE, DELETE ON tanio_identity.* TO 'tanio_identity'@'<app host>';
-- the same for tanio_player (tanio_player.*), tanio_ranking (tanio_ranking.*), tanio_lobby (tanio_social.*)
```

**On the app host** (RHEL 9):

1. The user: `useradd --system --home-dir /var/lib/tanio --shell /sbin/nologin tanio`.
2. JDK 8u292 (for example in `/opt/jdk8u292`) and the MySQL client tools (`mysql`, `mysqldump`, `mysqlbinlog`): the 8.0.28 ones,
   or RHEL 9's package `mysql` (8.0.46 in the rehearsal of §10, with a server 8.0.28: backup, binlog copy and restore work).
   `tanio` also needs `python3` and `curl`; both are in a RHEL 9 base install (`dnf install python3 curl-minimal` if not).
3. Folders: `install -d -o tanio -g tanio -m 0750 /var/lib/tanio /var/log/tanio` and
   `install -d -o tanio -g tanio -m 0700 /var/backups/tanio`; `install -d -o root -g tanio -m 0750 /etc/tanio`.
4. `/etc/tanio/tanio.env`, for example (bash reads it and systemd too: a value with spaces in double quotes):

```bash
JAVA_HOME=/opt/jdk8u292
TANIO_IDENTITY=2
TANIO_PLAYER=2
TANIO_RANKING=2
TANIO_LOBBY=1
TANIO_NODES="1 2"
TANIO_DRAIN_MINUTES=15
# optional: TANIO_MYSQL_BIN (folder of the MySQL tools, else PATH), TANIO_HEAP_GAME=2g (identity 512m, player 1g,
# ranking 512m, lobby 1g), TANIO_JAVA_OPTS="-Xss512k …", TANIO_BACKUP_DAYS=14, TANIO_KEEP_RELEASES=5, TANIO_RESTORE_WORK
```

5. `/etc/tanio/tanio.properties`: start from `backend/local/tanio.properties` of the dev server and change every value.

| Key | Production value |
|---|---|
| `tanio.environment` | `production` (never `dev`) |
| `tanio.db.host`, `tanio.db.ssl-mode` | the MySQL host and port; `REQUIRED` |
| `tanio.db.<service>.user`, `tanio.db.<service>.password` | for identity, player, ranking, lobby: the users above (without them `tanio.db.user` is used) |
| `tanio.internal-token`, `tanio.game.ticket-secret`, `tanio.payment.callback-secret` | new random values (`openssl rand -base64 32`) |
| `tanio.payment.gateway` | `none` until the real payment API is built (never `stub`: it gives gems for free) |
| `tanio.swagger` | `false` |
| `tanio.game.nodes[0].id=1`, `tanio.game.nodes[0].url=http://127.0.0.1:9101` | every game node the lobby may use, one pair per node. **The lobby knows only these** |
| `tanio.player.url`, `tanio.ranking.url` | `http://127.0.0.1:8120,http://127.0.0.1:8121` (and 8130,8131): with 2 instances, the second is tried when the first doesn't answer |

6. The keys: `openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out /etc/tanio/jwt-private.pem` and
   `openssl pkey -in /etc/tanio/jwt-private.pem -pubout -out /etc/tanio/jwt-public.pem`.
7. The two MySQL files, created empty with their mode first, then filled with an editor:
   `install -m 0600 -o root -g root /dev/null /etc/tanio/mysql-admin.cnf` (user `tanio_admin`; deploy refuses it if others can
   read it) and `install -m 0640 -o root -g tanio /dev/null /etc/tanio/mysql-backup.cnf` (user `tanio_backup`):

```ini
[client]
host=<MySQL host>
port=3306
user=tanio_admin
password=…
ssl-mode=REQUIRED
```

   Last: `chown root:tanio` and `chmod 0640` for `tanio.properties`, `tanio.env` and the two `.pem` files.

8. nginx 1.18: `install -d /etc/nginx/tanio`; copy `nginx/upstreams-prod.conf` of the release there once (it names the instances
   of this host; add the operators' IPs for the admin API and the web page `/admin/`; keep `keepalive_timeout 30s`, below
   Tomcat's 60 s, so no request goes out on a connection that Tomcat is just closing, D193). `nginx/nginx.conf.example` of the release
   shows the main file (D191): `worker_connections 16384` and `worker_rlimit_nofile 65536` (the package's 1024 would refuse
   players), `include /etc/nginx/tanio/tanio-common.conf;` and `include /etc/nginx/tanio/upstreams-prod.conf;` inside `http {}`,
   port 80 only sending to 443, and `include /etc/nginx/tanio/tanio-routes.conf;` inside the `server {}` with TLS 1.2 and 1.3 on
   443 and the owner's certificate. Copy `systemd/nginx.service.d/tanio.conf` to `/etc/systemd/system/nginx.service.d/`, then
   `systemctl daemon-reload` and `systemctl enable nginx` (**not** `--now`: `tanio-common.conf` and `tanio-routes.conf` come with
   the first deploy of step 9, which then starts nginx). SELinux: `setsebool -P httpd_can_network_connect 1`. firewalld:
   only 80 and 443. The services and the game nodes listen on 127.0.0.1 only. nginx 1.18 built from source on RHEL 9 needs
   `--with-cc-opt=-Wno-deprecated-declarations`: OpenSSL 3 marks functions as old that 1.18 still uses (`env/rhel9/Dockerfile`).
9. The first deploy, with the script inside the file:

```bash
tar -xzf tanio-1.0.0.tar.gz tanio-1.0.0/bin/tanio
sudo ./tanio-1.0.0/bin/tanio deploy tanio-1.0.0.tar.gz --new-databases
sudo ln -s /opt/tanio/current/bin/tanio /usr/sbin/tanio
sudo tanio backup && sudo tanio status
```

`--new-databases` makes a database that doesn't exist yet from `schema.sql` and `seed.sql` and notes its change files as applied.
Without it, deploy stops when a database is missing, so a typo in the host can't create empty databases.

10. The game settings before players come: `season.first-day` and the others of `administration.md` §4. `season.first-day` is
    in ranking and in the lobby (D182): set both with the form on the admin page (Switches), before the first match of a season;
    each service refuses a new day once it has season data, and its other instances keep the old one up to 60 s. If the two
    ever differ and the lobby refuses, copy ranking's row by hand and restart the lobby: `UPDATE tanio_social.setting SET value =
    (SELECT value FROM tanio_ranking.setting WHERE name = 'season.first-day') WHERE name = 'season.first-day'`.

## 4. A release, step by step

1. Make the file (§1) and copy it to the app host, for example with WinSCP.
2. `sha256sum tanio-1.0.3.tar.gz`: the same as the build printed? If not, copy it again.
3. `sudo tanio deploy tanio-1.0.3.tar.gz`. It takes 2 minutes plus the drain of each game node (`TANIO_DRAIN_MINUTES`, 15;
   `--drain-minutes 5` for a quiet hour). If the SSH connection drops, it goes on: `tail -f /opt/tanio/deploy.log` after a new
   login. Ctrl-C stops it (a node may then stay drained: `sudo tanio restart game`).

What deploy does, in this order. When a step fails, it stops there and says what to do:

| Step | What | If it fails |
|---|---|---|
| unpack | into `/opt/tanio/releases/<version>`; every file must match `SHA256SUMS` | nothing changed: copy the file again |
| hand over | the `tanio` of the **new** release does the rest, so its own fixes count already | – |
| nginx | installs its changed files and reloads (`nginx -t` first; nginx starts if it doesn't run yet) | the old files are back and nothing else changed; the old release runs on. **Don't roll back** (that would go to the release before it) |
| databases | lists the change files that a database doesn't have yet (table `schema_change`), in the order of `changes/order.txt` (D191) | a file that isn't listed there, or a listed file that is missing: nothing changed but nginx; fix the release |
| check | if there are change files: a dump of the last 26 hours must exist (the nightly one is enough) | nothing changed: `sudo tanio backup`, then deploy again |
| position | writes the binlog position into `/opt/tanio/positions.log` | – |
| change files | applies them one by one, each noted in `schema_change`; a table change waits at most 30 s for running transactions | nothing switched but nginx (its files serve the old release too), the old release runs on. See §9: statements before the error may be applied |
| units | installs changed units (`daemon-reload`), enables the instances of `tanio.env` | – |
| switch | `current` → the new release, `previous` → the old one | – |
| restart | player → ranking → identity → game nodes (each drained first, one after the other) → lobby; each instance must be healthy within 3 minutes before the next one | stops: the instances after it still run the old release. Read the log it names, then `sudo tanio rollback` |
| clean | removes old releases beyond 5 | – |

- **Why this order**: a service that receives events (player, ranking, lobby) is new before the senders send new fields, so an
  old receiver never drops a new field and marks the event as done (D145). The lobby goes last: the game nodes read its tickets,
  and its sockets reconnect once.
- **A new field one release later** (D191): the lobby is a receiver too (events of identity, player and ranking) and stays old
  while the nodes drain, and a rollback mixes the releases the other way. So a field that a receiver must understand is sent only
  from the release after the one that taught the receiver to read it; until then the receiver reads it, and nobody sends it.
- **Change files only add** (a column, a table, an index) and must work with the old release too: a rollback never undoes them
  (`database.md` §3). Remove a column one release later.
- A running instance keeps its own release folder, so `current` can move on while it runs.
- During a drain the lobby sends new players to the other node. With one node, players wait until it's back (`PLAY_NO_ROOM`).
- **Tournaments** (D186): better deploy outside a tournament's time. A lobby restart ends its squads; they open again in the next
  run, and a game that hadn't started gets its full time from the restart on. A game that plays goes on. With one node, its drain
  can make a game wait: after 10 min the better seed wins it. Keep `mode.GUILD_WAR.enabled` on while a tournament runs. From 10 min
  before its games the room reserve keeps rooms free for them (D188): other modes may get `PLAY_NO_ROOM` for a while when every
  node is full; `contest.room-reserve-minutes` 0 switches it off.
- After the deploy: `sudo tanio status`. Every line `healthy`, no node `doesn't answer`.

## 5. Rollback

`sudo tanio rollback` switches `current` back to `previous` and restarts in the **reverse** order: lobby → game nodes → identity →
ranking → player. So the senders are old again before their receivers, and no new field is dropped. Change files stay (they only
add).
Rolling back twice brings the newer release back. A release older than `previous` can be deployed again from its file (the same
version and the same file are allowed).

## 6. Every day

| Task | How |
|---|---|
| Is everything healthy? | `sudo tanio status`; the status page of each service (`administration.md` §5, "See if everything is healthy") |
| Logs | `/var/log/tanio/<service>-<n>.log`; a start that fails at once: `journalctl -u tanio-player@1 -n 100` |
| Restart one service | `sudo tanio restart ranking` (all its instances, one after the other) |
| Update only the settings | change `/etc/tanio/tanio.properties`, then `sudo tanio restart all` |
| Stop everything | `sudo systemctl stop tanio.target` (game nodes save every life within 10 s); start: `systemctl start tanio.target` |
| Space | `df -h /var/backups /var/log`: the backups need about 90 GB at 2,000 CCU (`architecture.md` §5) |

## 7. Backups and the binlog copy

As in `database.md` §10 (D71): one dump of all four databases every night at 03:00 UTC, and a copy of the binlog all the time.
Both stay 14 days in `/var/backups/tanio`.

- `tanio status` shows both: `backup: tanio-20270105-030012.sql.gz, 7 h old` (older than 26 h: TOO OLD) and
  `binlog copy: active, copied binlog.000042 up to 18301266; MySQL writes binlog.000042 18301266`. The two numbers should be
  close; when they stay apart, read `journalctl -u tanio-binlog`.
- `NOT COPYING` under that line: the copy doesn't run or is a file behind. `journalctl -u tanio-binlog` says why; the unit tries
  again every 10 s, so a short MySQL restart heals itself.
- A dump by hand: `sudo tanio backup` (needed before a deploy with change files when last night's dump failed). It runs as the
  user `tanio`, like the timer, so the files stay the user's.
- The copy goes on with the newest file it has. **After a restore or with a new MySQL** the old files don't belong to the new
  server (it notes the MySQL's `server_uuid`): the unit stops with `the files in … come from another MySQL`. Then:
  `sudo mv /var/backups/tanio/binlog /var/backups/tanio/binlog-before-<date>`, `sudo tanio backup`,
  `sudo systemctl restart tanio-binlog`. The nightly backup removes the old folder after 14 days.
- `isn't on MySQL any more`: the copy was stopped longer than MySQL keeps its binlog (14 days). Then the same steps.
- A dump that fails or isn't a whole gzip file is removed at once and the command fails (the timer's unit shows it); a `.part`
  that a killed run left goes after a day (D191).
- **Off the host** (the owner's job, D191): both stay on the app host and belong to the user `tanio`, so a lost disk or a broken
  service account could take them with the data. Copy `/var/backups/tanio` every day to another host or storage, pulled by a user
  that the services can't reach (for example `rsync` from the backup host, read-only), and keep 14 days there too.

## 8. Restore

`tanio restore` loads a dump into an **empty** MySQL the fast way and replays the copied binlog after it:

1. splits the dump into tables (only the primary keys), data, keys and foreign keys (`lib/restore-split.py`);
2. creates the tables, loads the data with 4 connections at once, then builds the keys, the foreign keys last;
3. replays the binlog from the dump's position, up to `--until` (UTC) or to its end;
4. prints the rows of every table.

It refuses a MySQL that has `tanio_` databases already, so it can never run into the live one. It runs as the user `tanio`, never
as root: the dumps and the binlog belong to that user, and as root a changed file could make the `mysql` client run commands.
The work files lie next to the backups (up to 10 times the dump; it checks the space; `TANIO_RESTORE_WORK` sets another folder)
and are removed at the end.

Before it loads anything it checks: the binlog file of the dump's position is in the folder; with `--until`, the dump is older
than that moment (its name has its time) and the copy reaches it. So a restore never ends quietly at the dump.

| Option | Meaning |
|---|---|
| `--to <cnf>` | a `[client]` file with a user that has every right `WITH GRANT OPTION`, for example `root` of the new MySQL: it creates the databases, sets global variables and replays the GRANTs of the binlog. The user `tanio` must read it: `install -m 0600 -o tanio /dev/null /var/lib/tanio/restore.cnf`, fill it, remove it afterwards |
| `--until "YYYY-MM-DD HH:MM:SS"` | replay the binlog up to this moment, **UTC** |
| `--until-position binlog.000042:18301266` | up to this position, for example the line of `/opt/tanio/positions.log` before a release's change files |
| `--dump-only` | only the dump, no binlog (when the copy is lost) |
| `--binlog <folder>` | another folder with the copied binlog (default `/var/backups/tanio/binlog`) |

**Monthly restore test** (D46): a second MySQL 8.0.28 on any machine, then

```bash
sudo tanio restore /var/backups/tanio/dumps/<the newest>.sql.gz --to /var/lib/tanio/restore.cnf
```

Compare a few counts with production (`SELECT COUNT(*) FROM tanio_player.player`) and write the time into the table of §10.3.

**After an accident** (for example a table dropped at 14:05:30 UTC):

1. `sudo systemctl stop tanio.target`. Game nodes save their lives; results wait in their spool.
2. Find the time just before the accident, **in UTC**:
   `TZ=UTC mysqlbinlog -v --base64-output=DECODE-ROWS /var/backups/tanio/binlog/<file> | less` (search `DROP`); without `TZ=UTC`
   mysqlbinlog shows the host's time zone. Or take the time from the admin audit (UTC) or the logs (UTC).
3. An empty MySQL: a new data folder on the MySQL host (`mysqld --initialize`), or another host. The settings of §3, step 1.
4. Create the users of §3 on it **first** (the dump has only the four databases, no users; the binlog may change a user's
   password, which needs the user).
5. `sudo tanio restore <dump before the accident> --to <cnf of the new MySQL> --until "2027-01-05 14:05:29"`. If the replay stops
   at an account statement, the message says what to do: a `GRANT` or `ALTER USER` needs the user (step 4) and a `--to` user
   `WITH GRANT OPTION`; a `CREATE USER` of a user that exists needs a new empty MySQL with the users but that one.
6. Point `tanio.db.host` and the two cnf files at the new MySQL if it is another host. Move the old binlog copies aside and make
   a new dump (§7), then `sudo systemctl start tanio.target`. Waiting results and events are delivered; duplicates are skipped
   (`database.md` §6).

The replay runs with `TZ=UTC`, so `--until` is always UTC. Without `--until` the replay goes to the end of the copy, the
accident included.

## 9. When something goes wrong

| What you see | What to do |
|---|---|
| deploy: `tanio-player@2.service isn't healthy` | read `/var/log/tanio/player-2.log` and `systemctl status tanio-player@2`. The instances after it still run the old release: `sudo tanio rollback` |
| deploy: `no dump of the last 26 hours` | `sudo tanio backup`, then deploy again. Look why the nightly dump failed: `journalctl -u tanio-backup` |
| deploy: `<file> failed (see above)` | the change file has an error. Nothing was switched. MySQL can't undo a table change, so the statements before the error stay applied: look which (`SHOW CREATE TABLE`), then fix the file so it does only the rest, and deploy it in a new version. The files before it are applied and noted |
| deploy: `release <v> exists already with other files` | a new build with an old version: give it a new version |
| deploy: `the database tanio_… doesn't exist` | the wrong MySQL host in `mysql-admin.cnf`? Only at the first installation: `--new-databases` |
| deploy: `nginx refused the new …` | `nginx -t` shows why. The old files are back and nothing else changed: **don't roll back**. Fix the files in a new version |
| deploy: `nginx refused the new …` with `unknown "tanio_admin_root" variable` | a host installed before step 4c: add `map $uri $tanio_admin_root { default /opt/tanio/current; }` to `/etc/nginx/tanio/upstreams-prod.conf`, then deploy again |
| deploy cut off (Ctrl-C, a crash of the host) | `tail -50 /opt/tanio/deploy.log` shows the last step. `sudo tanio status`: if it shows the new release as current, `sudo tanio restart` brings every instance to it; else deploy the same file again (applied change files are noted, so it goes on from there). A node that drains stays so until it restarts |
| a node `doesn't answer` in `tanio status` | `systemctl status tanio-game@1`; the log. Busy without players (high CPU in `top`)? `sudo tanio threads game 1`, keep the journal and the GC log for the developers, then `sudo tanio restart game` |
| `Receiver … doesn't take events` | a WARN during a restart is normal; the events wait. An ERROR means it's down for 2 minutes: check that service |
| `Spool: ranking-service can't take results` | ranking is down or restarting; the results wait in the spool and go when it's back (`realtime-and-rooms.md` §9) |
| `NOT COPYING` under the binlog copy, `come from another MySQL`, `isn't on MySQL any more` | §7 |
| `/admin/` gives 404 | the browser's IP isn't in `$tanio_admin_ip` of `upstreams-prod.conf` (behind a proxy: the IP nginx sees) |
| `/admin/` gives 403 | `ls -lZ /opt/tanio/current/admin`: every file must be readable by others; SELinux: `restorecon -R /opt/tanio` (nginx reads `usr_t`) |
| the page stays empty | an old browser (it needs JavaScript modules): a current Chrome, Edge or Firefox |
| a node or service `Failed with result 'core-dump'` in the journal (the JVM crashed) | systemd starts it again after 5 s; the lives that ran on a node lose their results. Keep `/var/lib/tanio/<service>-<n>/hs_err_pid*.log` and `coredumpctl list` for the developers. Twice: tell them at once (the rehearsal on aarch64 saw it twice, D194) |
| disk almost full | `/var/log/tanio` (heap dumps in `/var/lib/tanio/<service>-<n>/*.hprof` can be removed after the developers have them), then the backups |

## 10. The rehearsals on the dev server

### 10.1 With user units (2026-12-23)

Without Docker, the dev server rehearses the same script and units as **user units**: `TANIO_ROOT` puts every
folder below `var/rehearsal`, `TANIO_SYSTEMCTL="systemctl --user"` replaces `systemctl`, and the units lose `User=` and `Group=`.
A second MySQL 8.0.28 on port 3307 with the binlog on plays the MySQL host; a third one on 3308 is the restore target.

```bash
TANIO_ROOT=$PWD/var/rehearsal deploy/bin/tanio deploy backend/dist/tanio-0.3.0-r1.tar.gz --new-databases --drain-minutes 1
```

Results of 2026-12-23 (2 identity, 2 player, 1 ranking, 1 lobby, 2 game nodes; 150 test players of the load test, D119):

| Test | Result |
|---|---|
| first deploy with `--new-databases` | 4 databases, 9 units, 8 instances healthy in 1 min 38 s |
| deploy with a change file, under load | position written, the file applied and noted; 190 lives, 190 results, none missing; 2 min 33 s |
| rollback under load | the old release on the new schema; 315 results, none missing, no ERROR in the logs |
| deploy where the new release's `tanio` takes over | the same, 3 min 28 s |
| deploy with the `tanio` of the installed release, one database user per service | the new `tanio` took over; every service connects as its own user; 100 test players: every target met |
| backup during the load | 1 s for the small test data; the copy of the binlog stays a few KB behind MySQL |
| restore to the second before an accident (a dropped table, all wallets set to 0) | 8 s; all 94 tables equal to the moment before (`CHECKSUM TABLE` and the rows), every table definition equal |
| restore without `--until` | the accident is replayed too, as it should be |
| restore into a MySQL with data | refused |

What the rehearsal found and fixed (D157): deploy stopped without a message when no dump existed; the lobby knows only the game
nodes of `tanio.properties`, not those of `tanio.env`; deploy used the old release's script; an ERROR for every planned
restart of an event receiver; the restore work files in `/tmp`; a new MySQL after a restore broke the binlog copy without a
clear message; the Spring banner in the journal; GC logs overwritten at every start (evidence lost, see below). The review after
it (D157) fixed what the rehearsal without root can't show: backup and restore as root, the rollback order, nginx before
anything else, a deploy that goes on after a lost connection, restore checks, the sudo path, the modes of the MySQL files.

**Open**: once, an idle game node (the old release after the rollback) used 160 % CPU without players and didn't answer its
internal API within 5 s, so the next deploy restarted it without a drain (now deploy tries 3 times before it gives up). Repeated
tries didn't show it again; its GC log was overwritten (fixed now). If it comes again: `tanio threads game <n>` and the GC log.
During restarts on the 4-core dev server the tick p99 of a room rose to 18 ms (target 5 ms), because starting JVMs took the CPU;
the production host has 8 cores and `CPUWeight=400` for the game nodes, which user units don't have.

Not rehearsed here: RHEL 9 itself, root and the user `tanio`, nginx 1.18 reloads, `CPUWeight`. That is §10.2.

### 10.2 RHEL 9 in Docker (2026-12-25, D194)

`env/rhel9-rehearsal.sh` (`build-and-offline.md` §6): an app host on RHEL 9.9 (UBI 9 with systemd) as root with the user
`tanio`, a MySQL 8.0.28 host with the settings of §3 and an empty MySQL to restore into. `env/rhel9/app-host-install.sh` does §3
on the app host: 2 identity, 2 player, 2 ranking, 1 lobby, 2 game nodes, `TANIO_DRAIN_MINUTES=1`, small heaps. The load test ran
on the app host with the WebSocket through nginx and TLS.

| Test | Result |
|---|---|
| first install of 0.9.0 with `--new-databases` | 4 databases, 9 units, all 9 instances healthy in 1 min 45 s; nginx started by the deploy |
| release 1.0.0: a change file and new nginx files | the position noted, the file applied, nginx reloaded, the nodes drained, the new `tanio` took over: 1 min 36 s |
| rollback to 0.9.0, then release 1.0.1 (new units), then `tanio restart`, each under load (120 players) | 4 min each; 524 lives, 524 results. The only player errors: `SERVER_STOP` at the end of each drain and 6 refused `/play` while the one lobby restarted |
| 150 players, 4 min | every target met but the delay: one pause of a room, which the test then counted as a delay (fixed, D194); without nginx the same |
| a real pause: game node 1 stopped for 0.5 s (SIGSTOP) | the old test program 402 ms delay p99 for the rest of the run, the new one 4 ms; the pause shows in the gap (max 522 ms) |
| `CPUWeight` | 400 in the cgroup of each node and of nginx, but the nodes sat in their own slice of weight 100: fixed (D194) |
| backup as root from `/root` | 308 KB in 1 s; the binlog copy level with MySQL |
| an accident (all wallets 0, `life_result` dropped), restore of a dump 38 min older with `--until` | 17 s; all 94 tables equal to the second before (checksum and rows), every definition equal, the index of the change file replayed |
| the app host moved to the restored MySQL (§8, step 6) | users first, `tanio.db.host` and the two cnf files, the old binlog copy moved aside, a new dump: all healthy; 60 players, every target met. That MySQL had the image's defaults (the services set READ COMMITTED themselves); after the review the restore target gets the settings of §3, and a replayed `GRANT` works |
| restore into a MySQL with data | refused |
| reboot of the app host | nginx, every instance, the binlog copy and the backup timer start by themselves; the nodes end their lives with `DRAIN` |
| nginx error log after the TLS runs | no `crit` lines (OpenSSL 3 with nginx 1.18) |

What it found and fixed (D194): the CPU weight of the nodes; the first deploy tried to drain nodes that didn't run yet; `tanio
backup` as root from a folder `tanio` can't read; the restore user needs `WITH GRANT OPTION`; step 8 of §3 (`enable`, not
`--now`), the nginx build flag and the tools of step 2; the load test counted a pause of a room as a lasting delay.

**Open**: twice, a game node's JVM crashed (SIGSEGV in a room worker, JDK 8u292 on aarch64), 3 and 24 minutes after its start,
with 50 to 120 players. The bad addresses are heap addresses × 8, with the heap in 32-bit compressed-oops mode: a fault of the
JVM, not of Java code. systemd started it again in 6 s, the players were back within 10 s; the lives on it lost their results,
as for any crash. It never happened in the native dev runs. Production is assumed x86_64; on an aarch64 host use a newer 8u
build. The two reports are in `var/rhel9/crashes/` of the dev server. During the
restarts on the 4 shared cores the tick p99 of a room rose to 12–31 ms for a few windows (once 163 ms, when a whole node moved).

Not testable in a container: SELinux and firewalld (§3 step 8). They are checked once on the production host (§11).

### 10.3 The monthly restore tests (§8)

| Monthly restore test | Dump size | Time | Who |
|---|---|---|---|
| 2026-12-23 (rehearsal) | 66 KB | 8 s | assistant |
| 2026-12-25 (RHEL 9 rehearsal; plus 38 min of binlog) | 22 KB | 17 s | assistant |

## 11. Launch checklist (step 6c, D192)

The owner's steps from an empty production host to the first players, in this order. Each row points to where it is explained.

| # | Step | Where |
|---|---|---|
| 1 | The facts only the owner has: `uname -m` and `nginx -V` of the production host; the country of most players, its time zone in `tanio.game-day.zone` of every service (never changed after the first game day) and the currencies; the real payment API (until it is built: `tanio.payment.gateway=none`) | `open-questions.md` §2, `liveops.md` §1 |
| 2 | The RHEL 9 rehearsal is done on the dev server (D194). On the production host before it opens: `getenforce`, nginx reaches the services (`httpd_can_network_connect`), firewalld lets only 80 and 443 in | §3 step 8, §10.2 |
| 3 | The first installation: the MySQL host, the app host, nginx from `nginx/nginx.conf.example` (the certificate, the server name) with the admin IPs in `upstreams-prod.conf`, `tanio deploy … --new-databases`. A new database is made from `schema.sql` and `seed.sql`, so no change file is needed; change files are only for databases made before the release that brought them (`tanio deploy` applies them in the order of `order.txt`, §4). A lobby database from before step 4f also needs `POST /admin/lobby/guilds/send-cards` once (D173) | §3, §4 |
| 4 | The first admin: register the account with the client (or `POST /api/v1/auth/register`), then `role = 'ADMIN'` by SQL; log in again | `administration.md` §3 |
| 5 | A backup and a restore into a scratch database, once: `sudo tanio backup`, then `tanio restore` as in §8 to a test name. The copy of the backups to another host, pulled from there by another user | §7, §8 |
| 6 | The load test on the production host, before players come (the targets of D119 and Phase 3) | `load-test.md`, D135 |
| 7 | The settings, on the admin page (Switches) or with `PUT /admin/<service>/settings/{name}`: `season.first-day` in ranking and the lobby (the same Monday, before the first match); `client.min-version`; the modes the client has (`mode.FFA.enabled` 1, the others 0 until the client shows them); `bots.enabled`, `bots.fill-to`; `guild-war.open-hours`; `contest.enabled` 0 until there are real guilds and tuned guild wars (D180); `contest.room-reserve-minutes` 10; `payment.enabled` 0 until the real payment API runs (with `tanio.payment.gateway=none` every gem order fails). Every other setting keeps its start value from `seed.sql`; the list with the meanings: `database-schema.md` §2 | `administration.md` §4, §5, §7, `database-schema.md` §2 |
| 8 | The content: shop offers, quests, daily login rules, campaigns, the catalog of phrases, emotes and commands, a welcome news post | `administration.md` §4.3, `liveops.md` |
| 9 | Open: `maintenance` 0 in identity, then `sudo tanio status` (every line `healthy`) and the logs for an hour | §6, §9 |
| 10 | Every day after that: §6. A release: ranking and player-service before the lobby; not during a tournament | §4 |
