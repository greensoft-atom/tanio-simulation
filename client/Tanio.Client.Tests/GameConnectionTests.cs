using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading.Tasks;
using Tanio.Client.Api;
using Tanio.Client.Game;
using Tanio.Client.Net;

namespace Tanio.Client.Tests
{
    /// <summary>The game connection against a fake socket (csharp-client.md §6 and §8), and the step clock.</summary>
    public static class GameConnectionTests
    {
        public static void Add(List<TestCase> tests)
        {
            tests.Add(new TestCase { Name = "game: Hello first, the messages in order, seq and lastTick of the inputs", Run = HelloAndOrder });
            tests.Add(new TestCase { Name = "game: TankUpdate positions become absolute; an unknown tank asks for Resync, at most every 5 s", Run = Deltas });
            tests.Add(new TestCase { Name = "game: every SelfState has the state of now: the parts not sent come from the one before", Run = SelfStates });
            tests.Add(new TestCase { Name = "game: polls during the connect: nothing sent, no timer, Hello first; a long version throws", Run = Connecting });
            tests.Add(new TestCase { Name = "game: a frozen app (no Poll for seconds) isn't a lost connection; a dead one still is", Run = Frozen });
            tests.Add(new TestCase { Name = "game: the close of the server: Refused, Kick, Leave, lost, answered with a Close", Run = Closes });
            tests.Add(new TestCase { Name = "game: no packet for 3 s, a broken packet, a text frame end the connection", Run = Dead });
            tests.Add(new TestCase { Name = "game: a game that doesn't poll or a network that takes nothing ends it as lost", Run = Full });
            tests.Add(new TestCase { Name = "game: a handler that throws loses no message; Ping and the round trip", Run = HandlerAndPing });
            tests.Add(new TestCase { Name = "game: Leave without a close or after a broken network, Send and Leave, a failed connect, Dispose", Run = Ends });
            tests.Add(new TestCase { Name = "game: the step clock: 20 Hz from real time, at most 2 steps per frame", Run = Clock });
        }

        sealed class Setup
        {
            public readonly FakeSocket Socket = new FakeSocket();
            public readonly GameConnection Game;
            public long Now;
            public readonly List<ServerMessage> Got = new List<ServerMessage>();

            public Setup(string clientVersion = "1.2.3")
            {
                Game = new GameConnection(new TanioOptions { BaseUrl = "https://game.test", ClientVersion = clientVersion }, () => Socket);
                Game.NowMs = () => Now;
            }

            public Task Connect()
            {
                return Game.ConnectAsync("/ws/game/1", "the-ticket");
            }

            public void Server(params ServerMessage[] messages)
            {
                var w = new PacketWriter();
                foreach (ServerMessage m in messages) w.Add(m);
                Socket.Packet(w.ToArray());
            }

            /// <summary>Polls until the condition holds (the socket's task runs by itself).</summary>
            public async Task PollUntil(Func<bool> condition, string what)
            {
                for (int i = 0; i < 300; i++)
                {
                    Game.Poll(Got.Add);
                    if (condition()) return;
                    await Task.Delay(5);
                }
                throw new Exception("waited in vain for " + what + "; got " + string.Join(",", Got.Select(m => m.GetType().Name)));
            }

            public Task PollUntilClosed()
            {
                return PollUntil(() => Got.Count > 0 && Got[Got.Count - 1] is GameClosed, "GameClosed");
            }

            public GameClosed Closed { get { return (GameClosed)Got[Got.Count - 1]; } }

            /// <summary>What the client sent, as messages.</summary>
            public List<ClientMessage> Sent()
            {
                var all = new List<ClientMessage>();
                foreach (byte[] packet in Socket.SentNow()) GamePacket.ReadFromClient(packet, 0, packet.Length, all);
                return all;
            }

            public async Task<List<ClientMessage>> SentAtLeast(int count)
            {
                for (int i = 0; i < 300; i++)
                {
                    List<ClientMessage> sent = Sent();
                    if (sent.Count >= count) return sent;
                    await Task.Delay(5);
                }
                throw new Exception("the client sent only " + Sent().Count + " messages, not " + count);
            }
        }

        static string Names(IEnumerable<GameMessage> messages)
        {
            return string.Join(",", messages.Select(m => m.GetType().Name));
        }

        static async Task HelloAndOrder()
        {
            var t = new Setup();
            t.Game.PingEveryMs = 0;
            await t.Connect();
            Check.Equal("wss://game.test/ws/game/1", t.Socket.Url, "the URL");
            var hello = (ClientHello)(await t.SentAtLeast(1))[0];
            Check.Equal("the-ticket", hello.Ticket, "Hello first, with the ticket");
            Check.Equal("1.2.3", hello.ClientVersion, "and the version of the app");
            Check.Equal(GameProtocol.Version, hello.ProtocolVersion, "and of the protocol");

            t.Server(new Welcome { Tick = 1000000, YourTankId = 7 }, new ViewReset(), new SelfState { Mask = SelfStateBits.Health }, new LifeStart());
            t.Server(new Tick { Number = 1000001, AckSeq = GameProtocol.NoInputYet }, new SelfMotion());
            await t.PollUntil(() => t.Got.Count == 6, "two packets");
            Check.Equal("Welcome,ViewReset,SelfState,LifeStart,Tick,SelfMotion", Names(t.Got), "in order");
            Check.Equal(0, t.Game.SendInput(127, 0, 16384, GameProtocol.ButtonFire), "the first seq");
            Check.Equal(1, t.Game.SendInput(0.5f, -1f, 90f, false), "the next");
            List<ClientMessage> sent = await t.SentAtLeast(3);
            var first = (ClientInput)sent[1];
            var second = (ClientInput)sent[2];
            Check.Equal((ushort)(1000001 & 0xFFFF), first.LastTick, "lastTick: the low bits of the newest tick polled");
            Check.Equal((sbyte)127, first.MoveX, "the move");
            Check.Equal((byte)1, first.Buttons, "fire");
            Check.Equal((sbyte)64, second.MoveX, "a stick of 0.5");
            Check.Equal((sbyte)-127, second.MoveZ, "a stick of -1");
            Check.Equal((ushort)16384, second.Aim, "90°");
            Check.Equal((byte)0, second.Buttons, "no fire");
            Check.True(t.Game.IsOpen, "open");
            await Check.ThrowsAsync<InvalidOperationException>(() => t.Game.ConnectAsync("/ws/game/1", "again"), "one connect per connection");
        }

        static async Task Deltas()
        {
            var t = new Setup();
            t.Game.PingEveryMs = 0;
            await t.Connect();
            t.Server(new Tick(), new TankEnter { Tanks = { new TankEntry { Id = 9, X = 1280, Z = -640 } } });
            t.Server(new Tick(), new TankUpdate { Tanks = { new TankChange { Id = 9, Mask = TankChangeBits.SmallMove | TankChangeBits.Aim, Dx = 12, Dz = -5, Aim = 66 } } });
            t.Server(new Tick(), new TankUpdate { Tanks = { new TankChange { Id = 9, Mask = TankChangeBits.Move, X = -9600, Z = 12176 } } });
            t.Server(new Tick(), new TankUpdate { Tanks = { new TankChange { Id = 9, Mask = TankChangeBits.SmallMove, Dx = 1, Dz = 1 }, new TankChange { Id = 9, Mask = TankChangeBits.Health, Health = 7 } } });
            await t.PollUntil(() => t.Got.Count == 8, "four packets");
            List<TankChange> changes = t.Got.OfType<TankUpdate>().SelectMany(u => u.Tanks).ToList();
            Check.True(changes[0].Has(TankChangeBits.Move) && !changes[0].Has(TankChangeBits.SmallMove), "a small move becomes Move, never both");
            Check.Equal((sbyte)12, changes[0].Dx, "the step stays in Dx");
            Check.Equal((short)1292, changes[0].X, "x after the small move");
            Check.Equal((short)-645, changes[0].Z, "z after the small move");
            Check.Equal((short)-9600, changes[1].X, "an absolute move");
            Check.Equal((short)-9599, changes[2].X, "a small move after it, against it");
            Check.Equal((short)12177, changes[2].Z, "z too");
            Check.True(!changes[3].Has(TankChangeBits.Move), "a change without a move has none");

            t.Server(new Tick(), new TankLeave { Ids = { 9 } }, new TankUpdate { Tanks = { new TankChange { Id = 9, Mask = TankChangeBits.SmallMove, Dx = 1 } } });
            await t.PollUntil(() => t.Got.Count == 11, "the leave");
            Check.Equal(0, ((TankUpdate)t.Got[10]).Tanks.Count, "the change of a tank that left is left out");
            await t.SentAtLeast(2);
            Check.Equal(1, t.Sent().OfType<ClientResync>().Count(), "and asks for a Resync");

            t.Server(new Tick(), new TankEnter { Tanks = { new TankEntry { Id = 12 } } }, new ViewReset(), new TankUpdate { Tanks = { new TankChange { Id = 12, Mask = TankChangeBits.Level, Level = 3 } } });
            await t.PollUntil(() => t.Got.Count == 15, "the view reset");
            Check.Equal(0, ((TankUpdate)t.Got[14]).Tanks.Count, "ViewReset forgets the view");
            await Task.Delay(30);
            Check.Equal(1, t.Sent().OfType<ClientResync>().Count(), "no second Resync within 5 s");
            t.Now += 5000;
            t.Server(new Tick(), new TankUpdate { Tanks = { new TankChange { Id = 77, Mask = TankChangeBits.Flags } } });
            await t.SentAtLeast(3);
            Check.Equal(2, t.Sent().OfType<ClientResync>().Count(), "after 5 s again");
            Check.True(!t.Game.RequestResync(), "the game's own request counts in the same 5 s");
        }

        static async Task SelfStates()
        {
            var t = new Setup();
            t.Game.PingEveryMs = 0;
            await t.Connect();
            var all = new SelfState
            {
                Mask = SelfStateBits.All,
                Health = 300, MaxHealth = 350, Exp = 5040, Level = 30, Unspent = 2, Points = new byte[] { 1, 2, 3, 4, 5, 6, 7, 0 },
                ClassId = 4, BuffId = 1, CanChooseBuff = 0, ClassChoice = { 9, 10 },
                Stats = new[] { 1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f }, SpeedLimit = 14.5f, Scale = 0.75f, Flags = 1,
                Items = { new ItemState { Item = 2, Left = 5 } },
            };
            t.Server(new Welcome(), all);
            t.Server(new Tick(), new SelfState { Mask = SelfStateBits.Health, Health = 150, MaxHealth = 350 });
            t.Server(new Tick(), new SelfState { Mask = SelfStateBits.ClassChoice });
            await t.PollUntil(() => t.Got.OfType<SelfState>().Count() == 3, "three SelfStates");
            List<SelfState> states = t.Got.OfType<SelfState>().ToList();
            SelfState health = states[1];
            Check.Equal(SelfStateBits.Health, health.Mask, "the mask says what changed");
            Check.Equal((ushort)150, health.Health, "the new health");
            Check.Equal((byte)30, health.Level, "the level of the state before");
            Check.Equal((byte)4, health.ClassId, "its class");
            Check.Equal((byte)1, health.BuffId, "its buff");
            Check.Equal("9,10", string.Join(",", health.ClassChoice), "its class choice");
            Check.Equal(8f, health.Stats[7], "its stats");
            Check.Equal(1, health.Items.Count, "its items");
            Check.Equal(0, states[2].ClassChoice.Count, "an empty class choice that was sent: nothing to choose now");
            Check.Equal((ushort)150, states[2].Health, "and the health of the one before");
            health.Stats[7] = 99f; // the game changes a message it got
            t.Server(new Tick(), new SelfState { Mask = SelfStateBits.Flags, Flags = 0 });
            await t.PollUntil(() => t.Got.OfType<SelfState>().Count() == 4, "a fourth");
            Check.Equal(8f, t.Got.OfType<SelfState>().Last().Stats[7], "the library's state isn't changed by the game");
        }

        static async Task Connecting()
        {
            var t = new Setup();
            t.Socket.ConnectGate = new TaskCompletionSource<bool>();
            t.Now = 50000; // a Stopwatch that has run for a while
            Task connecting = t.Connect();
            for (int i = 0; i < 5; i++)
            {
                t.Game.Poll(t.Got.Add);
                Check.Equal(-1, t.Game.SendInput(1f, 0f, 0f, true), "no input before the connect is done");
                Check.True(!t.Game.Send(new ClientRespawn()), "no command");
                t.Now += 1000;
            }
            Check.True(!t.Game.Leave(), "no Leave either (Dispose then)");
            Check.True(!t.Game.RequestResync(), "nor Resync");
            Check.Equal(0, t.Got.Count, "no GameClosed while connecting: " + Names(t.Got));
            Check.True(t.Game.IsOpen, "open");
            t.Socket.ConnectGate.SetResult(true);
            await connecting;
            t.Game.Poll(t.Got.Add);
            List<ClientMessage> sent = await t.SentAtLeast(1);
            await Task.Delay(20);
            Check.Equal("ClientHello", Names(t.Sent()), "Hello is the first and only frame");
            Check.Equal(0, t.Game.NextSeq, "seq starts at 0 with the first input that is sent");
            Check.Equal(0, t.Game.SendInput(0f, 0f, 0f, false), "the first input");
            GC.KeepAlive(sent);

            var d = new Setup();
            d.Socket.ConnectGate = new TaskCompletionSource<bool>();
            Task disposedWhileConnecting = d.Connect();
            d.Game.Dispose();
            await Check.ThrowsAsync<Exception>(() => disposedWhileConnecting, "a connect that was disposed");
            Check.True(d.Socket.Aborted, "aborted");

            var v = new Setup("1.0.3-beta.20261225");
            await Check.ThrowsAsync<ArgumentException>(() => v.Connect(), "a version of 19 bytes");
            Check.True(v.Socket.Url == null, "no socket was opened");
        }

        static async Task Frozen()
        {
            var t = new Setup();
            t.Game.PingEveryMs = 0;
            await t.Connect();
            t.Server(new Welcome(), new Tick());
            await t.PollUntil(() => t.Got.Count >= 2, "Welcome");
            t.Now += 9000; // iOS froze the app for 9 s; the packets wait in the network
            t.Game.Poll(t.Got.Add);
            Check.True(!t.Got.OfType<GameClosed>().Any(), "not lost after a freeze");
            t.Server(new Tick());
            await t.PollUntil(() => t.Got.OfType<Tick>().Count() >= 2, "the waiting packet");
            t.Now += 2000;
            t.Game.Poll(t.Got.Add);
            t.Now += 1001;
            await t.PollUntilClosed();
            Check.Equal(GameCloseReason.Lost, t.Closed.Reason, "3 s without a packet while polling: lost");

            var clock = new StepClock();
            Check.Equal(2, clock.Advance(double.PositiveInfinity), "infinity: at most 2 steps");
            Check.True(clock.Alpha >= 0 && clock.Alpha < 1, "Alpha stays a number: " + clock.Alpha);
            Check.Equal(1, clock.Advance(0.05), "and the clock goes on");
            Check.Equal(0, clock.Advance(double.NegativeInfinity), "-infinity");
        }

        static async Task Closes()
        {
            var a = new Setup();
            await a.Connect();
            a.Server(new Refused { Code = RefusedCode.TicketExpired, Text = "The ticket expired" });
            a.Socket.Close(4003, "TICKET_EXPIRED");
            await a.PollUntilClosed();
            Check.Equal("Refused,GameClosed", Names(a.Got), "the message, then the end");
            Check.Equal(GameCloseReason.Refused, a.Closed.Reason, "refused");
            Check.Equal(RefusedCode.TicketExpired, a.Closed.RefusedCode, "its code");
            Check.Equal("The ticket expired", a.Closed.Text, "its text");
            Check.Equal(4003, a.Closed.CloseStatus, "the status");
            await WaitFor(() => a.Socket.ClosedWith == 4003, "the Close answered with the same status");
            Check.True(!a.Game.IsOpen, "ended");
            Check.True(!a.Game.Send(new ClientRespawn()), "nothing is sent any more");
            Check.Equal(0, a.Game.Poll(m => { }), "GameClosed comes once");

            var b = new Setup();
            await b.Connect();
            b.Socket.Close(4105);
            await b.PollUntilClosed();
            Check.Equal(GameCloseReason.Kicked, b.Closed.Reason, "a kick from the status alone");
            Check.Equal(KickReason.RoomClosed, b.Closed.KickReason, "its reason");

            var c = new Setup();
            await c.Connect();
            c.Game.Leave();
            await c.SentAtLeast(2);
            Check.True(c.Sent().Any(m => m is ClientLeave), "Leave sent");
            c.Socket.Close(1000);
            await c.PollUntilClosed();
            Check.Equal(GameCloseReason.Left, c.Closed.Reason, "left");
            Check.Equal(1000, c.Closed.CloseStatus, "with 1000");

            var d = new Setup();
            await d.Connect();
            d.Socket.Close(1000);
            await d.PollUntilClosed();
            Check.Equal(GameCloseReason.Lost, d.Closed.Reason, "1000 without Leave");

            var e = new Setup();
            await e.Connect();
            e.Server(new Kick { Reason = KickReason.Duplicate, Text = "another phone" });
            e.Socket.Break();
            await e.PollUntilClosed();
            Check.Equal("Kick,GameClosed", Names(e.Got), "the kick, then the end");
            Check.Equal(GameCloseReason.Kicked, e.Closed.Reason, "the message says more than a broken connection");
            Check.Equal(KickReason.Duplicate, e.Closed.KickReason, "its reason");

            var f = new Setup();
            await f.Connect();
            f.Server(new Tick());
            f.Socket.Break();
            await f.PollUntilClosed();
            Check.Equal("Tick,GameClosed", Names(f.Got), "the packet before, then the end");
            Check.Equal(GameCloseReason.Lost, f.Closed.Reason, "lost");
            Check.Equal(0, f.Closed.CloseStatus, "without a status");
        }

        static async Task Dead()
        {
            var a = new Setup();
            await a.Connect();
            a.Server(new Tick());
            await a.PollUntil(() => a.Got.Count == 1, "a tick");
            a.Now += 3000;
            a.Game.Poll(a.Got.Add);
            Check.Equal(1, a.Got.Count, "3 s are still fine");
            a.Now += 1;
            await a.PollUntilClosed();
            Check.Equal(GameCloseReason.Lost, a.Closed.Reason, "no packet for more than 3 s");
            await WaitFor(() => a.Socket.Aborted, "the socket aborted");

            var b = new Setup();
            await b.Connect();
            b.Server(new Tick { Number = 5 });
            b.Socket.Packet(new byte[] { 0x43, 0x05, 0x41, 0x42, 0x0F, 0x00, 0x02 });
            b.Server(new Tick { Number = 6 });
            await b.PollUntilClosed();
            Check.Equal("Tick,GameClosed", Names(b.Got), "the good packet, then the end; nothing after the broken one");
            Check.Equal(GameCloseReason.ProtocolError, b.Closed.Reason, "a protocol error");
            Check.True(b.Closed.Text.Contains("0x43"), "the text names the message: " + b.Closed.Text);

            var c = new Setup();
            await c.Connect();
            c.Socket.Text("{}");
            await c.PollUntilClosed();
            Check.Equal(GameCloseReason.ProtocolError, c.Closed.Reason, "a text frame");
        }

        static async Task Full()
        {
            var a = new Setup();
            a.Game.MaxWaitingPackets = 5;
            await a.Connect();
            for (int i = 0; i < 7; i++) a.Server(new Tick { Number = (uint)i });
            await WaitFor(() => !a.Game.IsOpen, "the end");
            a.Game.Poll(a.Got.Add);
            Check.Equal("Tick,Tick,Tick,Tick,Tick,GameClosed", Names(a.Got), "what waited, then the end");
            Check.Equal(GameCloseReason.Lost, a.Closed.Reason, "lost");

            var b = new Setup();
            b.Game.MaxWaitingSends = 3;
            b.Game.PingEveryMs = 0;
            b.Socket.SendGate = new TaskCompletionSource<bool>(); // Hello never leaves
            await b.Connect();
            for (int i = 0; i < 5; i++) b.Game.SendInput(0, 0, 0, 0);
            await b.PollUntilClosed();
            Check.Equal(GameCloseReason.Lost, b.Closed.Reason, "the network takes no data");
            b.Socket.SendGate.SetResult(true);

            var c = new Setup(); // a Close of the server while a send waits: answered after it, never at the same time
            c.Game.PingEveryMs = 0;
            c.Socket.SendGate = new TaskCompletionSource<bool>();
            await c.Connect();
            await WaitFor(() => c.Socket.Busy, "the send waits at the gate");
            c.Socket.Close(4103, "kicked");
            await c.PollUntilClosed();
            await Task.Delay(20);
            Check.Equal(-1, c.Socket.ClosedWith, "no Close while the send waits");
            c.Socket.SendGate.SetResult(true);
            await WaitFor(() => c.Socket.ClosedWith == 4103, "the Close after the send");
            Check.Equal(0, c.Socket.Overlaps.Count, "one send at a time: " + string.Join(",", c.Socket.Overlaps));
        }

        static async Task HandlerAndPing()
        {
            var t = new Setup();
            t.Game.PingEveryMs = 0;
            await t.Connect();
            t.Server(new Tick { Number = 1 }, new Notice { Kind = 1, Seconds = 60 }, new SelfMotion());
            int handled = 0;
            for (int i = 0; i < 300 && handled == 0; i++)
            {
                try
                {
                    t.Game.Poll(m =>
                    {
                        if (m is Notice) throw new InvalidOperationException("the game's bug");
                        t.Got.Add(m);
                    });
                }
                catch (InvalidOperationException)
                {
                    handled++;
                }
                await Task.Delay(5);
            }
            Check.Equal(1, handled, "the game's exception reaches the game");
            Check.Equal("Tick", Names(t.Got), "the messages before it");
            t.Game.Poll(t.Got.Add);
            Check.Equal("Tick,SelfMotion", Names(t.Got), "the message after it, at the next Poll");

            var p = new Setup();
            p.Now = 10000;
            await p.Connect();
            p.Game.Poll(m => { });
            await Task.Delay(20);
            Check.Equal(1, p.Socket.SentNow().Count, "no Ping before Welcome (its Pong would be lost)");
            p.Server(new Welcome());
            await p.PollUntil(() => p.Got.OfType<Welcome>().Any(), "Welcome");
            p.Game.Poll(m => { });
            var ping = (ClientPing)(await p.SentAtLeast(2))[1];
            Check.Equal(10000u, ping.ClientTime, "a ping right after Welcome");
            Check.Equal(-1, p.Game.RoundTripMs, "no round trip yet");
            p.Server(new Tick(), new Pong { ClientTime = ping.ClientTime });
            p.Now = 10120;
            await p.PollUntil(() => p.Got.OfType<Pong>().Any(), "the pong");
            Check.Equal(120, p.Game.RoundTripMs, "the round trip");
            p.Now = 11999;
            p.Game.Poll(m => { });
            await Task.Delay(30);
            Check.Equal(1, p.Sent().OfType<ClientPing>().Count(), "not before 2 s");
            p.Now = 12000;
            p.Game.Poll(m => { });
            await p.SentAtLeast(3);
            Check.Equal(2, p.Sent().OfType<ClientPing>().Count(), "after 2 s the next");
        }

        static async Task Ends()
        {
            var a = new Setup();
            await a.Connect();
            a.Server(new Tick());
            Check.True(a.Game.Leave(), "Leave sent");
            Check.True(!a.Game.Leave(), "only once");
            a.Game.Poll(a.Got.Add);
            a.Now += 2000;
            a.Game.Poll(a.Got.Add);
            a.Now += 1001;
            await a.PollUntilClosed();
            Check.Equal(GameCloseReason.Left, a.Closed.Reason, "left, also without the server's close");
            await WaitFor(() => a.Socket.Aborted, "aborted");

            // ClientLeave through Send is Leave; the library's own messages are refused; a broken network after Leave is Left
            var l = new Setup();
            await l.Connect();
            Check.Throws<ArgumentException>(() => l.Game.Send(new ClientInput()), "Input: SendInput");
            Check.Throws<ArgumentException>(() => l.Game.Send(new ClientPing()), "Ping: the library's");
            Check.Throws<ArgumentException>(() => l.Game.Send(new ClientHello { Ticket = "t" }), "Hello: ConnectAsync");
            Check.True(l.Game.Send(new ClientLeave()), "Leave by Send");
            Check.True(!l.Game.Leave(), "it was Leave");
            await l.SentAtLeast(2);
            l.Socket.Break();
            await l.PollUntilClosed();
            Check.Equal(GameCloseReason.Left, l.Closed.Reason, "the player left: not Lost, so the game doesn't take the tank over");
            Check.True(l.Closed.Text.StartsWith("after Leave: "), "why: " + l.Closed.Text);

            var b = new Setup();
            b.Socket.ConnectError = new TanioNetworkException("no connection");
            await Check.ThrowsAsync<TanioNetworkException>(() => b.Connect(), "a failed connect throws");
            await b.PollUntilClosed();
            Check.Equal(GameCloseReason.Lost, b.Closed.Reason, "and Poll gives Lost");

            var c = new Setup();
            await c.Connect();
            c.Server(new Tick());
            await WaitFor(() => c.Socket.SentNow().Count >= 1, "Hello");
            c.Game.Dispose();
            Check.Equal(0, c.Game.Poll(c.Got.Add), "nothing after Dispose");
            Check.True(c.Socket.Aborted, "the socket aborted");
            Check.True(!c.Game.Send(new ClientRespawn()), "nothing sent");
            c.Game.Dispose(); // twice is fine
        }

        static Task Clock()
        {
            var clock = new StepClock();
            Check.Equal(0, clock.Advance(1 / 60.0), "a frame of 60 Hz: no step yet");
            Check.Equal(0, clock.Advance(1 / 60.0), "two");
            Check.Equal(1, clock.Advance(1 / 60.0 + 0.0001), "three frames make a step");
            int steps = 0;
            for (int i = 0; i < 60; i++) steps += clock.Advance(1 / 60.0);
            Check.True(steps == 20 || steps == 19, "20 steps per second: " + steps);
            Check.Equal(2, clock.Advance(1.0), "a pause of a second: only 2 steps");
            Check.True(clock.Alpha < 1, "the rest of the pause is dropped");
            Check.Equal(0, clock.Advance(double.NaN), "NaN");
            Check.Equal(0, clock.Advance(-1), "time going back");
            Check.Equal(1, clock.Advance(0.05), "one step");
            clock.Reset();
            Check.Equal(0.0, clock.Alpha, "Reset");
            Check.Throws<ArgumentOutOfRangeException>(() => new StepClock(0, 2), "a step of 0");
            return Task.CompletedTask;
        }

        static async Task WaitFor(Func<bool> condition, string what)
        {
            for (int i = 0; i < 300; i++)
            {
                if (condition()) return;
                await Task.Delay(5);
            }
            throw new Exception("waited in vain for " + what);
        }
    }
}
