# Develop on Windows with Eclipse 2020-06

Status: **v1.1** (2026-12-25, D83–D86, R43). For the developer who works on a Windows PC **without internet** and deploys to Red Hat 9.
The same code is built on the dev server with `env/build-all.sh`. Both use the same `pom.xml` files.

## 1. What you need

| What | Version | Comes from |
|---|---|---|
| Eclipse IDE for Enterprise Java | 2020-06 (4.16) | the code, `eclipse_mysql/eclipse/` (7-Zip parts: the `.001` file gives a ZIP; unpack it into `C:\`, then `C:\eclipse\eclipse.exe` exists). Maven 3.6.3 and Git are already inside |
| JDK, 64-bit | 1.8.0_292 | you. It must be a JDK, not a JRE |
| MySQL Server for Windows | 8.0.28 | the code, `eclipse_mysql/mysql/` (the installer, 7-Zip parts) |
| `tanio-windows-pack.zip` | about 1.1 GB | made on the dev server by `env/windows-pack.sh`, in `var/windows/` |
| Git for Windows, 7-Zip | | you |

The ZIP contains all Maven libraries, Lombok and the code; the code contains the installers of Eclipse and MySQL. The same steps
as a to-do list with checks, in the order that works on a new PC: `getting-started.md` §4.

## 2. Once

On a new PC, follow `getting-started.md` §4 instead: Eclipse and MySQL come with the code, so the code comes first there.
The steps below explain the same things in more words.

1. **Unpack the ZIP** and copy its folder `.m2` into your user folder. Afterwards `C:\Users\<you>\.m2\repository` and
   `C:\Users\<you>\.m2\settings.xml` exist. The settings switch Maven to offline, so it never looks for internet.
2. **Lombok**: close Eclipse, double-click `lombok.jar`, choose your Eclipse folder, *Install / Update*. Without this step
   Eclipse shows errors such as "The method getId() is undefined".
3. **Code**: `git clone -b main tanio-code.bundle C:\work\tanio-simulation` (with Git for Windows). Use a short folder, because
   some file names in `docs/mobile-client` are long.
4. **Eclipse → Window → Preferences**:
   - *Java → Installed JREs*: add the JDK 1.8.0_292 and tick it.
   - *General → Workspace → Text file encoding*: **UTF-8**. The start data contains Korean text.
5. **Import**: *File → Import → Maven → Existing Maven Projects*, root directory `C:\work\tanio-simulation\backend`. Ten
   projects appear: `tanio-backend`, `tanio-game`, `tanio-common`, `tanio-test`, `identity-service`, `player-service`,
   `game-server`, `lobby-service`, `ranking-service`, `loadtest`. Finish. (`loadtest` runs only on the dev server,
   `load-test.md`.)
6. **MySQL like production** (D110): add these lines to `C:\ProgramData\MySQL\MySQL Server 8.0\my.ini` under `[mysqld]`, then
   restart the service *MySQL80* (*Services* in Windows):
   ```ini
   transaction-isolation      = READ-COMMITTED
   innodb_lock_wait_timeout   = 5
   innodb_rollback_on_timeout = ON
   innodb_print_all_deadlocks = ON
   ```
7. **Run → Run Configurations → Java Application → `1 setup`**. It creates `backend\local\tanio.properties` and the login keys,
   and then says that MySQL doesn't accept the login. That's normal the first time: open the file, enter your MySQL password,
   save it and run `1 setup` again.
8. Run **`2 db reset all`**. It creates the four databases.

## 3. Every day

| You want to | Do this |
|---|---|
| start everything | *Debug* → `all services`: identity, player, game-server, lobby and ranking. After about 20 seconds they all run |
| start one service | *Debug* → `identity-service` (port 8110), `player-service` (port 8120), `ranking-service` (port 8130), `lobby-service` (port 8140) or `game-server` (port 9101). Breakpoints work |
| look into the game-server | `GET http://localhost:9101/internal/status` with the header `X-Internal-Token` (the value of `tanio.internal-token` in `backend\local\tanio.properties`). On Linux: `env/tanio.sh status`. Players join with `POST /api/v1/play` on the lobby (`http://localhost:8140/swagger-ui.html`, `lobby.md` §4.1); the answer has the ticket for the WebSocket |
| try a request | open `http://localhost:8110/swagger-ui.html`: register, then login. Copy the `accessToken` |
| use the token | open `http://localhost:8120/swagger-ui.html`, click *Authorize*, paste the token, call `GET /api/v1/me` |
| run the tests | right-click a project → *Run As → JUnit Test*. `CodeRulesTest` in `tanio-common` says if a class breaks the structure rules (`code-guide.md` §3). The `…ApiTest` classes need MySQL. They use their own databases `tanio_test_…`, not your dev data |
| try the admin endpoints | register an account, for example `admin_1`. In MySQL: `UPDATE tanio_identity.account SET role = 'ADMIN' WHERE username = 'admin_1'`. Log in again and use the new token in the Swagger page: the sections whose names start with `admin:` |
| try upgrades, gems and the shop | the steps below the table |
| get new code | 1. pull. 2. Select all projects, **Alt+F5** (*Maven → Update Project*), leave *Clean projects* ticked. 3. Run **`1 setup`** again: it only adds new settings. 4. Run **`3 db check all`**. If it shows differences, for example a change file that wasn't applied: `db reset player` or `db reset identity`. On 2026-12-22 also add the four lines of §2, step 6 to `my.ini`. **A new project** (on 2026-12-21: `tanio-test`; on 2026-12-22: `tanio-game`, `game-server`, `lobby-service`, `ranking-service`, `loadtest`) must be imported once: §2, step 5 again, Eclipse offers only the missing ones |

**Try upgrades and gems** (Swagger page of `player-service`):

1. Login as the player once and call `GET /api/v1/me`. The answer has your `accountId`.
2. Authorize with the token of the admin (row "try the admin endpoints") and give gems: `POST /api/v1/admin/player/players/{id}/gems`
   with `{"currency": "BLUE", "amount": 9000, "reason": "test"}`. `Idempotency-Key` is any new text with 8 or more letters or digits.
3. Give exp, for level 12: `POST /api/v1/admin/player/players/{id}/items` with `{"itemId": 139, "quantity": 1, "reason": "test"}`
   (the large exp box). Don't lower a level in MySQL by hand: the gift of a level can be booked only once, so the next level-up of this
   player would fail.
4. Authorize with the token of the player again: `GET /api/v1/me/features` shows the prices. Upgrade with
   `POST /api/v1/me/features/0/upgrade` and `{"currency": "BLUE", "expectedPrice": 100}`.
5. Send exactly the same again: the same answer, nothing is paid twice. With a new key the price is 200 now.

**Try the shop**, as the player:

1. `GET /api/v1/shop/catalog`: all items and offers. `POST /api/v1/shop/purchase` with `{"offerId": …, "currency": "BLUE",
   "expectedPrice": …}`, numbers from the catalog. For example the cannon shape `SHAPE_BLUE` for 300, and mines for 20.
2. `GET /api/v1/me/inventory` shows both. Wear them: `PUT /api/v1/me/loadout` with
   `{"cannonShapeId": 2, "slots": [141, null, null, null]}`.
3. `GET /api/v1/me/tank-classes`: one free choice. `POST /api/v1/me/tank-classes/Hunter/unlock` uses it.
4. As the admin: `GET /api/v1/admin/player/offers`, then `PUT …/offers/{id}` with another price. The old price is refused from now on.

**Try the start of the game and the name**:

1. `GET http://localhost:8110/api/v1/config` in the browser, without a login.
2. As the admin in identity: `PUT /api/v1/admin/identity/settings/maintenance` with `{"value": 1, "reason": "test"}`. A player's login
   now gets `MAINTENANCE`, the admin's login works. Switch it back with `0`.
3. As the player in player-service: `PUT /api/v1/me/nickname` with `{"nickname": "TankHero"}`, then `PUT /api/v1/me/birthday` with
   `{"month": 7, "day": 21}`. `GET /api/v1/me` shows both. Another player sees you with `GET /api/v1/players/{id}`.
4. As the player in identity: `GET /api/v1/auth/sessions` and `GET /api/v1/auth/login-history`.

**Try buying gems** with the test payment (it pays every order at once; it only works because `1 setup` wrote
`tanio.environment=dev` into your local file):

1. As the player: `GET /api/v1/payments/products`, then `POST /api/v1/payments/orders` with `{"productId": 1}`. The answer has the
   order id and `paymentUrl` `stub:order/<id>`: there's no real payment page.
2. `POST /api/v1/payments/orders/{id}/confirm`: status `PAID`, 1,200 blue gems more. Call it again: nothing changes.
3. Make one more order and don't confirm it. Within 3 min the job `payment-verify` pays it (`GET /api/v1/admin/player/status`).
4. As the admin: `GET /api/v1/admin/player/payments/orders/{id}` shows the order and the message of the test payment.

nginx isn't needed on Windows. A change in `tanio-common` or `tanio-game` is visible in all services at once, without a build.

**New code without internet**: run `env/windows-pack.sh code` on the dev server, copy the new `tanio-code.bundle` over the old
one, then `git pull`. If your PC can reach the dev server over SSH, you can also use it directly as a Git remote.

After a pull that adds a project (for example `tanio-game` in step 2a): *File → Import → Maven → Existing Maven Projects* again and
tick only the new one, then *Project → Clean… → Clean all projects*. The clean removes files of the build that were deleted in the
code; an old `gamedata/classes.json` in `tanio-common` would otherwise stop player-service with "Cannot map `null` into type `int`".

## 4. Change a table

1. Edit `backend/<service>/db/schema.sql` (and `seed.sql` for start data).
2. Run `db reset player`, `db reset identity`, `db reset ranking` or `db reset lobby`. This **deletes the data** of that dev
   database.
3. Change the Java entity, start the service. If something doesn't fit, it stops and says what:
   `Schema-validation: missing column [vip_level] in table [player]`.

**`3 db check all`** shows every difference between your databases and the `schema.sql` files, also what the start doesn't notice: a
missing index, a wrong length, a forgotten change file. How to use it for production: `database.md` §3.2.

An error in the SQL file is shown with its line: `player-service/db/schema.sql, line 28: You have an error …`.

## 5. Release and deployment to Red Hat 9

1. Run **`release build`**. It builds and tests everything. The fat JARs land in `backend\dist\`.
   Stop your running services first, because the build deletes the classes that they use.
2. Run **`4 release file`** and type the version, for example `1.0.3` (a new build always gets a new version). The *Console*
   shows the file `backend\dist\tanio-1.0.3.tar.gz` and its SHA-256.
3. Copy the file to the server, for example with WinSCP. On the server: `sha256sum tanio-1.0.3.tar.gz` must show the same SHA-256.
4. `sudo tanio deploy tanio-1.0.3.tar.gz`. It applies the change files, switches and restarts everything in the right order.
   `sudo tanio status` afterwards: every line `healthy`. Back: `sudo tanio rollback`.

The first installation on Red Hat 9 (users, folders, settings, MySQL users, nginx) and everything else on the server:
`docs/backend/operations.md`. The same JAR runs on Windows and Linux. Never copy the keys of your PC to production: create new
ones there.

## 6. If something goes wrong

| Message | Reason and solution |
|---|---|
| `The method getX() is undefined` | Lombok isn't installed in this Eclipse (§2, step 2) |
| `No compiler is provided in this environment` | Eclipse uses a JRE. Add the JDK in *Installed JREs* |
| `Cannot access central … in offline mode` | a library is missing. Is `.m2\repository` in the right folder? Was a new library added? Then make the ZIP again |
| `Could not find or load main class io.tanio.common.dev.DevTool` | Eclipse hasn't compiled the projects: *Project → Build Automatically* must be ticked, and the *Problems* view must have no red errors. Build at once with *Run As → Maven build…* on `tanio-backend`, goals `test-compile`, *Offline* (`getting-started.md` §12) |
| `Missing artifact io.tanio:tanio-game:jar:1.0.0-SNAPSHOT` (or another `io.tanio` project) | that project isn't imported: §2, step 5 again and tick the projects that aren't greyed out; then Alt+F5 on all projects. Never *Maven install* |
| `Config data resource … tanio.properties … does not exist` | run `1 setup` |
| `tanio.internal-token is missing` | run `1 setup` again. It adds the new setting and keeps the others |
| `Receiver player doesn't take events` | `player-service` isn't running. No problem: the events wait, and are sent when it's back |
| `Access denied for user` | wrong password in `backend\local\tanio.properties`. Write a backslash in the password twice: `\\` |
| `Unknown database` or `Schema-validation: missing table` | run `2 db reset all` |
| `Port 8110 was already in use` | the service is still running. Stop it in the *Console* or *Debug* view |
| `… isn't saved as UTF-8` | in Eclipse: right-click the file → *Properties → Text file encoding* → UTF-8 |

## 7. What is tested

| Tested on the dev server | Not tested yet |
|---|---|
| offline build with only the content of the ZIP and Maven 3.6.3, the version inside Eclipse 2020-06 | Eclipse itself on Windows: import, Lombok, run configurations |
| `1 setup`, `db reset`, `db check`, all five services, register → login → profile | MySQL 8.0.28 for Windows |
| the fat JARs on Linux; the release on RHEL 9 in Docker (`operations.md` §10.2, D194) | a real Red Hat 9 host: SELinux and firewalld (`operations.md` §11) |
