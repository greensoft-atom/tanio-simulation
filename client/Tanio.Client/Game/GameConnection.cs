using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Threading;
using System.Threading.Tasks;
using Tanio.Client.Api;
using Tanio.Client.Net;

namespace Tanio.Client.Game
{
    /// <summary>Why a game connection ended (<see cref="GameClosed"/>).</summary>
    public enum GameCloseReason
    {
        /// <summary>The server didn't take the connection: see RefusedCode (Version: update the app; the others: /play again).</summary>
        Refused,
        /// <summary>The server ended it: see KickReason.</summary>
        Kicked,
        /// <summary>After <see cref="GameConnection.Leave"/>.</summary>
        Left,
        /// <summary>
        /// No connection, a broken one, no packet for 3 s, or the game didn't poll for a long time. The tank stays 30 s in the
        /// room: POST /play again takes it over.
        /// </summary>
        Lost,
        /// <summary>A packet of the server broke the protocol (a bug): log it and go back to the menu.</summary>
        ProtocolError,
    }

    /// <summary>
    /// The end of a game connection: the last message that <see cref="GameConnection.Poll"/> hands out, after every message
    /// before it. Made by the library, never on the wire.
    /// </summary>
    public sealed class GameClosed : ServerMessage
    {
        public GameCloseReason Reason;
        /// <summary>With Refused: the code, from the message or else from the close status 4000 + code.</summary>
        public RefusedCode RefusedCode;
        /// <summary>With Kicked: the reason, from the message or else from the close status 4100 + reason.</summary>
        public KickReason KickReason;
        /// <summary>The WebSocket close status of the server; 0 without one.</summary>
        public int CloseStatus;
        /// <summary>The text of Refused or Kick, or what went wrong (for the log, not for the player).</summary>
        public string Text = "";

        /// <summary>0: not a type of the protocol.</summary>
        public override byte Type { get { return 0; } }

        internal override void Read(PacketReader r)
        {
            throw new InvalidOperationException("GameClosed is not on the wire");
        }

        internal override void Write(PacketWriter w)
        {
            throw new InvalidOperationException("GameClosed is not on the wire");
        }

        public override string ToString()
        {
            string detail = Reason == GameCloseReason.Refused ? " " + RefusedCode : Reason == GameCloseReason.Kicked ? " " + KickReason : "";
            return "GameClosed " + Reason + detail + " (status " + CloseStatus + ") " + Text;
        }
    }

    /// <summary>
    /// One connection to a game-server (docs/backend/csharp-client.md §6, game-protocol.md): Hello, then the packets of the
    /// server as messages through <see cref="Poll"/>, in order, with GameClosed last. Call Poll first in every Update, then
    /// <see cref="SendInput(sbyte, sbyte, ushort, byte)"/> once per step of a <see cref="StepClock"/>. One connection per room
    /// visit: after GameClosed make a new one (with a new ticket of POST /play). Dispose it in OnDestroy.
    /// </summary>
    /// <remarks>
    /// TankUpdate: the library keeps the last position sent for each tank, so every TankChange with a move has the bit Move and
    /// the absolute X and Z (a small move too). A TankUpdate of a tank that the view doesn't have is left out and asks for a
    /// Resync. SelfState: the parts that a message didn't send have the values of the one before, so every field is the state of
    /// now; Mask says what changed. Poll, SendInput and Leave are for the main thread; Send and RequestResync from any thread.
    /// </remarks>
    public sealed class GameConnection : IDisposable
    {
        /// <summary>The time a connect may take.</summary>
        public int ConnectTimeoutSeconds = 10;
        /// <summary>No packet for so long (the server sends 20 per second): the connection is lost.</summary>
        public int DeadAfterMs = 3000;
        /// <summary>After Leave, the server's close is awaited so long.</summary>
        public int LeaveTimeoutMs = 3000;
        /// <summary>A Ping this often, the first right after Welcome, for <see cref="RoundTripMs"/> (the server takes 2 per second); 0: none.</summary>
        public int PingEveryMs = 2000;
        /// <summary>The packets that may wait for Poll (10 s): more, and the connection is lost, as a dropped one would break the view.</summary>
        public int MaxWaitingPackets = 200;
        /// <summary>The packets that may wait to be sent (3 s of inputs): more, and the network takes no data, so it is lost.</summary>
        public int MaxWaitingSends = 60;

        const int ResyncEveryMs = 5000;
        static readonly Stopwatch Watch = Stopwatch.StartNew();

        readonly TanioOptions options;
        readonly Func<IWebSocket> newSocket;
        readonly CancellationTokenSource stop = new CancellationTokenSource();
        readonly object gate = new object();
        readonly Queue<List<ServerMessage>> packets = new Queue<List<ServerMessage>>();
        readonly Queue<byte[]> sends = new Queue<byte[]>();
        readonly SemaphoreSlim sendSignal = new SemaphoreSlim(0);
        readonly PacketWriter writer = new PacketWriter();

        // the view of the receive task
        readonly bool[] known = new bool[256];
        readonly short[] lastX = new short[256];
        readonly short[] lastZ = new short[256];
        Refused refused;
        Kick kick;
        SelfState self;

        // shared, under gate
        IWebSocket socket;
        bool started;
        bool connected;
        bool disposed;
        GameClosed closed;
        bool closedHandedOut;
        bool leaveSent;
        int answerStatus = -1;
        long lastPacketMs;
        long lastPollMs;
        long lastResyncMs = long.MinValue / 2;

        // the main thread's
        readonly Queue<ServerMessage> ready = new Queue<ServerMessage>();
        ushort seq;
        ushort lastTick;
        long leaveAtMs;
        long lastPingMs = long.MinValue / 2;
        bool welcomed;
        int roundTripMs = -1;

        public GameConnection(TanioOptions options, Func<IWebSocket> newSocket = null)
        {
            if (options == null) throw new ArgumentNullException("options");
            this.options = options;
            this.newSocket = newSocket ?? (() => new SystemWebSocket());
            NowMs = () => Watch.ElapsedMilliseconds;
        }

        /// <summary>The time in ms; tests set it.</summary>
        internal Func<long> NowMs { get; set; }

        /// <summary>Whether the connection hasn't ended yet (GameClosed may still wait in Poll).</summary>
        public bool IsOpen
        {
            get { lock (gate) return started && closed == null; }
        }

        /// <summary>The time of the last Ping to its Pong in ms; −1 before the first.</summary>
        public int RoundTripMs { get { return roundTripMs; } }

        /// <summary>The seq that the next SendInput gets (0 at the start of every connection).</summary>
        public int NextSeq { get { return seq; } }

        /// <summary>
        /// Connects to ws(s)://&lt;BaseUrl host&gt;&lt;wsPath&gt; and sends Hello with the ticket of POST /api/v1/play. Welcome (or
        /// Refused) comes through Poll. Throws TanioNetworkException without a connection; Poll then gives GameClosed Lost too.
        /// </summary>
        public async Task ConnectAsync(string wsPath, string ticket, CancellationToken cancel = default(CancellationToken))
        {
            if (string.IsNullOrEmpty(wsPath)) throw new ArgumentException("wsPath of the play answer is needed");
            if (string.IsNullOrEmpty(ticket)) throw new ArgumentException("the ticket of the play answer is needed");
            var helloWriter = new PacketWriter(); // first: a ticket or a version too long throws before any socket
            helloWriter.Add(new ClientHello { Ticket = ticket, ClientVersion = options.ClientVersion });
            byte[] hello = helloWriter.ToArray();
            IWebSocket s;
            lock (gate)
            {
                if (started || disposed) throw new InvalidOperationException("a GameConnection connects once: make a new one");
                started = true;
                s = socket = newSocket();
            }
            try
            {
                await s.ConnectAsync(options.SocketUrl(wsPath), ConnectTimeoutSeconds, cancel).ConfigureAwait(false);
            }
            catch (Exception e)
            {
                End(new GameClosed { Reason = GameCloseReason.Lost, Text = e.Message });
                Quietly(s.Abort);
                throw;
            }
            lock (gate)
            {
                if (closed != null || disposed) // disposed during the connect
                {
                    Quietly(s.Abort);
                    return;
                }
                // Until now nothing was sent and no timer ran (the game polls during the connect): Hello is the first frame
                connected = true;
                lastPacketMs = lastPollMs = NowMs();
                sends.Enqueue(hello);
            }
            sendSignal.Release();
            Task receiving = ReceiveLoop(s);
            Task sending = SendLoop(s);
        }

        /// <summary>
        /// Hands every message that came since the last call to <paramref name="handle"/>, in order; GameClosed last, once.
        /// If the handler throws, the messages after it wait for the next Poll. Returns how many were handed out.
        /// </summary>
        public int Poll(Action<ServerMessage> handle)
        {
            if (handle == null) throw new ArgumentNullException("handle");
            long now = NowMs();
            CheckTimers(now);
            lock (gate)
            {
                while (packets.Count > 0)
                {
                    foreach (ServerMessage m in packets.Dequeue()) ready.Enqueue(m);
                }
                if (closed != null && !closedHandedOut && packets.Count == 0)
                {
                    ready.Enqueue(closed);
                    closedHandedOut = true;
                }
            }
            int count = 0;
            while (ready.Count > 0)
            {
                ServerMessage m = ready.Dequeue();
                Observe(m, now);
                count++;
                handle(m);
            }
            return count;
        }

        /// <summary>
        /// Sends the Input of one step (§8): move (−127 … 127 each, <see cref="GameUnits.MoveAxis"/>), aim (ang16), buttons
        /// (<see cref="GameProtocol.ButtonFire"/>). Returns its seq, for the prediction: SelfMotion is the state after Tick.ackSeq.
        /// −1 if nothing was sent (the connect isn't done, or the connection ended): then don't predict.
        /// </summary>
        public int SendInput(sbyte moveX, sbyte moveZ, ushort aim, byte buttons)
        {
            int number = seq;
            if (!SendNow(new ClientInput { Seq = (ushort)number, LastTick = lastTick, MoveX = moveX, MoveZ = moveZ, Aim = aim, Buttons = buttons }))
            {
                return -1;
            }
            seq = unchecked((ushort)(seq + 1));
            return number;
        }

        /// <summary>The same with game values: a stick of −1 … 1 per axis, the aim in degrees (clockwise from +z), fire.</summary>
        public int SendInput(float moveX, float moveZ, float aimDegrees, bool fire)
        {
            return SendInput(GameUnits.MoveAxis(moveX), GameUnits.MoveAxis(moveZ), GameUnits.DegreesToAng16(aimDegrees), fire ? GameProtocol.ButtonFire : (byte)0);
        }

        /// <summary>
        /// Sends a command (ClientAddStat, ClientChooseClass, ClientRespawn, ClientUseItem, ClientQuickChat, …). False if the
        /// connection has ended. The server drops what isn't allowed now; SelfState tells the real state. ClientLeave is
        /// <see cref="Leave"/>; Hello, Input and Ping are the library's own and throw ArgumentException.
        /// </summary>
        public bool Send(ClientMessage message)
        {
            if (message == null) throw new ArgumentNullException("message");
            if (message is ClientLeave) return Leave();
            if (message is ClientHello || message is ClientInput || message is ClientPing)
            {
                throw new ArgumentException(message.GetType().Name + " is sent by the library: ConnectAsync sends Hello, SendInput the "
                    + "input, and the ping goes by itself");
            }
            return SendNow(message);
        }

        bool SendNow(ClientMessage message)
        {
            lock (gate)
            {
                if (!connected || closed != null || disposed) return false;
                writer.Clear();
                writer.Add(message);
                sends.Enqueue(writer.ToArray());
                if (sends.Count > MaxWaitingSends)
                {
                    EndLocked(new GameClosed { Reason = GameCloseReason.Lost, Text = "the network takes no data" });
                    return false;
                }
            }
            sendSignal.Release();
            return true;
        }

        /// <summary>
        /// Ends the life (LEFT) and the connection: GameClosed Left follows when the server has closed. False if it can't be sent:
        /// before the connect is done (then Dispose), after the end, or a second time.
        /// </summary>
        public bool Leave()
        {
            lock (gate)
            {
                if (leaveSent || !connected || closed != null || disposed) return false;
                leaveSent = true;
                leaveAtMs = NowMs();
            }
            return SendNow(new ClientLeave());
        }

        /// <summary>
        /// Asks for ViewReset and the full view, when the game found a shape or gem id it doesn't know (tanks: the library does it
        /// itself). At most once per 5 s; false if it was sooner.
        /// </summary>
        public bool RequestResync()
        {
            long now = NowMs();
            long before;
            lock (gate)
            {
                if (now - lastResyncMs < ResyncEveryMs) return false;
                before = lastResyncMs;
                lastResyncMs = now; // taken here, so two threads can't both send
            }
            if (SendNow(new ClientResync())) return true;
            lock (gate)
            {
                if (lastResyncMs == now) lastResyncMs = before; // not sent: the 5 s aren't used up
            }
            return false;
        }

        /// <summary>Closes the connection at once (no Leave: the tank stays 30 s). Poll gives nothing more.</summary>
        public void Dispose()
        {
            IWebSocket s;
            lock (gate)
            {
                if (disposed) return;
                disposed = true;
                if (closed == null) closed = new GameClosed { Reason = GameCloseReason.Lost, Text = "disposed" };
                closedHandedOut = true;
                packets.Clear();
                s = socket;
            }
            ready.Clear();
            stop.Cancel();
            sendSignal.Release();
            if (s != null)
            {
                Quietly(s.Abort);
                Quietly(s.Dispose);
            }
        }

        // ---- the main thread ----

        void CheckTimers(long now)
        {
            bool dead, leaveOver;
            lock (gate)
            {
                if (!connected || closed != null) return;
                if (now - lastPollMs > DeadAfterMs)
                {
                    // The game didn't poll (the app was in the background, iOS froze it): the packets may wait in the network,
                    // so the dead window starts again now
                    lastPacketMs = Math.Max(lastPacketMs, now);
                    if (leaveSent) leaveAtMs = Math.Max(leaveAtMs, now);
                }
                lastPollMs = now;
                dead = now - lastPacketMs > DeadAfterMs;
                leaveOver = leaveSent && now - leaveAtMs > LeaveTimeoutMs;
            }
            if (leaveOver) End(new GameClosed { Reason = GameCloseReason.Left, Text = "no close of the server after Leave" });
            else if (dead) End(new GameClosed { Reason = GameCloseReason.Lost, Text = "no packet for " + DeadAfterMs + " ms" });
            else if (PingEveryMs > 0 && welcomed && now - lastPingMs >= PingEveryMs)
            {
                lastPingMs = now;
                SendNow(new ClientPing { ClientTime = unchecked((uint)now) });
            }
        }

        void Observe(ServerMessage m, long now)
        {
            var tick = m as Tick;
            if (tick != null)
            {
                lastTick = unchecked((ushort)tick.Number);
                return;
            }
            var welcome = m as Welcome;
            if (welcome != null)
            {
                lastTick = unchecked((ushort)welcome.Tick);
                // the first Ping after Welcome: the server's Welcome packet carries no Pong, one sent with Hello would be lost
                welcomed = true;
                return;
            }
            var pong = m as Pong;
            if (pong != null) roundTripMs = (int)unchecked((uint)now - pong.ClientTime);
        }

        // ---- the receive and send tasks ----

        async Task ReceiveLoop(IWebSocket s)
        {
            try
            {
                while (true)
                {
                    SocketMessage frame = await s.ReceiveAsync(stop.Token).ConfigureAwait(false);
                    if (frame.Kind == SocketMessageKind.Close)
                    {
                        // The server's Close: nothing more is sent, and the send task answers it (ClientWebSocket doesn't
                        // answer by itself, and it takes one send at a time)
                        GameClosed end = FromClose(frame.CloseStatus, frame.CloseReason);
                        lock (gate)
                        {
                            EndLocked(end);
                            answerStatus = ValidStatus(frame.CloseStatus);
                        }
                        sendSignal.Release();
                        return;
                    }
                    if (frame.Kind == SocketMessageKind.Text) throw new GameProtocolException("a text frame");
                    var messages = new List<ServerMessage>();
                    GamePacket.ReadFromServer(frame.Data, 0, frame.Count, messages);
                    bool unknownTank = View(messages);
                    lock (gate)
                    {
                        if (closed != null) return;
                        lastPacketMs = NowMs();
                        if (packets.Count >= MaxWaitingPackets)
                        {
                            EndLocked(new GameClosed { Reason = GameCloseReason.Lost, Text = "the game didn't poll" });
                            break;
                        }
                        packets.Enqueue(messages);
                    }
                    if (unknownTank) RequestResync();
                }
            }
            catch (GameProtocolException e)
            {
                End(new GameClosed { Reason = GameCloseReason.ProtocolError, Text = e.Message });
            }
            catch (Exception e)
            {
                End(new GameClosed { Reason = GameCloseReason.Lost, Text = e.Message });
            }
            Quietly(s.Abort);
        }

        async Task SendLoop(IWebSocket s)
        {
            try
            {
                while (true)
                {
                    await sendSignal.WaitAsync(stop.Token).ConfigureAwait(false);
                    byte[] packet;
                    int answer;
                    lock (gate)
                    {
                        answer = answerStatus;
                        if (answer < 0 && (closed != null || sends.Count == 0)) return;
                        packet = answer < 0 ? sends.Dequeue() : null;
                    }
                    if (answer >= 0)
                    {
                        await AnswerClose(s, answer).ConfigureAwait(false);
                        return;
                    }
                    await s.SendAsync(new ArraySegment<byte>(packet), false, CancellationToken.None).ConfigureAwait(false); // Dispose aborts
                }
            }
            catch (OperationCanceledException)
            {
            }
            catch (Exception e)
            {
                End(new GameClosed { Reason = GameCloseReason.Lost, Text = e.Message });
                Quietly(s.Abort);
            }
        }

        async Task AnswerClose(IWebSocket s, int status)
        {
            try
            {
                using (var time = new CancellationTokenSource(2000))
                {
                    await s.CloseOutputAsync(status, "", time.Token).ConfigureAwait(false);
                }
            }
            catch (Exception)
            {
                // the server closes the TCP connection anyway after 3 s
            }
        }

        /// <summary>
        /// Keeps the last position of every tank in the view and makes TankUpdate positions absolute. Returns whether a TankUpdate
        /// named a tank that the view doesn't have (its change is left out).
        /// </summary>
        bool View(List<ServerMessage> messages)
        {
            bool unknown = false;
            foreach (ServerMessage m in messages)
            {
                switch (m.Type)
                {
                    case GameMessageType.ViewReset:
                        Array.Clear(known, 0, known.Length);
                        break;
                    case GameMessageType.TankEnter:
                        foreach (TankEntry t in ((TankEnter)m).Tanks)
                        {
                            known[t.Id] = true;
                            lastX[t.Id] = t.X;
                            lastZ[t.Id] = t.Z;
                        }
                        break;
                    case GameMessageType.TankLeave:
                        foreach (byte id in ((TankLeave)m).Ids) known[id] = false;
                        break;
                    case GameMessageType.TankUpdate:
                        unknown |= Absolute(((TankUpdate)m).Tanks);
                        break;
                    case GameMessageType.SelfState:
                        var state = (SelfState)m;
                        if (self != null) state.FillFrom(self);
                        self = state.Copy(); // the game may change the message it got
                        break;
                    case GameMessageType.Refused:
                        refused = (Refused)m;
                        break;
                    case GameMessageType.Kick:
                        kick = (Kick)m;
                        break;
                }
            }
            return unknown;
        }

        bool Absolute(List<TankChange> tanks)
        {
            bool unknown = false;
            int kept = 0;
            for (int i = 0; i < tanks.Count; i++)
            {
                TankChange t = tanks[i];
                if (!known[t.Id])
                {
                    unknown = true;
                    continue;
                }
                if (t.Has(TankChangeBits.SmallMove))
                {
                    t.X = unchecked((short)(lastX[t.Id] + t.Dx));
                    t.Z = unchecked((short)(lastZ[t.Id] + t.Dz));
                    t.Mask = (byte)((t.Mask & ~TankChangeBits.SmallMove) | TankChangeBits.Move); // never both (§6.1)
                }
                if (t.Has(TankChangeBits.Move))
                {
                    lastX[t.Id] = t.X;
                    lastZ[t.Id] = t.Z;
                }
                tanks[kept++] = t;
            }
            tanks.RemoveRange(kept, tanks.Count - kept);
            return unknown;
        }

        GameClosed FromClose(int status, string reason)
        {
            var end = new GameClosed { CloseStatus = status, Text = reason ?? "" };
            int code = status - GameProtocol.CloseRefusedBase;
            int kickCode = status - GameProtocol.CloseKickBase;
            if (refused != null || (code >= 1 && code < 100))
            {
                end.Reason = GameCloseReason.Refused;
                end.RefusedCode = refused != null ? refused.Code : (RefusedCode)code;
                if (refused != null) end.Text = refused.Text;
            }
            else if (kick != null || (kickCode >= 1 && kickCode < 100))
            {
                end.Reason = GameCloseReason.Kicked;
                end.KickReason = kick != null ? kick.Reason : (KickReason)kickCode;
                if (kick != null) end.Text = kick.Text;
            }
            else
            {
                bool left;
                lock (gate) left = leaveSent;
                end.Reason = left && status == GameProtocol.CloseLeave ? GameCloseReason.Left : GameCloseReason.Lost;
            }
            return end;
        }

        void End(GameClosed end)
        {
            lock (gate) EndLocked(end);
        }

        /// <summary>The first end counts; the tasks stop. Under gate.</summary>
        void EndLocked(GameClosed end)
        {
            if (closed != null) return;
            if (end.Reason == GameCloseReason.Lost && leaveSent)
            {
                // the player left: a broken network after Leave isn't a reason to take the tank over again (Lost says that)
                end.Reason = GameCloseReason.Left;
                end.Text = "after Leave: " + end.Text;
            }
            if (end.Reason != GameCloseReason.Refused && end.Reason != GameCloseReason.Kicked)
            {
                // the message came, the close didn't (yet): the message says more than "lost"
                if (refused != null)
                {
                    end.Reason = GameCloseReason.Refused;
                    end.RefusedCode = refused.Code;
                    end.Text = refused.Text;
                }
                else if (kick != null)
                {
                    end.Reason = GameCloseReason.Kicked;
                    end.KickReason = kick.Reason;
                    end.Text = kick.Text;
                }
            }
            closed = end;
            sends.Clear();
            sendSignal.Release();
            if (end.CloseStatus == 0 && socket != null)
            {
                IWebSocket s = socket;
                Task.Run(() => Quietly(s.Abort)); // our own end: no Close handshake to wait for
            }
        }

        static int ValidStatus(int status)
        {
            // 1005 and 1006 may not be sent; answer a close without a status with 1000
            return status == 1005 || status == 1006 || status < 1000 || status > 4999 ? 1000 : status;
        }

        static void Quietly(Action action)
        {
            try
            {
                action();
            }
            catch (Exception)
            {
                // closing what is broken already
            }
        }
    }
}
