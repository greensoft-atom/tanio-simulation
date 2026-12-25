# The C# client library (Phase 7)

Status: **DESIGN v1.0** (2026-12-25, R39–R42, D195). The library that a Unity client uses to talk to the servers: every REST call, the
lobby socket and the game socket. The contracts it follows are `http-api.md`, `lobby.md` and `game-protocol.md`; this page says
how the library is built and used. Steps and their state: §9.

## 1. Target and rules

| Item | Choice | Why |
|---|---|---|
| Unity | **2019.4**, scripting runtime .NET 4.x, Mono or IL2CPP, Android and iOS (R40) | the owner's choice |
| Library | **.NET Standard 2.0, C# 7.3** | Unity 2019 supports both in its two API levels (.NET 4.x and .NET Standard 2.0), so nothing in the library can use an API that Unity lacks. The compiler checks it: the project targets exactly that |
| Packages | **none**: only the .NET Standard library and, in `client/unity/`, Unity's own API | nothing to install in Unity, nothing to update, nothing that breaks offline |
| JSON | **our own small reader and writer**, and **generated code** that reads and writes each type field by field | no reflection: IL2CPP strips unused code and has no JIT, which breaks reflection-based JSON (Newtonsoft needs an AOT build and `link.xml`); `JsonUtility` can't read maps, nulls or free JSON. Generated code is fast and has no hidden rules |
| Sockets | **our own small wrapper of `System.Net.WebSockets.ClientWebSocket`** behind the interface `IWebSocket` (R41) | built into Unity 2019 on Android and iOS. The Unity library NativeWebSocket (2.0.8) uses the same class on phones; what it adds is WebGL, which this game doesn't build. Our wrapper gives what the protocols need and NativeWebSocket doesn't: a connect timeout, the close reason, the error of a failed send, a bounded queue, and tests on the dev server against the real servers. If WebGL is ever wanted, NativeWebSocket fits behind `IWebSocket` with a small adapter (D195) |
| HTTP | `IHttpTransport`: **`UnityWebRequest` in the game** (R42), `HttpClient` in the tests | `UnityWebRequest` is Unity's own HTTP API and uses the phone's own network stack (its certificates and proxies, IPv6-only networks on iOS); it also keeps `System.Net.Http` out of the IL2CPP build. It works only on the main thread, so the transport moves each call there itself: the library may call it from any thread (after an `await`, a refresh or a retry). The dev server has no Unity: there the same client runs with `HttpClient` |
| Threads | the sockets run on background tasks; **game code and Unity are only called on the main thread** | Unity objects (`PlayerPrefs`, `UnityWebRequest`) may only be touched there. The library keeps the main thread's `SynchronizationContext` when it is made (so make it on the main thread, in `Awake` or `Start`: made elsewhere it has none, and `PlayerPrefs` would be called from other threads) and calls the token store and its events there. Socket messages wait in a queue until the game calls `Poll()` in `Update`; REST calls are `async` and continue on the main thread after `await` |
| Names | C# names (`PascalCase`) for the JSON names of the server (`camelCase`), the messages with the names of `game-protocol.md` | the client team can search the server docs for any name |

## 2. Layout (`client/` in the repository)

| Folder | What |
|---|---|
| `client/Tanio.Client/` | the library. `Json/` the reader, writer and `JsonValue` (free JSON); `Net/` the transports; `Api/` the REST client and `Api/Generated/` one file per service; `Lobby/` the lobby socket; `Game/` the game protocol, its connection and the step clock |
| `client/Tanio.Client.Tests/` | a console program that runs every test (no test framework, so no packages): the protocol vectors, JSON, the generated types, the REST client and both sockets against fakes, and with `--live <url>` against the running dev servers |
| `client/api/` | the OpenAPI files of the four services (player-facing part), the input of the generator. Written by a test of each service (§4.2) |
| `client/tools/gen_api.py` | the generator: `client/api/*.json` → `Api/Generated/*.cs`. Python 3 without packages |
| `client/NuGet.Config` | no package sources: the build uses only the two packages of .NET Standard in `tools/nuget`, so it works offline |
| `client/unity/` | the few Unity files: the `UnityWebRequest` transport, a token store, an example `MonoBehaviour` (§7) |

`env/client.sh` builds and tests on the dev server (`tools/dotnet`, the .NET SDK in the tools folder, like the JDK). Unity needs no
SDK: it compiles the `.cs` files itself.

## 3. JSON

- `JsonReader`: a pull reader over a string (`BeginObject`, `NextProperty`, `BeginArray`, `NextItem`, `ReadString`, `ReadLong`,
  `ReadDouble`, `ReadBool`, `ReadNull`, `Skip`). Numbers as `long` where the schema says integer, so ids and gems above 2³¹ work.
  A field it doesn't know is skipped, so the server can add fields without breaking older clients (as in `game-protocol.md` §3.6).
- `JsonWriter`: writes compact JSON, strings escaped by RFC 8259; doubles with the invariant culture (a Korean or German phone
  never writes `1,5`).
- `JsonValue`: a small tree for the fields that are free JSON (`JsonNode` in Java: item names and attributes, quest rewards).
- Times are `DateTime` in UTC, read and written as ISO-8601 with `Z` (a fraction of up to 9 digits is read: Java writes
  nanoseconds, .NET keeps 7); a date without a time (a birthday) is a `string`.
- A field of free JSON is never C# `null`: it is `JsonValue.Null` when it is missing or null, so `item.Name["en"]` can't throw.
- **Null**: a field that can be null is a nullable C# type (`long?`, `DateTime?`, or a class). Which ones can: the Java type says
  it (a primitive can't be null; `Long`, `Instant` or an enum can, unless `@NotNull` says otherwise), and the services write it
  into their OpenAPI (`nullable`, §4.2). So some ids that are always there but are `Long` in Java are `long?` in C#; making such
  a Java field a `long` fixes the C# type at the next generation.
- Enums: one C# `enum` per Java enum, with the Java name (`Currency`, `GuildRole`, …; a nested one with its outer class:
  `Order.Status` → `OrderStatus`) and the Java constants (`BLUE`, `TEAMS_2`), so the server docs can be searched for them; and
  `Unknown = 0`: a value that a newer server sends and this client doesn't know reads as `Unknown`, and the text stays in the
  object (`CurrencyRaw`), so nothing is lost.

## 4. REST

### 4.1 The client

```csharp
// GameDataVersion: the version of the game data built into this app, not the server's (game-protocol.md §3.6)
var api = new TanioApi(new TanioOptions { BaseUrl = "https://game.example.com", ClientVersion = "1.0.3", GameDataVersion = 7 },
                       new UnityWebRequestTransport(), tokenStore);
ClientConfig config = await api.Config.ConfigAsync();        // first: minClientVersion, maintenance; "update needed" if
                                                             // config.GameDataVersion > the app's
LoginTokens t = await api.Auth.LoginAsync(new LoginRequest { Username = name, Password = password, ClientVersion = "1.0.3" });
MyProfile me = await api.Me.MeAsync();                       // creates the player at the first call (http-api.md)
PlayAnswer ticket = await api.Play.PlayAsync(new PlayRequest { Mode = "FFA", GameDataVersion = api.Options.GameDataVersion });
```

The calls are grouped by the Java controller and named by its method (`api.Quest.ClaimAsync(id, key)` is `QuestController.claim`),
the same in Swagger. The base URL is nginx: the game doesn't need to know which service answers.

| Rule (`http-api.md`) | How the library does it |
|---|---|
| `Authorization: Bearer` | on every call that the OpenAPI doesn't mark public (`security: []`: register, login, refresh, config, news) |
| Tokens | every answer of the type `LoginTokens` (login, refresh) goes to `ITokenStore` at once, with the time it ends; logout and `AUTH_REFRESH_INVALID` clear it. Each change posts one write of the tokens *of that moment* to the main thread, so the store ends with the last tokens whatever the order of the posts. The Unity store must call `PlayerPrefs.Save()` at once: a token works only once, and an app killed after a refresh would start with the old one |
| Refresh (rules 1–5 of "refresh token") | **one** refresh at a time: calls that get 401 `AUTH_REQUIRED` together wait for the same refresh and are sent again once. A call made less than 2 minutes before the token ends refreshes first. No answer, or an answer of nginx and not of the service (502, 504: the service may have rotated the token already): the same refresh token again, twice, within 60 s. A refresh belongs to the tokens it started from: a call after a new login doesn't wait for the old session's refresh, and after a logout the waiting calls throw `AUTH_REQUIRED` and nothing is saved. `AUTH_REFRESH_INVALID`: the event `LoggedOut`, the game shows the login. `CLIENT_TOO_OLD` or `MAINTENANCE`: the call that waited throws that code, the event `UpdateNeeded` or `Maintenance` comes, and the tokens stay (the server keeps the old one too). Anything else (no network, 5xx, an answer that isn't JSON): the call throws, the player stays logged in |
| Errors | every answer that isn't 2xx throws `TanioApiException` with `HttpStatus`, `Code` (`ErrorCodes.SHOP_INSUFFICIENT_FUNDS`, …), `Message`, `RequestId`, `Details` (`JsonValue`, for example the `accountIds` of the lobby's `PARTY_NOT_READY`). An answer that isn't our JSON (nginx's own pages for 404, 413, 429, 502, 504) gets `Code = "HTTP_<status>"` (`ErrorCodes.Http(502)`); an answer of 2xx that isn't the JSON expected, `ErrorCodes.BAD_ANSWER`. No network or no answer in time: `TanioNetworkException`. The game switches on `Code` |
| `Idempotency-Key` | a parameter of the 7 calls that declare it. The game makes it with `IdempotencyKey.New()` **when the button is pressed** and passes the same key again when it retries after a lost answer (the library can't know which call is a retry) |
| `ETag` | every GET answer with an `ETag` is kept with its URL; the next GET of that URL sends `If-None-Match`, and a 304 returns the answer kept when it was sent. So the game simply calls the catalog, the rules or the news again |
| Logout, deleting the account | logout forgets the tokens, also when the server says that the session is gone. Deleting the account forgets them only when the server deleted it: any refusal (a wrong password, a session ended elsewhere) is thrown, so the player never thinks that an account is gone when it isn't |
| Times out | 15 s per request; a call that needs a refresh first can take up to that refresh (three tries) plus its own request. A `CancellationToken` on every method: a cancelled call stops waiting at once, also for a refresh, which goes on (its tokens must be kept, rule 1) |

Never wait with `.Result` or `.Wait()` on the main thread: the HTTP transport needs that thread, so the game would hang.

### 4.2 Generated from the services

1. Each service writes its OpenAPI (springdoc) into `client/api/<service>.json`: only the paths under `/api/v1/` without `/admin/`
   (and without the payment callback, which the payment provider calls), only the schemas these use, the keys sorted, so that a
   diff shows exactly what changed. The test `OpenApiTest` of each service fails while the file differs from the code, like
   `ProtocolVectorsTest` (`game-protocol.md` §12); `-Dtanio.openapi.write=true` writes it again.
2. tanio-common makes the OpenAPI fit for that (`TanioWeb`, D195), and the Swagger page shows the same:
   - the operation id is `<Controller>.<method>`, unique and the same at every start;
   - a schema's name has the outer class of a nested class in front (`TreasuryInfo.Entry` → `TreasuryInfoEntry`, but
     `GuildBoards.GuildBoard` → `GuildBoard`), and two classes with one name stop the OpenAPI: swagger's simple names had let
     `GuildBoards.Entry` and `TreasuryInfo.Entry`, and the two `MyGuild` and `Invite` classes, share one schema each;
   - `nullable: true` on every property whose Java type isn't a primitive; `x-tanio-enum` with the name of the Java enum;
   - `limit` and `cursor` on every call with a `PageQuery` (springdoc didn't show them);
   - `security: []` on the public paths of the service; `JsonNode` is "any JSON value".

   These beans exist only where the OpenAPI is made (`springdoc.api-docs.enabled`: dev and the tests), never in production.
3. `gen_api.py` makes per service one file with one class per group (controller) and one `async` method per call (the path's
   parts, the body, the `Idempotency-Key`, then the query as optional parameters), one C# class per schema with its `Read` and
   `Write`, and `Enums.cs`. `ErrorCodes.cs` has every code that the Java code throws (found by a few exact patterns such as
   `refused("CODE"`) and every code in the tables of `http-api.md` and `lobby.md`. `env/client.sh test` fails while the
   generated files differ from what `client/api/` makes. It stops at anything it doesn't know instead of guessing: `allOf` and
   the like, a body that isn't JSON, answers other than 200, 201 and 204, a query of another type than text, number or bool, a
   name that isn't a C# name or that the generated code uses itself. A list item or a map value that may be null is nullable
   in C# too (`List<long?>`): an empty slot of a loadout is null, and a 0 would be the item 0 and refused.

So a change of a player-facing Java DTO shows up in its service's OpenAPI test, in `client/api/`, and in the C# files that must be
generated again: the REST part never drifts quietly. The lobby messages and the error codes aren't in the OpenAPI: they are
written by hand from `lobby.md` and `http-api.md`, and the live tests check them against the running servers.

## 5. Lobby socket

```csharp
var lobby = new LobbyConnection(api);              // the URL, the token and the game data version come from api
lobby.Start();                                     // connects, and reconnects by the rules below until Stop()
void Update() { lobby.Poll(OnLobbyMessage); }      // hello, pushes, answers and state changes, in the order they came
await lobby.SendAsync(new ChatQuick { To = "party", PhraseId = 12 });   // ends with "ok"; "error" throws with its code
```

- The envelope `{t, rid, d}` of `lobby.md` §3. A message with a `rid` returns a `Task` that ends with `ok` (its `d`) or throws
  `TanioApiException` with the code and data of `error`, or `TanioNetworkException` after 10 s without an answer.
- **One queue, in order.** Pushes, answers, `hello` (after every connect) and the state changes (`Connected`, `Reconnecting`,
  `Stopped` with its reason) wait in one queue, and `Poll` hands them out in the order they came: an answer's `Task` ends inside
  `Poll` too. So the game sees `match.found` before the `ok` of `party.play` that came after it (`lobby.md` §10).
- Every push is a typed class (`Presence`, `FriendRequest`, `PartyInvited`, `PartyState`, `MatchFound`, `SquadState`, `Notify` with
  its kinds, …). A push type this client doesn't know arrives as `UnknownLobbyMessage` with its JSON.
- **Before each connect** the token is refreshed if it ends within 2 minutes (after a long time in the background it has).
  The handshake refuses with HTTP 401 or 403 before the upgrade, and `ClientWebSocket` of .NET Standard 2.0 shows the status only
  in the text of its error: a failed handshake that names 401 or 403 refreshes once and tries again; a banned or deleted
  account's refresh answers `AUTH_REFRESH_INVALID` → `LoggedOut`, and the lobby stops.
- After a refresh the lobby sends `auth` with the new token (`lobby.md` §2 step 6), also when the refresh came during the connect
  (then right after `hello`).
- Close codes (`lobby.md` §2): 4401 refresh (not if `api` has a newer token already), then reconnect; 4403 `LoggedOut`, stop;
  4409 stop (another phone took over); 4410 after a minute; the others after 2–5 s, then longer (at most 60 s).
- Each connection has a number; whatever an old connection still reports after a reconnect is dropped, so a late 4409 of an
  abandoned socket can't stop the new one.
- **A dead connection is found**: `ping` every 15 s, and nothing heard for 20 s after a ping ends the socket and reconnects
  (after a switch between Wi-Fi and LTE a socket can wait for minutes without an error).
- A Close from the server: its status is kept, nothing more is sent, and the client answers with `CloseOutputAsync`
  (`ClientWebSocket` doesn't answer by itself).

## 6. Game socket

```csharp
var game = new GameConnection(api.Options);
await game.ConnectAsync(ticket);                     // wss URL from ticket.WsPath; sends Hello; Welcome comes first
void Update() {
    game.Poll(OnGameMessage);                        // first: Welcome, Tick, SelfMotion (ackSeq), TankUpdate, …
    foreach (var step in clock.Steps(Time.unscaledDeltaTime)) {   // 20 Hz, at most 2 per frame (game-protocol.md §8.2)
        int seq = game.SendInput(moveX, moveZ, aim, buttons);     // the library counts seq and lastTick
        Predict(seq, moveX, moveZ);                               // the game's prediction, reconciled by ackSeq
    }
}
```

- Every message of `game-protocol.md` §4 and §5 is a C# class with its fields in the units of the wire (`pos` in 1/64 u, angles in
  steps); helpers turn them into Unity units (`GameUnits.ToWorld`, `Angles.FromAng16`). The library doesn't simulate: prediction and
  drawing are the game's (§8.2 of the protocol).
- One packet is read into its messages in order (§7); an unknown type is skipped; a broken packet ends the connection with the
  reason `ProtocolError`, as the protocol asks.
- `TankUpdate` deltas: the library keeps the last position sent for each tank and gives the game absolute positions, because a
  delta read wrong would move a tank for the rest of its life. `ViewReset` and `TankLeave` clear that memory. A `TankUpdate`
  for a tank it doesn't know sends `Resync` (at most once per 5 s).
- Close: the status 4000 + code (`Refused`) and 4100 + reason (`Kick`) are turned into `GameClosed { Refused / Kick / Left /
  Lost }`, also when the message itself was lost, and `GameClosed` comes through `Poll` after every message before it. As in §5,
  a server's Close stops the sending and is answered with `CloseOutputAsync`.
- A dead connection: no packet for 3 s (the server sends 20 per second) → `Lost`. A full queue (the game didn't call `Poll` for
  a long time) → `Lost` too: dropping a message would break the deltas.
- **Tested byte for byte** against `protocol-vectors.json`: every message is read from its hex and written again to the same hex.

## 7. Unity

| File in `client/unity/` | What |
|---|---|
| `UnityWebRequestTransport.cs` | the game's `IHttpTransport`: one `UnityWebRequest` per call on the main thread, `timeout` 15 s, always a `DownloadHandlerBuffer` (also for DELETE, so error bodies arrive); every answer with its status and body goes back to the client (Unity 2019 has `isNetworkError`, not yet `result`) |
| `PlayerPrefsTokenStore.cs` | `ITokenStore` in `PlayerPrefs`, with `Save()` after every change |
| `TanioExample.cs` | config → login → me → `/play` → game socket → input every step → leave; the lobby socket; `Dispose` in `OnDestroy`, because in the Editor sockets live on after Play mode ends |

Copy `client/Tanio.Client/` (without `bin/` and `obj/`) and `client/unity/` into `Assets/Plugins/Tanio/`. Or use the DLL that
`env/client.sh pack` builds (`Tanio.Client.dll`, .NET Standard 2.0, with its `.pdb`). With IL2CPP nothing needs `link.xml`: there is
no reflection. Unity's own `SynchronizationContext` brings `await` back to the main thread, so no extra `MonoBehaviour` is needed.

To check on a phone (once, by the owner): the dev server over `https` (a phone refuses plain `http` by default: Android 9+ and
iOS ATS); `PATCH /social/guild` (old Android HTTP stacks didn't know `PATCH`); the switch between Wi-Fi and LTE in a game.

## 8. Tests

| Test | What it proves |
|---|---|
| Protocol vectors | every game message reads and writes the bytes of `protocol-vectors.json`, the two whole packets too |
| JSON | the reader and writer: escapes, Unicode (Korean names), numbers above 2³¹, nulls, unknown fields, broken JSON |
| Generated types | each type reads an example and writes the same JSON, also with nulls in its properties, lists and maps; the generated files match `client/api/` |
| REST client (fake transport) | the token rules: one refresh for many 401s, the new pair stored, a lost refresh answer, a 502 of nginx at a refresh, `AUTH_REFRESH_INVALID`, `CLIENT_TOO_OLD` during a refresh, a login or a logout during a refresh, a cancelled call during a refresh, the store written on a main thread in any order; errors, also not JSON; ETag, also after the cache was cleared; `Idempotency-Key`; no token on public calls; logout and deleting the account |
| Sockets (fake socket) | lobby: `rid` and answers, the order of answers and pushes, unknown pushes, the close codes, a refused handshake, an old connection's close, the dead-connection timer; game: Hello, the deltas of `TankUpdate`, `Resync`, the close statuses, the 3 s timer |
| Unity files | compile against stubs of the Unity API on the dev server; the owner runs `TanioExample` once in Unity on a phone (the `UnityWebRequest` transport can't run without Unity) |
| Live (`--live http://127.0.0.1:8080`, through the dev nginx) | register, login, refresh, config, me, shop catalog with ETag, a purchase with a repeated `Idempotency-Key`, the lobby socket (hello, ping, a quick chat to the party), `/play`, the game socket (Welcome, ticks, input moves the tank, `Leave` with 1000) |

## 9. Steps

| Step | What | Done when |
|---|---|---|
| 7a ✔ | this design (D195); `tools/dotnet` on the dev server | the design is recorded |
| 7b ✔ | JSON; the REST client; the services' OpenAPI fit for the client and its export test (§4.2); the generator; all calls | the REST tests and the live REST test pass |
| 7c | the game protocol: all messages, the packet reader and writer | every vector passes |
| 7d | the game connection and the step clock | the live game test plays a tank through nginx |
| 7e | the lobby socket | the live lobby test passes |
| 7f | the Unity files, the pack, the example; a last review | the Unity files compile against stubs of the Unity API; the docs are complete |

Each step as before (R33): an independent review, tests, docs, a commit, the Windows bundle.
