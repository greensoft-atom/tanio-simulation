using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Text;
using System.Text.RegularExpressions;
using System.Threading;
using System.Threading.Tasks;
using Tanio.Client.Api;
using Tanio.Client.Json;
using Tanio.Client.Net;

namespace Tanio.Client.Lobby
{
    /// <summary>
    /// The lobby socket (lobby.md §2 and §3, csharp-client.md §5): connects, reconnects by the close codes, and hands out the
    /// pushes and the answers in the order they came. One per logged-in player; <see cref="Poll"/> on the main thread every frame,
    /// in every scene. The ping and the timers also run without Poll (an Android app in the background keeps its socket). The
    /// request methods may be called from anywhere; their tasks end inside <see cref="Poll"/>.
    /// </summary>
    public sealed class LobbyConnection : IDisposable
    {
        public const string Path = "/ws/lobby";

        /// <summary>The lobby closes a socket that sends a text frame over 4 KB (4400).</summary>
        public const int MaxFrameBytes = 4096;

        static readonly Stopwatch Watch = Stopwatch.StartNew();
        static readonly Regex HandshakeCode = new Regex(@"status code '?(\d{3})|\((\d{3})\)|\b(\d{3}) (?:Unauthorized|Forbidden)");

        readonly TanioApi api;
        readonly Func<IWebSocket> newSocket;
        readonly object gate = new object();
        readonly Queue<Item> queue = new Queue<Item>();
        readonly Queue<long> requestTimes = new Queue<long>();
        readonly Random random = new Random();

        bool started;
        bool stopped;
        bool disposed;
        CancellationTokenSource run;
        Conn conn;
        int numbers;
        long nextRid;
        int failures;
        long lastRefreshMs = long.MinValue / 2;
        long lastTimerMs = long.MinValue / 2;
        string presence;
        int internalErrors;

        /// <param name="api">the REST client: the base URL, the versions and the token come from it</param>
        /// <param name="newSocket">the WebSocket to use (tests); <see cref="SystemWebSocket"/> if null</param>
        public LobbyConnection(TanioApi api, Func<IWebSocket> newSocket = null)
        {
            if (api == null) throw new ArgumentNullException("api");
            this.api = api;
            this.newSocket = newSocket ?? (() => new SystemWebSocket());
            ConnectTimeoutSeconds = 10;
            AnswerTimeoutMs = 10000;
            PingEveryMs = 15000;
            DeadAfterMs = 20000;
            MaxRequestsPerSecond = 15;
            MaxWaitingMessages = 1000;
            NowMs = () => Watch.ElapsedMilliseconds;
            DrainCheckMs = 500;
            FrozenAfterMs = 2000;
            TimerEveryMs = 1000;
            RetryDelayMs = DefaultRetryDelay;
        }

        /// <summary>The connect, and then the wait for <c>hello</c>, each at most so long.</summary>
        public int ConnectTimeoutSeconds { get; set; }

        /// <summary>A request without an answer in this time fails, and the connection is taken as dead (the lobby answers in ms).</summary>
        public int AnswerTimeoutMs { get; set; }

        /// <summary>The ping (lobby.md §2: the lobby closes after 45 s of silence); 0 = none (tests).</summary>
        public int PingEveryMs { get; set; }

        /// <summary>Nothing heard this long after a ping: the socket is dead (after a switch of networks it can hang for minutes).</summary>
        public int DeadAfterMs { get; set; }

        /// <summary>More requests in one second fail with LOBBY_TOO_FAST (the lobby closes at 20 messages a second, 4429).</summary>
        public int MaxRequestsPerSecond { get; set; }

        /// <summary>
        /// So many messages waiting for <see cref="Poll"/> (Android runs on in the background, Unity doesn't): the socket closes,
        /// and the next connects when the game has taken them; its <c>hello</c> has the state of then.
        /// </summary>
        public int MaxWaitingMessages { get; set; }

        /// <summary>The time in ms; tests set it.</summary>
        internal Func<long> NowMs { get; set; }

        /// <summary>How often a connection closed for <see cref="MaxWaitingMessages"/> looks whether the game took them (tests).</summary>
        internal int DrainCheckMs { get; set; }

        /// <summary>
        /// A pause of the timers longer than this is a frozen app (iOS stops every thread in the background): that time doesn't
        /// count for them (tests change it).
        /// </summary>
        internal long FrozenAfterMs { get; set; }

        /// <summary>How often the send task runs the timers when nothing is sent (tests make it short).</summary>
        internal int TimerEveryMs { get; set; }

        /// <summary>Tests: how many of the library's own requests (auth, the presence again) the lobby refused.</summary>
        internal int InternalErrors
        {
            get { lock (gate) return internalErrors; }
        }

        /// <summary>Tests: a ping was sent and nothing was heard since.</summary>
        internal bool WaitingForPong
        {
            get { lock (gate) return conn != null && conn.WaitingSinceMs != 0; }
        }

        /// <summary>The wait before the next try after <c>failures</c> failed ones in a row; tests set it.</summary>
        internal Func<int, int> RetryDelayMs { get; set; }

        /// <summary>Tests: the requests (and auth) still waiting for their answer.</summary>
        internal int WaitingAnswers
        {
            get { lock (gate) return conn == null ? 0 : conn.Pending.Count; }
        }

        /// <summary>Tests: hears "type: name" of every field of a push that this client doesn't know.</summary>
        internal Action<string> UnknownField { get; set; }

        /// <summary>Connected, and <see cref="HelloPush"/> came: requests can be sent.</summary>
        public bool IsOpen
        {
            get { lock (gate) return conn != null && conn.Open && !conn.Ended; }
        }

        /// <summary>The number of the connection now (1 for the first); a new one after every reconnect.</summary>
        public int ConnectionNumber
        {
            get { lock (gate) return conn == null ? 0 : conn.Number; }
        }

        /// <summary>Connects, and connects again by the rules of csharp-client.md §5 until <see cref="Stop"/>. Again after a stop.</summary>
        public void Start()
        {
            if (api.Options.GameDataVersion < 1) throw new InvalidOperationException("TanioOptions.GameDataVersion is needed for the lobby");
            CancellationTokenSource mine;
            lock (gate)
            {
                if (disposed) throw new ObjectDisposedException("LobbyConnection");
                if (started && !stopped) return;
                started = true;
                stopped = false;
                failures = 0;
                mine = run = new CancellationTokenSource();
            }
            Task.Run(() => RunSafely(mine));
        }

        /// <summary>Closes the socket (1000) and doesn't connect again; <see cref="LobbyStopped"/> follows. At logout.</summary>
        public void Stop()
        {
            StopFor(LobbyStopReason.Stopped, 1000, "stopped by the game", null);
        }

        /// <summary>
        /// Hands out what came, in order: pushes, <see cref="LobbyReconnecting"/>, <see cref="LobbyStopped"/>; the tasks of the requests
        /// end here too, in their place. Returns how many messages <paramref name="handle"/> got.
        /// </summary>
        public int Poll(Action<LobbyMessage> handle)
        {
            if (handle == null) throw new ArgumentNullException("handle");
            Tick(NowMs());
            int count = 0;
            int left;
            lock (gate) left = queue.Count; // only these: a task's continuation that runs here and queues again waits for the next Poll
            for (; left > 0; left--)
            {
                Item item;
                lock (gate)
                {
                    if (queue.Count == 0) break;
                    item = queue.Dequeue();
                }
                if (item.Answer != null)
                {
                    if (item.Error != null) item.Answer.TrySetException(item.Error);
                    else item.Answer.TrySetResult(item.Result);
                    continue;
                }
                count++;
                handle(item.Message);
            }
            return count;
        }

        /// <summary>Stops; nothing more is handed out, and the requests still waiting fail at once.</summary>
        public void Dispose()
        {
            lock (gate)
            {
                if (disposed) return;
            }
            StopFor(LobbyStopReason.Stopped, 1000, "disposed", null);
            List<Item> left;
            lock (gate)
            {
                disposed = true;
                left = new List<Item>(queue);
                queue.Clear();
            }
            foreach (Item item in left)
            {
                if (item.Answer != null) item.Answer.TrySetException(item.Error ?? new ObjectDisposedException("LobbyConnection"));
            }
        }

        // ---- the requests (lobby.md §3) ----

        /// <summary><c>presence.set</c>: <see cref="PresenceStatus.Away"/> when the app goes to the background, Online when it's back.</summary>
        /// <remarks>AWAY is sent again after every reconnect (a new socket is ONLINE for the lobby).</remarks>
        public Task PresenceSetAsync(string status)
        {
            lock (gate) presence = status;
            return Request("presence.set", w => w.Name("status").String(status));
        }

        /// <summary><c>chat.quick</c>: a phrase of the catalog to <see cref="LobbyTo"/>.</summary>
        public Task ChatQuickAsync(string to, int phraseId)
        {
            return Request("chat.quick", w => w.Name("to").String(to).Name("phraseId").Long(phraseId));
        }

        /// <summary><c>emote.send</c>: an emote of the catalog to <see cref="LobbyTo"/>.</summary>
        public Task EmoteAsync(string to, int emoteId)
        {
            return Request("emote.send", w => w.Name("to").String(to).Name("emoteId").Long(emoteId));
        }

        /// <summary><c>party.invite</c>: returns the invite id (60 s; the other gets <see cref="PartyInvitedPush"/>).</summary>
        public async Task<long> PartyInviteAsync(long accountId)
        {
            JsonValue d = await Request("party.invite", w => w.Name("accountId").Long(accountId)).ConfigureAwait(false);
            return d["inviteId"].AsLong();
        }

        public Task PartyAcceptAsync(long inviteId)
        {
            return Request("party.accept", w => w.Name("inviteId").Long(inviteId));
        }

        public Task PartyDeclineAsync(long inviteId)
        {
            return Request("party.decline", w => w.Name("inviteId").Long(inviteId));
        }

        public Task PartyLeaveAsync()
        {
            return Request("party.leave", null);
        }

        public Task PartyKickAsync(long accountId)
        {
            return Request("party.kick", w => w.Name("accountId").Long(accountId));
        }

        public Task PartyPromoteAsync(long accountId)
        {
            return Request("party.promote", w => w.Name("accountId").Long(accountId));
        }

        /// <summary>
        /// <c>party.play</c> (the leader): every member gets <see cref="MatchFoundPush"/>, before this task ends. PARTY_NOT_READY has
        /// the members who aren't ready in <c>Details["accountIds"]</c>.
        /// </summary>
        public Task PartyPlayAsync(string mode)
        {
            return Request("party.play", w => w.Name("mode").String(mode));
        }

        /// <summary><c>guild.broadcast</c> of a phrase (the leader and the vices).</summary>
        public Task GuildBroadcastPhraseAsync(int phraseId)
        {
            return Request("guild.broadcast", w => w.Name("phraseId").Long(phraseId));
        }

        /// <summary><c>guild.broadcast</c> of an emote (the leader and the vices).</summary>
        public Task GuildBroadcastEmoteAsync(int emoteId)
        {
            return Request("guild.broadcast", w => w.Name("emoteId").Long(emoteId));
        }

        public Task SquadOpenAsync(int size)
        {
            return Request("squad.open", w => w.Name("size").Long(size));
        }

        public Task SquadJoinAsync()
        {
            return Request("squad.join", null);
        }

        public Task SquadLeaveAsync()
        {
            return Request("squad.leave", null);
        }

        public Task SquadKickAsync(long accountId)
        {
            return Request("squad.kick", w => w.Name("accountId").Long(accountId));
        }

        public Task SquadReadyAsync(bool ready)
        {
            return Request("squad.ready", w => w.Name("ready").Bool(ready));
        }

        public Task SquadCloseAsync()
        {
            return Request("squad.close", null);
        }

        /// <summary><c>squad.queue</c> (the opener): GUILD_WAR (null: the default) or GUILD_CLASH.</summary>
        public Task SquadQueueAsync(string mode = null)
        {
            return Request("squad.queue", mode == null ? (Action<JsonWriter>)null : w => w.Name("mode").String(mode));
        }

        public Task SquadUnqueueAsync()
        {
            return Request("squad.unqueue", null);
        }

        /// <summary><c>squad.accept</c> (the opener): starts a challenge to my guild now.</summary>
        public Task SquadAcceptAsync(long challengeId)
        {
            return Request("squad.accept", w => w.Name("challengeId").Long(challengeId));
        }

        /// <summary>Any request, for a type this client doesn't have a method for: <paramref name="writeData"/> writes the properties of <c>d</c>.</summary>
        public Task<JsonValue> SendAsync(string type, Action<JsonWriter> writeData)
        {
            if (string.IsNullOrEmpty(type)) throw new ArgumentException("a type is needed", "type");
            return Request(type, writeData);
        }

        // ---- inside ----

        struct Item
        {
            public LobbyMessage Message;
            public TaskCompletionSource<JsonValue> Answer;
            public JsonValue Result;
            public Exception Error;
        }

        sealed class Pending
        {
            /// <summary>Null for the library's own requests (auth, the presence again): their answers aren't handed out.</summary>
            public TaskCompletionSource<JsonValue> Answer;
            public string Type;
            public long SentMs;
        }

        /// <summary>One socket. Whatever a connection reports after it ended, or after a newer one began, is dropped.</summary>
        sealed class Conn
        {
            public int Number;
            public IWebSocket Socket;
            public string Token;
            public long AccountId;
            public bool Connected;
            public long ConnectedMs;
            public bool Open;
            public bool Ended;
            public bool AccountChanged;
            public bool NotPolled;
            public int EndStatus;
            public string EndText;
            public int CloseWith = -1;
            public long LastPingMs;
            public long WaitingSinceMs;
            public readonly Queue<string> Sends = new Queue<string>();
            public readonly SemaphoreSlim Signal = new SemaphoreSlim(0);
            public readonly Dictionary<long, Pending> Pending = new Dictionary<long, Pending>();
            public readonly TaskCompletionSource<bool> Done = new TaskCompletionSource<bool>(TaskCreationOptions.RunContinuationsAsynchronously);
            public readonly TaskCompletionSource<bool> Received = new TaskCompletionSource<bool>(TaskCreationOptions.RunContinuationsAsynchronously);
        }

        Task<JsonValue> Request(string type, Action<JsonWriter> writeData)
        {
            var answer = new TaskCompletionSource<JsonValue>();
            long rid = Interlocked.Increment(ref nextRid);
            string text = Frame(type, rid, writeData); // the game's writeData: never under the lock
            Exception refused = null;
            bool now = false;
            Conn c;
            lock (gate)
            {
                c = conn;
                long ms = NowMs();
                if (c == null || !c.Open || c.Ended)
                {
                    refused = new TanioNetworkException("The lobby isn't connected (" + type + ")");
                }
                else if (Encoding.UTF8.GetByteCount(text) > MaxFrameBytes)
                {
                    refused = new ArgumentException("A lobby message of more than " + MaxFrameBytes + " bytes (" + type + ")");
                }
                else
                {
                    while (requestTimes.Count > 0 && ms - requestTimes.Peek() >= 1000) requestTimes.Dequeue();
                    if (requestTimes.Count >= MaxRequestsPerSecond)
                    {
                        refused = new TanioApiException(0, ErrorCodes.LOBBY_TOO_FAST, "more than " + MaxRequestsPerSecond
                            + " lobby requests in a second", null, null);
                    }
                }
                if (refused == null)
                {
                    requestTimes.Enqueue(ms);
                    c.Pending[rid] = new Pending { Answer = answer, Type = type, SentMs = ms };
                    c.Sends.Enqueue(text);
                }
                else if (disposed)
                {
                    now = true;
                }
                else
                {
                    queue.Enqueue(new Item { Answer = answer, Error = refused });
                }
            }
            if (now) answer.TrySetException(refused);
            else if (refused == null) c.Signal.Release();
            return answer.Task;
        }

        /// <summary>A request of the library itself; its answer only counts an error.</summary>
        void SendOwn(Conn c, string type, Action<JsonWriter> writeData)
        {
            long rid = Interlocked.Increment(ref nextRid);
            string text = Frame(type, rid, writeData);
            lock (gate)
            {
                if (c.Ended) return;
                c.Pending[rid] = new Pending { Type = type, SentMs = NowMs() };
                c.Sends.Enqueue(text);
            }
            c.Signal.Release();
        }

        static string Frame(string type, long rid, Action<JsonWriter> writeData)
        {
            var w = new JsonWriter();
            w.BeginObject().Name("t").String(type);
            if (rid > 0) w.Name("rid").Long(rid);
            if (writeData != null)
            {
                w.Name("d").BeginObject();
                writeData(w);
                w.EndObject();
            }
            w.EndObject();
            return w.ToString();
        }

        /// <summary>A fault of this library must not end the lobby for good: it is logged, and the run goes on after a wait.</summary>
        async Task RunSafely(CancellationTokenSource mine)
        {
            while (true)
            {
                try
                {
                    await RunAsync(mine).ConfigureAwait(false);
                    return;
                }
                catch (Exception e)
                {
                    TanioLog.Warn("Lobby: a fault of the client library, the lobby connects again: " + e);
                    if (!await Wait(Retry(mine, 0, "a fault of the client: " + e.Message, -1, false), mine.Token).ConfigureAwait(false)) return;
                }
            }
        }

        /// <summary>
        /// Connect, run, and by the end of each connection: connect again, or stop (§5). <paramref name="mine"/> is this run's: after
        /// Stop and Start an old run can't stop or disturb the new one.
        /// </summary>
        async Task RunAsync(CancellationTokenSource mine)
        {
            CancellationToken stop = mine.Token;
            bool refreshedForHandshake = false;
            while (!stop.IsCancellationRequested)
            {
                string token;
                try
                {
                    token = await api.FreshAccessTokenAsync(stop).ConfigureAwait(false);
                }
                catch (Exception e)
                {
                    if (!await AfterRefreshFailed(e, mine, true).ConfigureAwait(false)) return;
                    continue;
                }
                if (token == null)
                {
                    StopFor(LobbyStopReason.LoggedOut, 0, "nobody is logged in", mine);
                    return;
                }
                var c = new Conn { Token = token, AccountId = api.AccountId };
                lock (gate)
                {
                    if (run != mine || stop.IsCancellationRequested) return;
                    c.Number = ++numbers;
                    conn = c;
                }
                try
                {
                    c.Socket = newSocket();
                    await c.Socket.ConnectAsync(Url(token), ConnectTimeoutSeconds, stop).ConfigureAwait(false);
                }
                catch (Exception e)
                {
                    End(c, 0, "connect: " + e.Message, -1);
                    if (c.Socket != null) c.Socket.Dispose();
                    if (stop.IsCancellationRequested) return;
                    int status = HandshakeStatus(e);
                    if ((status == 401 || status == 403) && !refreshedForHandshake)
                    {
                        // once after a refresh that worked: a token the lobby doesn't take, or a card it hides (then the waits)
                        int refreshed = await Refresh(token, mine, true).ConfigureAwait(false);
                        if (refreshed < 0) return;
                        if (refreshed > 0) refreshedForHandshake = true;
                        continue;
                    }
                    if (status == 400) TanioLog.Warn("Lobby: the handshake answered 400, a bug of the client: " + e.Message);
                    if (!await Wait(Retry(mine, 0, "the handshake failed: " + e.Message, -1, false), stop).ConfigureAwait(false)) return;
                    continue;
                }
                refreshedForHandshake = false;
                lock (gate)
                {
                    c.Connected = true;
                    c.ConnectedMs = c.LastPingMs = NowMs();
                }
                Task receiving = ReceiveLoop(c);
                Task sending = SendLoop(c);
                await c.Done.Task.ConfigureAwait(false);
                Task teardown = TearDown(c, receiving, sending); // meanwhile: the game hears of the end at once
                if (stop.IsCancellationRequested) return;
                int closed = c.EndStatus;
                int wait;
                if (c.AccountChanged)
                {
                    wait = Retry(mine, 0, c.EndText, 0, false); // at once, with the new account's token
                }
                else if (c.NotPolled)
                {
                    wait = Retry(mine, 0, c.EndText, 0, false);
                    while (QueueCount() > 0) // the game polls again (the app came back): then the next connect
                    {
                        if (!await Wait(DrainCheckMs, stop).ConfigureAwait(false)) return;
                    }
                }
                else
                {
                    switch (closed)
                    {
                        case 4401: // the token expired: LobbyReconnecting at once, a new token, then connect (the next time in a row after a wait)
                            wait = Retry(mine, closed, c.EndText, -1, true);
                            int refreshed = await Refresh(c.Token, mine, false).ConfigureAwait(false);
                            if (refreshed < 0) return;
                            if (refreshed == 0) continue; // the refresh failed, and its wait is over
                            break;
                        case 4403: // banned or deleted: to the login (lobby.md §2)
                            StopFor(LobbyStopReason.LoggedOut, closed, "banned or deleted: " + c.EndText, mine);
                            api.AccountClosed(c.AccountId);
                            return;
                        case 4409:
                            StopFor(LobbyStopReason.Replaced, closed, "another socket of this account: " + c.EndText, mine);
                            return;
                        case 4410: // an admin
                            wait = Retry(mine, closed, c.EndText, 60000, false);
                            break;
                        default:
                            if (closed == 4400 || closed == 1009) TanioLog.Warn("Lobby: closed with " + closed + ", a bug of the client: " + c.EndText);
                            wait = Retry(mine, closed, c.EndText, -1, false);
                            break;
                    }
                }
                if (!await Wait(wait, stop).ConfigureAwait(false)) return;
            }
        }

        int QueueCount()
        {
            lock (gate) return queue.Count;
        }

        /// <summary>The end of an old socket: its Close (after a send that waits, up to 3 s), then abort.</summary>
        static async Task TearDown(Conn c, Task receiving, Task sending)
        {
            await Task.WhenAny(Task.WhenAll(receiving, sending), Task.Delay(3000)).ConfigureAwait(false);
            c.Socket.Abort();
            c.Socket.Dispose();
        }

        /// <summary>A refresh for the lobby: 1 done, 0 failed (and its wait is over), −1 the lobby stopped.</summary>
        async Task<int> Refresh(string usedToken, CancellationTokenSource mine, bool announce)
        {
            try
            {
                await api.RefreshAsync(usedToken, mine.Token).ConfigureAwait(false);
                return 1;
            }
            catch (Exception e)
            {
                return await AfterRefreshFailed(e, mine, announce).ConfigureAwait(false) ? 0 : -1;
            }
        }

        /// <summary>
        /// Stops, or waits before the next try; false if the lobby stopped. Not <paramref name="announce"/>: a LobbyReconnecting
        /// came already for this failure, so no other one, and the count of failures stays.
        /// </summary>
        async Task<bool> AfterRefreshFailed(Exception e, CancellationTokenSource mine, bool announce)
        {
            if (mine.IsCancellationRequested) return false; // a cancel that isn't ours is a failure like others
            var refused = e as TanioApiException;
            string code = refused == null ? null : refused.Code;
            if (code == ErrorCodes.AUTH_REFRESH_INVALID || code == ErrorCodes.AUTH_REQUIRED)
            {
                StopFor(LobbyStopReason.LoggedOut, 0, "the refresh was refused: " + e.Message, mine);
                return false;
            }
            if (code == ErrorCodes.CLIENT_TOO_OLD)
            {
                StopFor(LobbyStopReason.UpdateNeeded, 0, e.Message, mine);
                return false;
            }
            int fixedMs = code == ErrorCodes.MAINTENANCE ? 60000 : -1;
            int wait;
            if (announce)
            {
                wait = Retry(mine, 0, "the refresh failed: " + e.Message, fixedMs, false);
            }
            else
            {
                lock (gate) wait = fixedMs >= 0 ? fixedMs : RetryDelayMs(Math.Max(1, failures));
            }
            return await Wait(wait, mine.Token).ConfigureAwait(false);
        }

        /// <summary>
        /// Queues LobbyReconnecting and returns its wait: <paramref name="fixedMs"/> if 0 or more, else by the failures in a row
        /// (2-5 s, then longer up to a minute; the first at once if <paramref name="firstAtOnce"/>). A hello resets the count.
        /// </summary>
        int Retry(CancellationTokenSource mine, int closeStatus, string text, int fixedMs, bool firstAtOnce)
        {
            lock (gate)
            {
                failures++;
                int wait = fixedMs >= 0 ? fixedMs : firstAtOnce && failures == 1 ? 0 : RetryDelayMs(failures);
                if (run == mine && !stopped && !disposed)
                {
                    queue.Enqueue(new Item { Message = new LobbyReconnecting { CloseStatus = closeStatus, Text = text, RetryInMs = wait } });
                }
                return wait;
            }
        }

        int DefaultRetryDelay(int failuresInRow)
        {
            lock (random)
            {
                if (failuresInRow <= 1) return 2000 + random.Next(3000); // 2-5 s: not every phone at once after a restart of the lobby
                int wait = 2000 << Math.Min(failuresInRow - 1, 5);
                return Math.Min(60000, wait) + random.Next(1000);
            }
        }

        static async Task<bool> Wait(int ms, CancellationToken stop)
        {
            try
            {
                if (ms > 0) await Task.Delay(ms, stop).ConfigureAwait(false);
                return !stop.IsCancellationRequested;
            }
            catch (OperationCanceledException)
            {
                return false;
            }
        }

        string Url(string token)
        {
            TanioOptions o = api.Options;
            return o.SocketUrl(Path) + "?access_token=" + Uri.EscapeDataString(token) + "&game_data=" + ApiRequest.Part(o.GameDataVersion)
                + "&client=" + Uri.EscapeDataString(o.ClientVersion ?? "");
        }

        /// <summary>
        /// The HTTP status of a refused handshake. ClientWebSocket of .NET Standard 2.0 has it only in the text of its error:
        /// "The server returned status code '401' when status code '101' was expected." 0 if none is found.
        /// </summary>
        internal static int HandshakeStatus(Exception e)
        {
            for (Exception x = e; x != null; x = x.InnerException)
            {
                Match m = HandshakeCode.Match(x.Message ?? "");
                if (!m.Success) continue;
                for (int g = 1; g < m.Groups.Count; g++)
                {
                    if (m.Groups[g].Success) return int.Parse(m.Groups[g].Value, System.Globalization.CultureInfo.InvariantCulture);
                }
            }
            return 0;
        }

        async Task ReceiveLoop(Conn c)
        {
            try
            {
                while (true)
                {
                    SocketMessage m = await c.Socket.ReceiveAsync(CancellationToken.None).ConfigureAwait(false);
                    if (m.Kind == SocketMessageKind.Close)
                    {
                        End(c, m.CloseStatus, "closed by the lobby: " + m.CloseStatus + " " + m.CloseReason, ValidStatus(m.CloseStatus));
                        return;
                    }
                    if (m.Kind != SocketMessageKind.Text)
                    {
                        TanioLog.Warn("Lobby: a binary frame, left out");
                        continue;
                    }
                    Received(c, Encoding.UTF8.GetString(m.Data, 0, m.Count));
                }
            }
            catch (Exception e)
            {
                End(c, 0, "lost: " + e.Message, -1);
            }
            finally
            {
                c.Received.TrySetResult(true);
            }
        }

        /// <summary>One frame of the lobby: an answer, a pong, or a push.</summary>
        void Received(Conn c, string text)
        {
            JsonValue frame;
            try
            {
                frame = JsonValue.Parse(text);
            }
            catch (JsonException e)
            {
                TanioLog.Warn("Lobby: a frame that isn't JSON, left out: " + e.Message);
                return;
            }
            string type = frame["t"].AsString() ?? "";
            JsonValue d = frame["d"];
            lock (gate)
            {
                if (c.Ended) return;
                c.WaitingSinceMs = 0; // anything heard: the socket lives
            }
            if (type == "pong") return;
            if (type == "ok" || type == "error")
            {
                Answer(c, type == "ok", frame["rid"].IsNull ? 0 : frame["rid"].AsLong(), d);
                return;
            }
            LobbyMessage m;
            try
            {
                Action<string> unknown = UnknownField;
                m = LobbyPushes.Read(type, d, unknown == null ? (Action<string>)null : name => unknown(type + ": " + name));
            }
            catch (Exception e)
            {
                TanioLog.Warn("Lobby: " + type + " doesn't fit this client (" + e.Message + "), handed out as UnknownPush");
                m = new UnknownPush { Type = type, Data = d };
            }
            bool hello = type == "hello"; // by its type: a hello that doesn't fit this client still opens the connection
            int waiting;
            lock (gate)
            {
                if (disposed || stopped || c.Ended || conn != c) return;
                if (hello)
                {
                    c.Open = true;
                    failures = 0;
                }
                queue.Enqueue(new Item { Message = m });
                waiting = queue.Count;
                if (waiting >= MaxWaitingMessages) c.NotPolled = true;
            }
            if (waiting >= MaxWaitingMessages)
            {
                End(c, 0, "the game didn't poll: " + waiting + " messages wait", 1000);
                return;
            }
            if (!hello) return;
            SyncToken(c); // a refresh during the connect: the socket learns the new token at once
            string away;
            lock (gate) away = presence;
            if (away == PresenceStatus.Away) SendOwn(c, "presence.set", w => w.Name("status").String(PresenceStatus.Away));
        }

        void Answer(Conn c, bool ok, long rid, JsonValue d)
        {
            lock (gate)
            {
                Pending p;
                if (!c.Pending.TryGetValue(rid, out p))
                {
                    if (!ok) TanioLog.Warn("Lobby: an error without a request: " + d.ToJson());
                    return;
                }
                c.Pending.Remove(rid);
                if (p.Answer == null)
                {
                    if (!ok)
                    {
                        internalErrors++;
                        TanioLog.Warn("Lobby: " + p.Type + " was refused: " + d.ToJson());
                    }
                    return;
                }
                Item item = new Item { Answer = p.Answer, Result = ok ? d : null };
                if (!ok) item.Error = new TanioApiException(0, d["code"].AsString() ?? "", d["message"].AsString() ?? "", null, d);
                if (!disposed) queue.Enqueue(item);
            }
        }

        async Task SendLoop(Conn c)
        {
            try
            {
                while (true)
                {
                    // the timers run here too, so the ping goes out while the game doesn't poll (Android in the background)
                    if (!await c.Signal.WaitAsync(TimerEveryMs).ConfigureAwait(false)) Timers(c, NowMs());
                    string text;
                    lock (gate)
                    {
                        if (c.Ended) break;
                        if (c.Sends.Count == 0) continue;
                        text = c.Sends.Dequeue();
                    }
                    byte[] bytes = Encoding.UTF8.GetBytes(text);
                    await c.Socket.SendAsync(new ArraySegment<byte>(bytes), true, CancellationToken.None).ConfigureAwait(false);
                }
                int closeWith;
                lock (gate) closeWith = c.CloseWith;
                if (closeWith < 0) return;
                using (var timeout = new CancellationTokenSource(2000))
                {
                    await c.Socket.CloseOutputAsync(closeWith, "", timeout.Token).ConfigureAwait(false);
                }
                await Task.WhenAny(c.Received.Task, Task.Delay(2000)).ConfigureAwait(false); // the lobby's answer to our Close
            }
            catch (Exception e)
            {
                End(c, 0, "send: " + e.Message, -1);
            }
        }

        /// <summary>
        /// Ends a connection once: its requests fail, the send task stops (and sends a Close with <paramref name="closeWith"/>, or
        /// the socket is aborted for -1), and the run loop goes on.
        /// </summary>
        void End(Conn c, int status, string text, int closeWith)
        {
            List<TaskCompletionSource<JsonValue>> failNow;
            lock (gate)
            {
                if (!EndLocked(c, status, text, closeWith, out failNow)) return;
            }
            AfterEnd(c, closeWith, failNow, text);
        }

        /// <summary>The bookkeeping of <see cref="End"/>, under the lock; false if it had ended already.</summary>
        bool EndLocked(Conn c, int status, string text, int closeWith, out List<TaskCompletionSource<JsonValue>> failNow)
        {
            failNow = null;
            if (c.Ended) return false;
            c.Ended = true;
            c.EndStatus = status;
            c.EndText = text;
            c.CloseWith = closeWith;
            if (conn == c) conn = null;
            foreach (Pending p in c.Pending.Values)
            {
                if (p.Answer == null) continue;
                if (disposed)
                {
                    if (failNow == null) failNow = new List<TaskCompletionSource<JsonValue>>();
                    failNow.Add(p.Answer);
                }
                else
                {
                    queue.Enqueue(new Item { Answer = p.Answer, Error = Ended(p.Type, text) });
                }
            }
            c.Pending.Clear();
            return true;
        }

        static TanioNetworkException Ended(string type, string text)
        {
            return new TanioNetworkException("The lobby connection ended before the answer to " + type + " (" + text + ")");
        }

        /// <summary>What <see cref="End"/> does outside the lock: no game code runs under it.</summary>
        void AfterEnd(Conn c, int closeWith, List<TaskCompletionSource<JsonValue>> failNow, string text)
        {
            if (failNow != null)
            {
                foreach (TaskCompletionSource<JsonValue> answer in failNow) answer.TrySetException(Ended("a request", text));
            }
            c.Signal.Release();
            if (closeWith < 0 && c.Socket != null) c.Socket.Abort();
            c.Done.TrySetResult(true);
        }

        /// <summary>The close status to send back: the lobby's own, else 1000.</summary>
        static int ValidStatus(int status)
        {
            return status == 1000 || (status >= 3000 && status <= 4999) ? status : 1000;
        }

        /// <summary>
        /// Stops for good: under one lock the connection ends, its requests fail and LobbyStopped is queued after them, so a Start
        /// that races it can't get a stale LobbyStopped. <paramref name="onlyFor"/>: a run that stops itself, only while it is the
        /// run of now.
        /// </summary>
        void StopFor(LobbyStopReason reason, int status, string text, CancellationTokenSource onlyFor)
        {
            Conn c;
            CancellationTokenSource mine;
            bool ended = false;
            int closeWith = -1;
            List<TaskCompletionSource<JsonValue>> failNow = null;
            lock (gate)
            {
                if (!started || stopped || disposed) return;
                if (onlyFor != null && onlyFor != run) return;
                stopped = true;
                c = conn;
                mine = run;
                if (c != null)
                {
                    closeWith = c.Connected ? 1000 : -1;
                    ended = EndLocked(c, status, text, closeWith, out failNow);
                }
                queue.Enqueue(new Item { Message = new LobbyStopped { Reason = reason, CloseStatus = status, Text = text } });
            }
            mine.Cancel();
            if (ended) AfterEnd(c, closeWith, failNow, text);
        }

        /// <summary>The timers in <see cref="Poll"/>: logged out, another account, the token, and those of <see cref="Timers"/>.</summary>
        void Tick(long now)
        {
            Conn c;
            lock (gate)
            {
                if (!started || stopped || disposed) return;
                c = conn;
            }
            if (!api.IsLoggedIn)
            {
                StopFor(LobbyStopReason.LoggedOut, 0, "logged out", null);
                return;
            }
            if (c == null) return;
            Timers(c, now);
            bool open;
            lock (gate) open = c.Open && !c.Ended;
            if (!open) return;
            if (api.AccountId != c.AccountId)
            {
                // a login of another account without a logout: this socket is the old one's (its pushes, its auth)
                lock (gate) c.AccountChanged = true;
                End(c, 0, "another account logged in", 1000);
                return;
            }
            SyncToken(c);
            if (now - lastRefreshMs >= 30000)
            {
                lastRefreshMs = now; // a refresh 2 minutes before the end, so the socket never gets 4401
                api.FreshAccessTokenAsync().ContinueWith(t => { var ignored = t.Exception; }, TaskContinuationOptions.OnlyOnFaulted);
            }
        }

        /// <summary>
        /// The ping, a dead socket, no hello, late answers: from <see cref="Poll"/> and from the send task. A pause of both (a frozen
        /// app) doesn't count: the frames may wait in the network.
        /// </summary>
        void Timers(Conn c, long now)
        {
            string dead = null;
            bool ping = false;
            lock (gate)
            {
                long gap = now - lastTimerMs;
                lastTimerMs = now;
                if (c.Ended || !c.Connected) return;
                if (gap > FrozenAfterMs && gap < long.MaxValue / 4)
                {
                    if (c.WaitingSinceMs != 0) c.WaitingSinceMs = Math.Min(c.WaitingSinceMs + gap, now);
                    c.LastPingMs = Math.Min(c.LastPingMs + gap, now);
                    c.ConnectedMs = Math.Min(c.ConnectedMs + gap, now);
                    foreach (Pending p in c.Pending.Values) p.SentMs = Math.Min(p.SentMs + gap, now);
                }
                if (!c.Open && now - c.ConnectedMs >= ConnectTimeoutSeconds * 1000L)
                {
                    dead = "no hello in " + ConnectTimeoutSeconds + " s";
                }
                else if (c.WaitingSinceMs != 0 && now - c.WaitingSinceMs >= DeadAfterMs)
                {
                    dead = "nothing heard for " + (now - c.WaitingSinceMs) + " ms after a ping";
                }
                else
                {
                    foreach (Pending p in c.Pending.Values)
                    {
                        if (now - p.SentMs >= AnswerTimeoutMs)
                        {
                            dead = "no answer to " + p.Type + " in " + AnswerTimeoutMs + " ms";
                            break;
                        }
                    }
                }
                if (dead == null && PingEveryMs > 0 && now - c.LastPingMs >= PingEveryMs)
                {
                    c.LastPingMs = now;
                    if (c.WaitingSinceMs == 0) c.WaitingSinceMs = now;
                    c.Sends.Enqueue("{\"t\":\"ping\"}");
                    ping = true;
                }
            }
            if (dead != null) End(c, 0, dead, -1);
            else if (ping) c.Signal.Release();
        }

        /// <summary>After a refresh, the socket gets the new access token of the same account (lobby.md §2, step 6).</summary>
        void SyncToken(Conn c)
        {
            string token = api.AccessToken;
            if (token == null || api.AccountId != c.AccountId) return;
            lock (gate)
            {
                if (token == c.Token || !c.Open || c.Ended) return;
                c.Token = token;
            }
            SendOwn(c, "auth", w => w.Name("accessToken").String(token));
        }
    }
}
