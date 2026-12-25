using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Linq;
using System.Threading.Tasks;
using Tanio.Client.Api;
using Tanio.Client.Game;

namespace Tanio.Client.Tests
{
    /// <summary>
    /// The game connection against the running dev servers through nginx (env/client.sh live; csharp-client.md §8): a new
    /// account plays a tank. It moves right for two seconds, then leaves.
    /// </summary>
    public static class LiveGameTests
    {
        public static void Add(List<TestCase> tests, string baseUrl)
        {
            tests.Add(new TestCase { Name = "live game: /play, Welcome, ticks, the input moves the tank, Leave with 1000", Run = () => Play(baseUrl) });
            tests.Add(new TestCase { Name = "live game: a used ticket is refused with its code", Run = () => UsedTicket(baseUrl) });
        }

        static async Task<TanioApi> NewPlayer(string baseUrl)
        {
            var api = new TanioApi(new TanioOptions { BaseUrl = baseUrl, ClientVersion = "1.0.0" }, new HttpClientTransport(), new MemoryTokenStore());
            ClientConfig config = await api.Config.ConfigAsync();
            api.Options.GameDataVersion = config.GameDataVersion;
            string username = "cg_" + Guid.NewGuid().ToString("N").Substring(0, 12);
            await api.Auth.RegisterAsync(new RegisterRequest { Username = username, Password = "secret-123" });
            await api.Auth.LoginAsync(new LoginRequest { Username = username, Password = "secret-123", ClientVersion = "1.0.0" });
            await api.Me.MeAsync();
            return api;
        }

        static async Task Play(string baseUrl)
        {
            TanioApi api = await NewPlayer(baseUrl);
            PlayAnswer ticket = await api.Play.PlayAsync(new PlayRequest { Mode = "FFA", GameDataVersion = api.Options.GameDataVersion });
            Check.True(ticket.WsPath.StartsWith("/ws/game/"), "a game path: " + ticket.WsPath);
            using (var game = new GameConnection(api.Options))
            {
                await game.ConnectAsync(ticket.WsPath, ticket.Ticket);
                var got = new List<ServerMessage>();
                Welcome welcome = null;
                var motions = new List<SelfMotion>();
                int ticks = 0;
                Action<ServerMessage> handle = m =>
                {
                    got.Add(m);
                    if (m is Welcome && welcome == null) welcome = (Welcome)m;
                    if (m is Tick) ticks++;
                    if (m is SelfMotion) motions.Add((SelfMotion)m);
                    if (m is GameClosed) throw new Exception("closed: " + m);
                };
                var clock = new StepClock();
                var time = Stopwatch.StartNew();
                double last = 0;
                while (welcome == null && time.ElapsedMilliseconds < 5000)
                {
                    game.Poll(handle);
                    await Task.Delay(10);
                }
                Check.True(welcome != null, "Welcome: " + string.Join(",", got.Take(5).Select(m => m.GetType().Name)));
                Check.True(got[0] is Welcome, "Welcome first");
                Check.Equal(GameMode.Ffa, welcome.Mode, "the mode");
                Check.Equal((uint)api.Options.GameDataVersion, welcome.GameDataVersion, "the game data of the app");
                Check.True(got.Any(m => m is SelfState) && got.Any(m => m is LifeStart), "the full state: SelfState and LifeStart");
                Check.True(motions.Count >= 1, "the first SelfMotion"); // the next tick packet may have come in the same 10 ms
                float startX = motions[0].X;

                int lastSeq = -1;
                time.Restart();
                while (time.ElapsedMilliseconds < 2000)
                {
                    double now = time.Elapsed.TotalSeconds;
                    game.Poll(handle);
                    int steps = clock.Advance(now - last);
                    last = now;
                    for (int i = 0; i < steps; i++) lastSeq = game.SendInput(1f, 0f, 90f, false);
                    await Task.Delay(15);
                }
                Check.True(lastSeq >= 30, "about 40 inputs in 2 s: " + (lastSeq + 1));
                Check.True(ticks >= 30, "about 40 ticks in 2 s: " + ticks);
                float moved = motions[motions.Count - 1].X - startX;
                Check.True(moved > 2, "the tank moved right: " + moved + " u");
                Tick lastTick = got.OfType<Tick>().Last();
                Check.True(lastTick.AckSeq != GameProtocol.NoInputYet && GameUnits.SerialDiff16(lastSeq, lastTick.AckSeq) >= 0, "ackSeq " + lastTick.AckSeq + " of " + lastSeq);
                Check.True(game.RoundTripMs >= 0 && game.RoundTripMs < 1000, "a round trip: " + game.RoundTripMs + " ms");

                game.Leave();
                GameClosed closed = null;
                time.Restart();
                while (closed == null && time.ElapsedMilliseconds < 5000)
                {
                    game.Poll(m => { if (m is GameClosed) closed = (GameClosed)m; });
                    await Task.Delay(10);
                }
                Check.True(closed != null, "closed after Leave");
                Check.Equal(GameCloseReason.Left, closed.Reason, "left: " + closed);
                Check.Equal(GameProtocol.CloseLeave, closed.CloseStatus, "with 1000");
            }
        }

        static async Task UsedTicket(string baseUrl)
        {
            TanioApi api = await NewPlayer(baseUrl);
            PlayAnswer ticket = await api.Play.PlayAsync(new PlayRequest { Mode = "FFA", GameDataVersion = api.Options.GameDataVersion });
            using (var first = new GameConnection(api.Options))
            using (var second = new GameConnection(api.Options))
            {
                await first.ConnectAsync(ticket.WsPath, ticket.Ticket);
                bool welcomed = false;
                for (int i = 0; i < 500 && !welcomed; i++)
                {
                    first.Poll(m => welcomed |= m is Welcome);
                    await Task.Delay(10);
                }
                Check.True(welcomed, "the first connection plays");
                await second.ConnectAsync(ticket.WsPath, ticket.Ticket);
                GameClosed closed = null;
                var got = new List<string>();
                for (int i = 0; i < 500 && closed == null; i++)
                {
                    first.Poll(m => { });
                    second.Poll(m =>
                    {
                        got.Add(m.GetType().Name);
                        if (m is GameClosed) closed = (GameClosed)m;
                    });
                    await Task.Delay(10);
                }
                Check.True(closed != null, "the second ends");
                Check.Equal("Refused,GameClosed", string.Join(",", got), "Refused, then the end");
                Check.Equal(GameCloseReason.Refused, closed.Reason, "refused: " + closed);
                Check.Equal(RefusedCode.TicketUsed, closed.RefusedCode, "the ticket was used");
                Check.Equal(4004, closed.CloseStatus, "the status 4000 + code");
                first.Leave();
            }
        }
    }
}
