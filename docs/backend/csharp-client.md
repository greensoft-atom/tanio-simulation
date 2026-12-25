# The C# client library (Phase 7)

Status: **v1.3** (2026-12-25, R39–R42, D195; the sockets D196; the last review D197; checked against the code, R43). The
library that a Unity client uses to talk to the servers: every REST call, the lobby socket and the game socket. The contracts
it follows are `http-api.md`, `lobby.md` and `game-protocol.md`; this page says how the library is built and used. Steps and
their state: §9.

## 1. Target and rules

| Item | Choice | Why |
|---|---|---|
| Unity | **2019.4**, scripting runtime .NET 4.x, Mono or IL2CPP, Android and iOS (R40) | the owner's choice |
| Library | **.NET Standard 2.0, C# 7.3** | Unity 2019 supports both in its two API levels (.NET 4.x and .NET Standard 2.0), so nothing in the library can use an API that Unity lacks. The compiler checks it: the project targets exactly that |
| Packages | **none**: only the .NET Standard library and, in `client/unity/`, Unity's own API | nothing to install in Unity, nothing to update, nothing that breaks offline |
| JSON | **our own small reader and writer**, and **generated code** that reads and writes each type field by field | no reflection: IL2CPP strips unused code and has no JIT, which breaks reflection-based JSON (Newtonsoft needs an AOT build and `link.xml`); `JsonUtility` can't read maps, nulls or free JSON. Generated code is fast and has no hidden rules |
| Sockets | **our own small wrapper of `System.Net.WebSockets.ClientWebSocket`** behind the interface `IWebSocket` (R41) | built into Unity 2019 on Android and iOS. The Unity library NativeWebSocket (2.0.8) uses the same class on phones; what it adds is WebGL, which this game doesn't build. Our wrapper gives what the protocols need and NativeWebSocket doesn't: a connect timeout, the close reason, the error of a failed send, a bounded queue, and tests on the dev server against the real servers. If WebGL is ever wanted, NativeWebSocket fits behind `IWebSocket` with a small adapter (D195) |
| HTTP | `IHttpTransport`: **`UnityWebRequest` in the game** (R42), `HttpClient` in the tests | `UnityWebRequest` is Unity's own HTTP API and uses the phone's own network stack (its certificates and proxies, IPv6-only networks on iOS); it also keeps `System.Net.Http` out of the IL2CPP build. It works only on the main thread, so the transport moves each call there itself: the library may call it from any thread (after an `await`, a refresh or a retry). The dev server has no Unity: there the same client runs with `HttpClient` |
| Threads | the sockets run on background tasks; **game code and Unity are only called on the main thread** | Unity objects (`PlayerPrefs`, `UnityWebRequest`) may only be touched there. The library keeps the main thread's `SynchronizationContext` when it is made (so make it on the main thread, in `Awake` or `Start`: made elsewhere it has none, and `PlayerPrefs` would be called from other threads) and calls the token store and its events there. Socket messages wait in a queue until the game calls `Poll()` in `Update`; REST calls are `async` and continue on the main thread after `await`. Only `TanioLog.Warn` is called on any thread (also the sockets'): `Debug.LogWarning` in it, no UI |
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
| `client/Tanio.Unity.Check/` | compiles `client/unity/` against stubs of the Unity 2019.4 API (`UnityStubs.cs`, with Unity's names and signatures): a check on the dev server, never used by Unity |

`env/client.sh` builds and tests on the dev server (`tools/dotnet`, the .NET SDK in the tools folder, like the JDK). Unity needs no
SDK: it compiles the `.cs` files itself.

| Command | What it does |
|---|---|
| `env/client.sh gen` | makes `Api/Generated/*.cs` from `client/api/*.json` (§4.2) |
| `env/client.sh test` | checks that the generated files are new (`gen_api.py --check`), compiles `client/unity/` against the stubs, runs every test that needs no server |
| `env/client.sh live [URL]` | the same, and the live tests against the running dev servers (default `http://127.0.0.1:8080`, the dev nginx; §8) |
| `env/client.sh pack` | the checks, then `client/dist/`: `Tanio.Client.dll` with its `.pdb` and `.xml`, and `unity/*.cs` (§7) |

## 3. JSON

- `JsonReader`: a pull reader over a string (`BeginObject`, `NextProperty`, `BeginArray`, `NextItem`, `ReadString`, `ReadLong`,
  `ReadDouble`, `ReadBool`, `ReadNull`, `Skip`). An integer of the schema is a `long` (Java `long`, `Long`: int64), so ids and
  gems above 2³¹ work; one with `format: int32` (Java `int`, `Integer`) is an `int`, for example `ClientConfig.GameDataVersion`.
  A field it doesn't know is skipped, so the server can add fields without breaking older clients (as in `game-protocol.md` §3.6).
- `JsonWriter`: writes compact JSON, strings escaped by RFC 8259; doubles with the invariant culture (a Korean or German phone
  never writes `1,5`).
- `JsonValue`: a small tree for the fields that are free JSON (`JsonNode` in Java: item names and attributes, quest rewards).
- `JsonReader`, `JsonWriter` and `JsonException` have the names of Newtonsoft.Json's: a file that uses both namespaces needs an
  alias (`using TJson = Tanio.Client.Json;`).
- Times are `DateTime` in UTC, read and written as ISO-8601 with `Z` (a fraction of up to 9 digits is read: Java writes
  nanoseconds, .NET keeps 7); a date without a time (a birthday) is a `string`.
- A field of free JSON is never C# `null`: it is `JsonValue.Null` when it is missing or null, so `item.Name["en"]` can't throw.
- **Null**: a field that can be null is a nullable C# type (`long?`, `DateTime?`, or a class). Which ones can: the Java type says
  it (a primitive can't be null; `Long`, `Instant` or an enum can, unless `@NotNull` says otherwise), and the services write it
  into their OpenAPI (`nullable`, §4.2). So some ids that are always there but are `Long` in Java are `long?` in C#; making such
  a Java field a `long` fixes the C# type at the next generation.
- Enums: one C# `enum` per Java enum, with the Java name (`Currency`, `GuildRole`, …; a nested one with its outer class:
  `RequestAnswer.Result` → `RequestAnswerResult`) and the Java constants (`BLUE`, `LEADER`), so the server docs can be searched
  for them; and `Unknown = 0`: a value that a newer server sends and this client doesn't know reads as `Unknown`, and the text
  stays in the object (`CurrencyRaw`), so nothing is lost. A game mode is a plain string in REST (`PlayRequest.Mode = "TEAMS2"`),
  not an enum; the game socket has its own enums (§6).

## 4. REST

### 4.1 The client

```csharp
// GameDataVersion: the version of the game data built into this app, not the server's (game-protocol.md §3.6)
// ClientVersion is needed (1 to 16 of 0-9 A-Z a-z . _ -), else the constructor throws: Application.version
var api = new TanioApi(new TanioOptions { BaseUrl = "https://game.example.com", ClientVersion = "1.0.3", GameDataVersion = 7 },
                       new UnityWebRequestTransport(), tokenStore);
ClientConfig config = await api.Config.ConfigAsync();        // first: minClientVersion, maintenance; "update needed" if
                                                             // config.GameDataVersion > the app's
LoginTokens t = await api.Auth.LoginAsync(new LoginRequest { Username = name, Password = password }); // the version: Options
MyProfile me = await api.Me.MeAsync();                       // creates the player at the first call (http-api.md)
PlayAnswer ticket = await api.Play.PlayAsync(new PlayRequest { Mode = "FFA" });   // GameDataVersion 0: that of the Options
```

The calls are grouped by the Java controller and named by its method (`api.Quest.ClaimAsync(id, key)` is `QuestController.claim`),
the same in Swagger. The base URL is nginx: the game doesn't need to know which service answers. The versions of the app are kept
once, in `TanioOptions`: a body with `clientVersion` null or `gameDataVersion` 0 gets them from there (the generator writes that).

| Rule (`http-api.md`) | How the library does it |
|---|---|
| `Authorization: Bearer` | on every call that the OpenAPI doesn't mark public (`security: []`: register, login, refresh, config, news) |
| Tokens | every answer of the type `LoginTokens` (login, refresh) is kept at once, with the time it ends, and goes to `ITokenStore` on the main thread at its next turn (in the same frame for an answer on the main thread); logout, `AUTH_REFRESH_INVALID` and the lobby's 4403 clear it. Each change posts one write of the tokens *of that moment*, so the store ends with the last tokens whatever the order of the posts. The Unity store must call `PlayerPrefs.Save()` at once: a token works only once, and an app killed after a refresh would start with the old one. An app that the OS suspends during a refresh gets its answer only when it resumes; if it is killed then, the next start has the old refresh token, which the server takes for 60 s more (rule 4), else a new login |
| One account per call | a call is sent only with the tokens of the account that was logged in when it began: if another account logs in meanwhile (during its refresh, or after its 401), it throws `AUTH_REQUIRED` and isn't sent again, so a purchase of one player is never paid by another |
| Refresh (rules 1–5 of "refresh token") | **one** refresh at a time: calls that get 401 `AUTH_REQUIRED` together wait for the same refresh and are sent again once. A call made less than 2 minutes before the token ends refreshes first. No answer, or an answer of nginx and not of the service (502, 504: the service may have rotated the token already): the same refresh token again, twice, within 60 s. A refresh belongs to the tokens it started from: a call after a new login doesn't wait for the old session's refresh, and after a logout the waiting calls throw `AUTH_REQUIRED` and nothing is saved. `AUTH_REFRESH_INVALID`: the event `LoggedOut`, the game shows the login. `CLIENT_TOO_OLD` or `MAINTENANCE`: the call that waited throws that code, the event `UpdateNeeded` or `Maintenance` comes, and the tokens stay (the server keeps the old one too). Anything else (no network, 5xx, an answer that isn't JSON): the call throws, the player stays logged in |
| Errors | every answer that isn't 2xx throws `TanioApiException` with `HttpStatus`, `Code` (`ErrorCodes.SHOP_INSUFFICIENT_FUNDS`, …), `ServerMessage` (the server's text, for the log; the exception's own `Message` is `CODE: text`), `RequestId`, `Details` (`JsonValue`, for example the `accountIds` of the lobby's `PARTY_NOT_READY`). An answer that isn't our JSON (nginx's own pages for 404, 413, 429, 502, 504) gets `Code = "HTTP_<status>"` (`ErrorCodes.Http(502)`); an answer of 2xx that isn't the JSON expected, `ErrorCodes.BAD_ANSWER`. No network or no answer in time: `TanioNetworkException`. The game switches on `Code` |
| `Idempotency-Key` | a parameter of the 7 calls that declare it. The game makes it with `IdempotencyKey.New()` **when the button is pressed** and passes the same key again when it retries after a lost answer (the library can't know which call is a retry) |
| `ETag` | every GET answer with an `ETag` is kept with its URL; the next GET of that URL sends `If-None-Match`, and a 304 returns the answer kept when it was sent. So the game simply calls the catalog, the rules or the news again |
| Logout, deleting the account | logout forgets the tokens, also when the server says that the session is gone. Deleting the account forgets them only when the server deleted it: any refusal (a wrong password, a session ended elsewhere) is thrown, so the player never thinks that an account is gone when it isn't |
| Times out | 15 s per request; a call that needs a refresh first can take up to that refresh (three tries) plus its own request. A `CancellationToken` on every method: a cancelled call stops waiting at once (`OperationCanceledException`), also for a refresh, which goes on (its tokens must be kept, rule 1). A transport's own timeout that throws `TaskCanceledException` (as `HttpClient` does) is no answer: `TanioNetworkException` |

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
   the like, a body that isn't JSON, an answer code other than 200, 201, 204 and the errors 4xx and 5xx (those throw), a query of
   another type than text, number or bool, a name that isn't a C# name or that the generated code uses itself. A list item or a
   map value that may be null is nullable in C# too (`List<long?>`): an empty slot of a loadout is null, and a 0 would be the
   item 0 and refused.

So a change of a player-facing Java DTO shows up in its service's OpenAPI test, in `client/api/`, and in the C# files that must be
generated again: the REST part never drifts quietly. The lobby messages and the error codes aren't in the OpenAPI: they are
written by hand from `lobby.md` and `http-api.md`, and the live tests check them against the running servers.

## 5. Lobby socket

```csharp
var lobby = new LobbyConnection(api);              // the URL, the token and the game data version come from api
lobby.Start();                                     // connects, and reconnects by the rules below until Stop()
void Update() { lobby.Poll(onLobby); }             // every frame, in every scene: pushes and changes in the order they came
long inviteId = await lobby.PartyInviteAsync(friendId);   // a method per request; "error" throws TanioApiException
await lobby.ChatQuickAsync(LobbyTo.Party, 12);
void OnLobby(LobbyMessage m) {                     // onLobby = OnLobby once: a method group makes a new delegate each frame
    if (m is HelloPush h) DrawAll(h);              // after every connect: the state of now (friends, party, guild, squad)
    else if (m is PartyPush p) DrawParty(p.Party);
    else if (m is MatchFoundPush f) JoinRoom(f.Match.WsPath, f.Match.Ticket);
    else if (m is LobbyStopped s && s.Reason == LobbyStopReason.LoggedOut) ShowLogin();
}
```

- **Requests** are methods (`PresenceSetAsync`, `ChatQuickAsync`, `EmoteAsync`, `PartyInviteAsync` → the invite id, `PartyAcceptAsync`,
  `PartyDeclineAsync`, `PartyLeaveAsync`, `PartyKickAsync`, `PartyPromoteAsync`, `PartyPlayAsync`, `GuildBroadcastPhraseAsync`,
  `GuildBroadcastEmoteAsync`, `Squad…Async` for the nine squad messages, and `SendAsync(type, writeData)` for a newer one). Each
  gets a `rid`; its task ends with `ok`, or throws `TanioApiException` with the code and `Details` of `error` (`accountIds` of
  PARTY_NOT_READY), or `TanioNetworkException` when the lobby isn't connected or the connection ended first.
- **One queue, in order.** Pushes, `LobbyReconnecting`, `LobbyStopped` and the ends of the requests' tasks wait in one queue, and
  `Poll` hands them out in the order they came. So the game sees `match.found` before the `ok` of `party.play` that came after it
  (`lobby.md` §10). The tasks may be awaited anywhere; they end inside `Poll`. A `Poll` hands out only what waited when it
  began: a continuation that runs in it and asks again gets its answer at the next `Poll`, so `Poll` always ends.
- **A game that doesn't poll** (Android keeps the app running in the background, Unity's `Update` doesn't run): at
  `MaxWaitingMessages` (1,000) waiting the socket closes (1000), and the next one connects when the game has taken them; its
  `hello` has the state of then. So the memory stays small.
- **Every push is a class ending in `Push`** with typed properties: `HelloPush`, `PresencePush`, `FriendRequestPush`,
  `FriendAddedPush`, `FriendRemovedPush`, `FriendRequestGonePush`, `ChatQuickPush`, `EmotePush`, `PartyInvitedPush`, `PartyPush`,
  `PartyGonePush`, `MatchFoundPush`, `SquadPush`, `SquadGonePush`, `SquadClosedPush`, `SquadFailedPush`, `GuildUpdatedPush`,
  `GuildBroadcastPush`. `notify` comes as a `NotifyPush` with its `Kind`; the known kinds as subclasses (`AdminNoticePush`,
  `GuildInvitePush`, `GuildRequestPush`, `GuildChangePush`, `GuildChallengePush`, `ContestPrizePush`, `ContestMatchSoonPush`).
  The REST types are reused where the lobby sends the same JSON (`CardInfo`, `FriendRequests`, `PlayAnswer`, `ChallengeInfo`,
  `GuildCard`, `GuildBadge`); `PartyInfo`, `SquadInfo`, `PlayerEntry` (a card with its presence) are the same in `hello` and in the
  pushes. Every message keeps its raw `d` in `Data`, for a field this version doesn't know; a type it doesn't know comes as
  `UnknownPush`, a kind as a plain `NotifyPush`. Codes are string constants (`PresenceStatus`, `GoneReason`, `NotifyKind`).
- **Before each connect** the token is refreshed if it ends within 2 minutes (after a long time in the background it has).
  The handshake refuses with HTTP 401 or 403 before the upgrade, and `ClientWebSocket` of .NET Standard 2.0 shows the status only
  in the text of its error ("status code '401'"): such a handshake refreshes once and tries again (a refresh that failed doesn't
  count: the next refused handshake refreshes again); a banned or deleted account's refresh answers AUTH_REFRESH_INVALID →
  `LobbyStopped` `LoggedOut`. The errors never show the query of the URL (the token).
- **The first frame is `hello`**: none within `ConnectTimeoutSeconds` (10 s) of the connect ends the socket and reconnects. A
  `hello` this version can't read still opens the connection and comes as `UnknownPush`.
- After a refresh (by a REST call or by the lobby itself, 2 minutes before the end, so 4401 doesn't come) the socket gets `auth`
  with the new token (`lobby.md` §2 step 6), also when the refresh came during the connect (then right after `hello`). Its `ok`
  isn't handed out. A login of another account without a logout closes the socket (1000), and the next one connects at once with
  the new account's token.
- **AWAY is kept**: the lobby makes every new socket ONLINE (`lobby.md` §7), so after each `hello` the library sends the last
  `PresenceSetAsync(Away)` again by itself. Like `auth`, its answer isn't handed out; a refusal goes to `TanioLog.Warn`.
- Close codes (`lobby.md` §2): 4401 `LobbyReconnecting` at once, a refresh, then the connect (a failed refresh waits as below,
  without a second `LobbyReconnecting`); 4403 (banned or deleted) `LoggedOut`, stop, and the tokens of that account are
  forgotten with the event `LoggedOut` of the api; 4409 `Replaced`, stop (another phone took
  over: `Start()` again if the player wants it here); 4410 after a minute; the others after 2–5 s, then longer up to a minute,
  until a `hello` resets the count. 4400 and 1009 are a bug of the client and go to `TanioLog.Warn` too. CLIENT_TOO_OLD at a
  refresh stops with `UpdateNeeded`; a logout (`ForgetTokens`, `Auth.LogoutAsync`) stops with `LoggedOut`.
- Each connection has a number; whatever an old connection still reports after a reconnect, or after `Stop()` and `Start()`,
  is dropped, so a late 4409 of an abandoned socket can't stop the new one. `LobbyReconnecting` comes at once when a connection
  ends; `LobbyStopped` comes after the failed requests, as the last message of its run.
- **A dead connection is found**: `ping` every 15 s, and nothing heard for 20 s after a ping ends the socket and reconnects
  (after a switch between Wi-Fi and LTE a socket can wait for minutes without an error). A request without an answer in 10 s
  ends it too: the lobby answers in milliseconds. These timers run in `Poll` and every second in the send task, so the ping
  goes out and a dead socket is found while the game doesn't poll (Android runs on in the background). A pause of both (an app
  that iOS froze) doesn't count: the timers move on by the pause, never past now.
- At most 15 requests per second (`LOBBY_TOO_FAST` beyond, as the lobby closes at 20 with 4429), and 4 KB per message.
- A Close from the server: nothing more is sent, and the client answers with `CloseOutputAsync` after a send that is under way
  (`ClientWebSocket` doesn't answer by itself and takes one send at a time).

## 6. Game socket

```csharp
PlayAnswer ticket = await api.Play.PlayAsync(new PlayRequest { Mode = "FFA", GameDataVersion = api.Options.GameDataVersion });
var game = new GameConnection(api.Options);          // one per room visit; Dispose in OnDestroy
await game.ConnectAsync(ticket.WsPath, ticket.Ticket); // wss URL from the base URL; sends Hello; Welcome comes first
var clock = new StepClock();                          // 20 Hz, at most 2 steps per frame (game-protocol.md §8.2)
void Update() {                                       // Poll may start while ConnectAsync still waits: nothing is sent then
    game.Poll(onGame);                                // onGame = OnGameMessage once (no new delegate per frame); Welcome first
    if (game == null) return;                         // if OnGameMessage disposed it at GameClosed
    int steps = clock.Advance(Time.unscaledDeltaTime);
    for (int i = 0; i < steps; i++) {
        int seq = game.SendInput(stickX, stickZ, aimDegrees, fire);  // the library counts seq and lastTick; −1: not sent
        if (seq >= 0) Predict(seq, stickX, stickZ);                   // the game's prediction, reconciled by ackSeq
    }
}
game.Send(new ClientChooseClass { ClassId = 2 });     // commands; game.Leave() to end the life and the connection
```

- Every message of `game-protocol.md` §4 and §5 is a C# class with public fields in the units of the wire (`pos` in 1/64 u,
  angles in steps); `GameUnits` turns them into game units (`PosToUnits`, `Ang16ToDegrees`, `MoveAxis`, …; the angle is Unity's
  rotation about y). The messages of the client start with `Client` (`ClientInput`, `ClientPing`), so they don't clash with
  `UnityEngine.Input` and `UnityEngine.Ping`. Codes are enums (`RefusedCode`, `KickReason`, `LifeEndReason`, `GameMode`, `Team`, …),
  list items are structs. The library doesn't simulate: prediction and drawing are the game's (§8.2 of the protocol).
- Names like `Tick`, `Chat`, `Walls`, `Team` or `Notice` may clash with classes of the game: then `using G = Tanio.Client.Game;`
  and `G.Tick`, `G.Chat`.
- The reader is lenient where that is safe: a string longer than the server writes (256 bytes) is read whole, broken UTF-8
  becomes `U+FFFD`, and a count larger than its packet fails at the end of the packet without taking memory for the count.
- One packet is read into its messages in order (§7); an unknown type, a longer body, a new field at the end of a `RosterAdd` or
  `TankEnter` item, a later `SelfState` bit and the extension of `TankUpdate` are skipped (§3.6). A broken packet ends the
  connection with `ProtocolError`, as the protocol asks, and none of its messages is handed out.
- `TankUpdate`: the library keeps the last position sent for each tank, and every change with a move gets the bit `Move` and the
  absolute `X`, `Z` (a small move too), because a delta read wrong would move a tank for the rest of its life. `ViewReset` and
  `TankLeave` clear that memory. A change of a tank the view doesn't have is left out and sends `Resync` (at most once per 5 s;
  `RequestResync()` for a shape or gem id the game doesn't know).
- `SelfState`: every one handed out has the whole state of now; the parts the server didn't send come from the one before, and
  `Mask` says what changed. The library keeps its own copy, so the game may keep or change the message. Only the countdowns of
  `Items` (`ReadyIn`, `ActiveFor`) are those of the last SelfState with bit 8: the game counts them down itself.
- **The connect**: the Hello is written first (a ticket or a version too long throws before any socket), and until the socket is
  open nothing is sent and no timer runs: `SendInput` gives −1, `Send` and `Leave` false (`Dispose` to give up). Then Hello is
  the first frame.
- `GameClosed` (the library's own message, type 0) comes through `Poll` after every message before it, once: `Refused` with its
  `RefusedCode`, `Kicked` with its `KickReason` (from the message, or from the close status 4000 + code / 4100 + reason when the
  message was lost), `Left` (after `Leave`: the close 1000, 3 s without it, or a broken network), `Lost` (no connection, a
  broken one, a close without a code of ours) and `ProtocolError`. After `Lost` the tank stays 30 s in the room: `/play` again
  takes it over.
- `Send` is for the commands; `Send(new ClientLeave())` is `Leave()`. Hello, Input and Ping are the library's own (`ConnectAsync`,
  `SendInput`, the timer) and throw `ArgumentException` in `Send`, since one sent by hand would break `seq` or the round trip.
- A server's Close stops the sending, and the send task answers it with `CloseOutputAsync` (one send at a time, as
  `ClientWebSocket` requires).
- A dead connection: no packet for 3 s (the server sends 20 per second) → `Lost`. More than 200 packets waiting (the game didn't
  call `Poll` for 10 s) or more than 60 waiting sends (the network takes nothing) → `Lost` too: dropping a message would break the
  view. A `Ping` every 2 s, the first right after `Welcome` (the server's Welcome packet carries no Pong), gives `RoundTripMs`.
  When the game didn't poll for more than 3 s (an app in the background, which iOS freezes), the 3 s start again: the packets
  may wait in the network.
- `Welcome.GameDataVersion` other than the app's: the game asks for an update (`game-protocol.md` §3.6); the library only
  hands the number on.
- Threads: one receive and one send task per connection; `Poll`, `SendInput` and `Leave` on the main thread, `Send` from anywhere.
- **Tested byte for byte** against `protocol-vectors.json`: every message is read from its hex into the fields of the file and
  written again to the same hex, the two whole packets too; then the connection against a fake socket and, live, a real tank.

## 7. Unity

| File in `client/unity/` | What |
|---|---|
| `UnityWebRequestTransport.cs` | the game's `IHttpTransport`: one `UnityWebRequest` per call on the main thread (a call from another thread is posted there), `timeout` 15 s, no wait for `100 Continue`, always a `DownloadHandlerBuffer` (also for DELETE, so error bodies arrive); every answer with its status, body and headers goes back to the client; only no answer (`isNetworkError`: Unity 2019 has it, not yet `result`) throws `TanioNetworkException`. A cancel ends the wait at once, also while the main thread is paused, and aborts the request. Make it on the main thread |
| `PlayerPrefsTokenStore.cs` | `ITokenStore` in `PlayerPrefs` as JSON, with `Save()` after every change (a phone may kill the app any time). Data it can't read (broken, or of another version) is deleted: a new login, never an app that can't start. PlayerPrefs aren't encrypted: a stronger store (Keychain, Android Keystore) is another `ITokenStore` with a plugin |
| `TanioExample.cs` | config → login → me → the lobby socket → `/play` → the game socket → an input every step → `Leave` after 20 s; presence AWAY in the background, also while the lobby reconnects (the status is kept); the handlers made once; `OnDestroy` cancels the calls of `Start` that still wait, so nothing is made after it, and disposes both sockets, because in the Editor sockets live on after Play mode ends |

Copy `client/Tanio.Client/` (without `bin/` and `obj/`) and `client/unity/` into `Assets/Plugins/Tanio/`. Or use what
`env/client.sh pack` puts into `client/dist/`: `Tanio.Client.dll` (.NET Standard 2.0, with its `.pdb` and `.xml`) and `unity/*.cs`.
The player settings: Api Compatibility Level .NET Standard 2.0 or .NET 4.x, both work. With IL2CPP nothing needs `link.xml`: there is
no reflection. Unity's own `SynchronizationContext` brings `await` back to the main thread, so no extra `MonoBehaviour` is needed.

To check on a phone (once, by the owner): the dev server over `https` (a phone refuses plain `http` by default: Android 9+ and
iOS ATS); `PATCH /social/guild` (old Android HTTP stacks didn't know `PATCH`); the switch between Wi-Fi and LTE in a game.

## 8. Tests

| Test | What it proves |
|---|---|
| Protocol vectors | every game message reads and writes the bytes of `protocol-vectors.json`, the two whole packets too; broken packets add nothing; long items, 5-byte varints, a failed write that leaves nothing, a broken count that takes no memory, NaN and infinity in the units |
| JSON | the reader and writer: escapes, Unicode (Korean names), numbers above 2³¹, nulls, unknown fields, broken JSON |
| Generated types | each type reads an example and writes the same JSON, also with nulls in its properties, lists and maps; an unknown enum value; every call of the OpenAPI has its method. That the generated files match `client/api/` is checked before the tests by `gen_api.py --check` (`env/client.sh`) |
| REST client (fake transport) | the token rules: one refresh for many 401s, the new pair stored, a lost refresh answer, a 502 of nginx at a refresh, `AUTH_REFRESH_INVALID`, `CLIENT_TOO_OLD` during a refresh, a login or a logout during a refresh, a cancelled call during a refresh, the store written on a main thread in any order, no call sent with another account's token, the app's version needed and put into the bodies, a transport's own timeout; errors, also not JSON; ETag, also after the cache was cleared; `Idempotency-Key`; no token on public calls; logout and deleting the account |
| Sockets (fake socket: a connect that waits, one send at a time, the buffer reused as `SystemWebSocket` does) | lobby: the URL, `rid` and answers, every push and notify kind as its class, unknown types, kinds and fields, the order of answers and pushes, the close codes, 4401 and a refused handshake with one refresh, a refused refresh, `auth` after a refresh, ping and the dead socket, a late answer, a frozen app, the limits, Stop, Start again, Dispose; no `hello`, a `hello` that doesn't fit, a failed refresh after 4401 and after a refused handshake, AWAY sent again, another account, pings from the send task without `Poll`, a freeze that moves the timers up to now only, the old socket after Stop and Start, `MaxWaitingMessages`, a `Poll` that ends, 4403 forgets the tokens, a transport's timeout at the refresh; game: polls during the connect, Hello first, the deltas of `TankUpdate`, the SelfState merge, `Resync`, the close statuses and the Close after a waiting send, the 3 s timer and a frozen app, `Send` of the library's messages, a broken network after `Leave`, the step clock |
| Unity files | compile against stubs of the Unity API on the dev server; the owner runs `TanioExample` once in Unity on a phone (the `UnityWebRequest` transport can't run without Unity) |
| Live (`env/client.sh live`, the program's `--live http://127.0.0.1:8080`, through the dev nginx) | register, login, refresh, config, me, shop catalog with ETag, a purchase with a repeated `Idempotency-Key`; the lobby socket (hello, a friend request and its pushes, a party, a quick chat to it, `match.found` before the leader's `ok`, `auth` after a refresh, ping and pong, 4409 to the first phone, a refused token refreshed; every field of every push known); `/play`, the game socket (Welcome, ticks, input moves the tank, a used ticket, `Leave` with 1000) |

## 9. Steps

| Step | What | Done when |
|---|---|---|
| 7a ✔ | this design (D195); `tools/dotnet` on the dev server | the design is recorded |
| 7b ✔ | JSON; the REST client; the services' OpenAPI fit for the client and its export test (§4.2); the generator; all calls | the REST tests and the live REST test pass |
| 7c ✔ | the game protocol: all messages, the packet reader and writer | every vector passes |
| 7d ✔ | the game connection and the step clock | the live game test plays a tank through nginx |
| 7e ✔ | the lobby socket | the live lobby test passes |
| 7f ✔ | the Unity files, the pack, the example; a last review | the Unity files compile against stubs of the Unity API; the docs are complete |

Each step as before (R33): an independent review, tests, docs, a commit, the Windows bundle.
