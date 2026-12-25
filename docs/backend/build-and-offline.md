# Dev Environment, Offline Build and Release

Status: **IMPLEMENTED, v1.1** (2026-12-25, R43): the toolchain, dev MySQL, offline repository and the build (2026-12-15), the
release file and the deployment scripts (step 3f, §5), the RHEL 9 rehearsal in Docker (D194, §6). This file describes the
**dev server**. Working on Windows with Eclipse: `windows-eclipse.md`.

## 1. Workspace layout

```
tanio-simulation/
  backend/                 Maven projects (services.md §3). local/ and dist/ in it are not in git
  client/                  the C# library for the Unity client (csharp-client.md §2); client/dist/ is not in git
  docs/                    design docs + decompiled client
  env/
    env.sh                 source it: JAVA_HOME, MAVEN_HOME, PATH, MAVEN_ARGS (offline)
    mysql-dev.sh           init | start | stop | status | root | cli   (dev MySQL)
    nginx-dev.sh           start | stop | reload | test | status        (dev nginx)
    nginx/                 dev nginx template + dev upstreams
    db.sh                  setup | reset | apply | check | sql   (dev databases, database.md §3)
    build-all.sh           offline build of all backend projects → backend/dist
    m2-fill.sh             ONLINE: refill .m2repo, then verify the offline build with both Maven versions
    windows-pack.sh        package for a Windows PC without internet → var/windows
    release.sh             <version> [--no-build]: the release file → backend/dist (§5)
    tanio.sh               deploy/bin/tanio on the dev server: status, drain, kick, bots (operations.md)
    loadtest.sh            start | run | stop   (the load test, load-test.md §2)
    client.sh              gen | test | live | pack   (the C# client, csharp-client.md)
    rhel9-rehearsal.sh     up | install | new-target | shell | down | save   (§6), with its files in rhel9/
    maven/settings.xml           offline settings (used by every build)
    maven/settings-online.xml    used only by m2-fill.sh
    maven/warmup/pom.xml         inventory of every third-party library/plugin
  deploy/                  what a release takes to the app host: bin/tanio, lib/, systemd/, admin/ (the web page) (operations.md)
  deploy/nginx/            routing + common nginx config shared by dev and production, prod upstreams
  tools/       (not in git)  jdk8u292/  apache-maven-3.9.9/  apache-maven-3.6.3/  mysql-8.0.28/  nginx-1.18.0/
                             _downloads/ (verified originals)
                             dotnet/ and nuget/ (the .NET SDK for env/client.sh)  docker/ (the saved images of §6)
  .m2repo/     (not in git)  offline Maven repository (~190 MB)
  var/         (not in git)  mysql data, nginx logs/temp/self-signed cert, passwords
```

`tools/`, `.m2repo/` and `var/` are excluded from git but are part of the project directory. Copy the
whole directory to move the dev environment, and include it in backups.

## 2. Toolchain (installed, verified)

| Tool | Version | Source | Verification |
|---|---|---|---|
| JDK | 1.8.0_292-b10 (AdoptOpenJDK HotSpot, **aarch64** for this dev server) | github.com/AdoptOpenJDK/openjdk8-binaries | SHA-256 from the publisher ✔ |
| Maven | 3.9.9, and 3.6.3 (the version inside Eclipse 2020-06, only used by `m2-fill.sh` to check) | archive.apache.org | SHA-512 from Apache ✔ |
| MySQL | 8.0.28 (Ubuntu 22.04 arm64 build `8.0.28-0ubuntu4`) + 3 libraries from 22.04 (icu70, libevent-pthreads, protobuf-lite23) | ports.ubuntu.com (jammy) | SHA-256 against the Ubuntu package index ✔ |

| nginx | 1.18.0 (Ubuntu 20.04 arm64 build `1.18.0-0ubuntu1.7`, the latest security update) + libssl1.1 / libpcre3 from 20.04, in `tools/nginx-1.18.0/lib` | ports.ubuntu.com (focal-updates) | SHA-256 against the Ubuntu package index ✔. The upstream nginx-1.18.0 source tarball is also kept (GPG signature by the nginx maintainer ✔), and supplies `mime.types` |

nginx: building 1.18 from source needs a C compiler, which isn't installed on this server (a system-wide
install of `build-essential` wasn't allowed). So the Ubuntu build of the same version is used, like
MySQL. Ubuntu builds `stream` as a separate optional module package, which is **not** installed, so
this nginx has no `stream` support, the same as production.

Oracle doesn't publish a generic arm64 tarball of 8.0.28, so the Ubuntu build of the same version is
used on this dev server. Production (RHEL 9) keeps its own MySQL 8.0.28. Server behaviour and SQL are
the same.

Daily use:

```bash
. env/env.sh                 # java 1.8.0_292, mvn 3.9.9, offline by default
env/mysql-dev.sh start       # 127.0.0.1:3306, utf8mb4, UTC
env/nginx-dev.sh start       # :8080 http, :8443 https (self-signed)
env/db.sh setup              # once, and after new code: dev database user, backend/local, login keys. Keeps what exists
env/db.sh reset all          # create the four databases again from the SQL files
env/build-all.sh             # offline build of everything → backend/dist/*.jar
(cd backend/player-service && java -Xmx256m -Duser.timezone=UTC -jar ../dist/player-service.jar)
```

Every service reads the settings of this computer from the folder `TANIO_CONFIG_DIR`. The default is `../local`, so it's started
in its own project folder, as Eclipse does.

## 3. Dev MySQL

- User-local mysqld (no root/system install), data in `var/mysql/data`, bound to `127.0.0.1:3306`.
- Settings close to production: `utf8mb4_0900_ai_ci`, `time_zone=+00:00`, `max_connections=300`,
  slow log at 200 ms, binlog on (kept 3 days, to practise a restore to a point in time; production: 14 days).
- The four schemas `tanio_identity`, `tanio_player`, `tanio_ranking` and `tanio_social` are created by `env/db.sh reset all`.
  All services use one dev user, `tanio_dev`; its password is in `backend/local/tanio.properties`. In production each service
  has its own user (`database.md` §4). The root password is in `var/mysql/root.password`.
- The automatic tests make their own databases `tanio_test_…` at every run (`code-guide.md` §10).
- The server isn't started at boot. Run `env/mysql-dev.sh start` after a reboot.

## 3b. Dev nginx

- `env/nginx-dev.sh start|stop|reload|test|status`. The config is generated from
  `env/nginx/nginx-dev.conf.tmpl` into `var/nginx/nginx.conf`; edit the template, not the output.
- Shared with production: `deploy/nginx/tanio-common.conf` (rate limits, proxy headers, JSON access
  log) and `deploy/nginx/tanio-routes.conf` (path → service routing, WebSocket upgrade, blocking
  `/internal` and `/actuator`). Only the upstream lists and the listen/TLS/paths differ:
  `env/nginx/upstreams-dev.conf` vs `deploy/nginx/upstreams-prod.conf`.
- Ports: 8080 / 8443 on dev (non-root); 80 / 443 in production.
- Verified: `/internal/**` and `/actuator/**` → 404; each `/api/v1/**` route reaches the right
  service port; `/ws/lobby` and `/ws/game/{n}` are upgraded; `stream {}` is rejected.
- Not started at boot: run `env/nginx-dev.sh start` after a reboot. We use only standard
  `http` modules, plus `ssl` for https (D51). `tanio deploy` runs `nginx -t` before it reloads nginx; it doesn't read `nginx -V`:
  the owner checks the modules once on the production host (`operations.md` §11). Without the `ssl` module, production runs with
  http only.

## 4. Offline Maven (D8)

- Every build runs with `-o`, `env/maven/settings.xml` and `-Dmaven.repo.local=.m2repo` (set through
  `MAVEN_ARGS` in `env.sh`). Nothing is downloaded during a normal build.
- **Proven**: the warm-up project (all planned libraries; compile + tests + Spring Boot fat jar) builds
  inside a network namespace with **no network**.
- Adding a library: add it to `env/maven/warmup/pom.xml` (and its version to `backend/pom.xml` if Spring
  Boot doesn't manage it), run `env/m2-fill.sh` once with internet, then use it offline. Then make the Windows package again.
- `m2-fill.sh` runs both Maven versions, because each one downloads a few files that the other doesn't need. Without them,
  Eclipse stops offline with "Cannot access central".
- Another offline machine: `env/windows-pack.sh` (Windows), or copy `tools/apache-maven-3.9.9`, `.m2repo` and `env/` (Linux).
  The machine needs a JDK 1.8.0_292 for its own CPU architecture.

Pinned lines (Java 8): Spring Boot **2.7.18** (Spring 5.3, Security 5.7, Hibernate 5.6, Tomcat 9,
HikariCP 4.0.3, Jackson 2.13, Logback 1.2), Netty **4.1.115.Final**, Connector/J **8.0.33**, Nimbus
JOSE+JWT **9.37.3**, springdoc **1.8.0**, Caffeine **2.9.3**, Lombok (Boot managed), JUnit 5 +
Mockito 4. Caffeine and Mockito are in `.m2repo` but not used by the code yet. No Flyway (D21), no Testcontainers (no Docker in
builds).

The enforcer rules in `backend/pom.xml` fail any build that uses Java ≠ 1.8, Maven < 3.6.3, unpinned
plugins, or non-converging dependency versions.

## 5. Release without CI (D9, D10, D145) ✔ step 3f

1. Build: `release build` in Eclipse, then `4 release file`; or `env/release.sh <version>` on the dev server. Both make
   `backend/dist/tanio-<version>.tar.gz`: the five JARs, `bin/tanio`, the systemd units, the nginx files, `db/<service>/` and
   `SHA256SUMS` (`operations.md` §1). The JARs alone: `env/build-all.sh`.
2. Copy the file to the app host, for example with WinSCP, and compare its SHA-256 with the one the build printed.
3. `sudo tanio deploy <file>` (`operations.md` §4): checks every file, applies the change files after noting the binlog position
   (a dump of the last 26 hours must exist), switches `current` and restarts, the receivers of events first: player →
   ranking → identity → game nodes (drained, one at a time) → lobby last. An old receiver could drop a new field of an event and
   still mark it done.
4. Rollback: `sudo tanio rollback` points the symlink back and restarts in the same order. Schema changes must work with both
   versions (add first, remove one release later), so a change file is never undone.

## 6. RHEL 9 rehearsal in Docker (D45, D194) ✔

It rehearses the **real deployment** on the dev server (results: `operations.md` §10.2): RHEL 9 userland, root and the user
`tanio`, the systemd units, nginx 1.18 built from source without `stream`, JDK 8u292, MySQL 8.0.28, the release and `tanio`,
two instances of each service, backup and restore. Docker is **not** used for production (D10), and daily development stays
native, because that's faster. Docker Engine is the Ubuntu package `docker.io`, installed with the owner's OK (R38).

| Container (network `tanio-rh`, 172.31.250.0/24) | What |
|---|---|
| `tanio-rh-app`, .10 | the app host: image `tanio-rhel9-app:1` from `env/rhel9/Dockerfile` (UBI 9 init with systemd; nginx 1.18.0 built with RHEL's paths and `env/rhel9/nginx.service`; JDK 8u292 in `/opt/jdk8u292`; RHEL's `mysql` client). Ports 80 and 443 are `127.0.0.1:18080` and `127.0.0.1:18443` of the dev server |
| `tanio-rh-mysql`, .20 | the MySQL host: `mysql:8.0.28-oracle` with `env/rhel9/mysql.cnf` (`database.md` §9, the binlog, TLS required) |
| `tanio-rh-restore`, .30 | an empty MySQL 8.0.28 to restore into |

| Command | What it does |
|---|---|
| `env/rhel9-rehearsal.sh up` | makes what isn't there yet: the image, the network, the containers, and on a new MySQL the users of `operations.md` §3 (passwords in `var/rhel9/secrets`, never in a command line) |
| `env/rhel9-rehearsal.sh install tanio-0.9.0` | `operations.md` §3 on the app host with that release from `var/rhel9/releases` (`env/rhel9/app-host-install.sh`) |
| `env/rhel9-rehearsal.sh new-target` | a new, empty MySQL to restore into |
| `env/rhel9-rehearsal.sh shell` | a root shell on the app host; there `tanio deploy /root/rehearsal/releases/<file>` and the rest of `operations.md` |
| `env/rhel9-rehearsal.sh down` | removes the containers with their data and the network; the images stay |
| `env/rhel9-rehearsal.sh save` | the three images as files in `tools/docker/` (690 MB); on a dev server without the internet: `gunzip -c <file> \| sudo docker load` |

- Plain `docker run`, no compose: three containers don't need it, and it is one package less.
- **CPU**: production is assumed to be x86_64, this server is arm64, so the JDK is the aarch64 build of 8u292. Scripts, units and
  configuration are the same on both; the JDK, nginx and MySQL are the production server's own. The two JVM crashes of
  the rehearsal were on aarch64 (`operations.md` §10.2).
- **Limits**: SELinux and firewalld can't be tested in containers; they are checked on the production host (`operations.md` §11).
