using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading.Tasks;
using Tanio.Client.Api;
using Tanio.Client.Lobby;

namespace Tanio.Client.Tests
{
    /// <summary>The lobby socket against the dev stack through nginx: env/client.sh live (csharp-client.md §8).</summary>
    public static class LiveLobbyTests
    {
        public static void Add(List<TestCase> tests, string baseUrl)
        {
            tests.Add(new TestCase { Name = "live lobby: hello, friends, a party, quick chat, match.found before the ok, auth after a refresh", Run = () => Together(baseUrl) });
            tests.Add(new TestCase { Name = "live lobby: ping and pong, a second phone takes over (4409), a refused token is refreshed", Run = () => TakeOver(baseUrl) });
        }

        sealed class Player
        {
            public TanioApi Api;
            public MemoryTokenStore Store;
            public LobbyConnection Lobby;
            public readonly List<LobbyMessage> Got = new List<LobbyMessage>();
            public readonly List<string> Unknown = new List<string>();

            public void Poll()
            {
                Lobby.Poll(Got.Add);
            }

            public LobbyConnection Connect()
            {
                Lobby = new LobbyConnection(Api);
                Lobby.UnknownField = name => { lock (Unknown) Unknown.Add(name); };
                Lobby.Start();
                return Lobby;
            }
        }

        static async Task<Player> NewPlayer(string baseUrl)
        {
            var store = new MemoryTokenStore();
            var api = new TanioApi(new TanioOptions { BaseUrl = baseUrl, ClientVersion = "1.0.0" }, new HttpClientTransport(), store);
            ClientConfig config = await api.Config.ConfigAsync();
            api.Options.GameDataVersion = config.GameDataVersion;
            string username = "cl_" + Guid.NewGuid().ToString("N").Substring(0, 12);
            await api.Auth.RegisterAsync(new RegisterRequest { Username = username, Password = "secret-123" });
            await api.Auth.LoginAsync(new LoginRequest { Username = username, Password = "secret-123", ClientVersion = "1.0.0" });
            await api.Me.MeAsync();
            return new Player { Api = api, Store = store };
        }

        /// <summary>Polls the players until the condition holds (at most 8 s).</summary>
        static async Task Until(Func<bool> condition, string what, params Player[] players)
        {
            for (int i = 0; i < 800; i++)
            {
                foreach (Player p in players) p.Poll();
                if (condition()) return;
                await Task.Delay(10);
            }
            throw new Exception("waited in vain for " + what + "; got " + string.Join(" | ", players.Select(
                p => string.Join(",", p.Got.Select(m => m.GetType().Name + (m is LobbyReconnecting ? " " + ((LobbyReconnecting)m).Text : ""))))));
        }

        static async Task Together(string baseUrl)
        {
            Player a = await NewPlayer(baseUrl);
            Player b = await NewPlayer(baseUrl);
            a.Connect();
            b.Connect();
            await Until(() => a.Got.OfType<HelloPush>().Any() && b.Got.OfType<HelloPush>().Any(), "both hellos", a, b);
            HelloPush hello = a.Got.OfType<HelloPush>().First();
            Check.True(hello.Modes != null && hello.Modes.Contains("FFA"), "the open modes: " + hello.Data.ToJson());
            Check.True(hello.ServerTime.HasValue && Math.Abs((hello.ServerTime.Value - DateTime.UtcNow).TotalMinutes) < 5, "the server's time");
            Check.True(hello.Friends != null && hello.Friends.Count == 0 && hello.Party == null, "a new player: no friends, no party");

            // friends over REST, pushed over the socket
            RequestAnswer asked = null;
            for (int i = 0; asked == null; i++)
            {
                try
                {
                    asked = await a.Api.Friend.RequestAsync(new NewFriendRequest { AccountId = b.Api.AccountId });
                }
                catch (TanioApiException e) when (e.Code == ErrorCodes.PLAYER_NOT_FOUND && i < 50)
                {
                    await Task.Delay(100); // the lobby gets a new player's card about a second after the register
                }
            }
            await Until(() => b.Got.OfType<FriendRequestPush>().Any(), "friend.request", a, b);
            FriendRequestPush request = b.Got.OfType<FriendRequestPush>().First();
            Check.Equal(a.Api.AccountId, request.Card.AccountId, "the sender's card");
            Check.Equal(asked.Request.Id, request.Id, "its id");
            await b.Api.Friend.AcceptAsync(request.Id);
            await Until(() => a.Got.OfType<FriendAddedPush>().Any() && b.Got.OfType<FriendAddedPush>().Any(), "friend.added to both", a, b);
            Check.Equal(b.Api.AccountId, a.Got.OfType<FriendAddedPush>().First().Friend.Card.AccountId, "the new friend");
            Check.Equal(PresenceStatus.Online, a.Got.OfType<FriendAddedPush>().First().Friend.Presence.Status, "online");
            await Until(() => a.Got.OfType<FriendRequestGonePush>().Any(), "friend.request.gone", a, b);

            // a party
            long inviteId = await AnswerOf(a.Lobby.PartyInviteAsync(b.Api.AccountId), a, b);
            await Until(() => b.Got.OfType<PartyInvitedPush>().Any(), "party.invited", a, b);
            PartyInvitedPush invited = b.Got.OfType<PartyInvitedPush>().First();
            Check.Equal(inviteId, invited.InviteId, "the invite");
            Check.Equal(a.Api.AccountId, invited.From.AccountId, "from the leader");
            await AnswerOf(b.Lobby.PartyAcceptAsync(inviteId), a, b);
            await Until(() => a.Got.OfType<PartyPush>().Any(p => p.Party.Members.Count == 2) && b.Got.OfType<PartyPush>().Any(), "party", a, b);
            PartyInfo party = a.Got.OfType<PartyPush>().Last().Party;
            Check.Equal(a.Api.AccountId, party.Leader, "the leader");
            Check.Equal(a.Api.AccountId + "," + b.Api.AccountId, string.Join(",", party.Members.Select(m => m.Card.AccountId)), "in the order they joined");

            // a quick chat to the party
            Catalog catalog = await a.Api.Catalog.CatalogAsync();
            int phrase = catalog.Phrases[0].Id;
            await AnswerOf(a.Lobby.ChatQuickAsync(LobbyTo.Party, phrase), a, b);
            await Until(() => b.Got.OfType<ChatQuickPush>().Any(), "chat.quick", a, b);
            ChatQuickPush chat = b.Got.OfType<ChatQuickPush>().First();
            Check.True(chat.From == a.Api.AccountId && chat.Channel == "party" && chat.PhraseId == phrase, "the phrase: " + chat.Data.ToJson());
            TanioApiException wrong = await Check.ThrowsAsync<TanioApiException>(() => AnswerOf(a.Lobby.ChatQuickAsync(LobbyTo.Party, 999999), a, b), "a phrase not in the catalog");
            Check.Equal(ErrorCodes.VALIDATION_FAILED, wrong.Code, "its code");

            // party.play: every member's match.found comes before the leader's ok
            var order = new List<string>();
            Task play = a.Lobby.PartyPlayAsync("FFA").ContinueWith(t => order.Add(t.Status.ToString()), TaskContinuationOptions.ExecuteSynchronously);
            for (int i = 0; i < 800 && !play.IsCompleted; i++)
            {
                a.Lobby.Poll(m => { a.Got.Add(m); order.Add(m.Type); });
                b.Poll();
                await Task.Delay(10);
            }
            Check.Equal("match.found,RanToCompletion", string.Join(",", order), "match.found, then the ok");
            await Until(() => b.Got.OfType<MatchFoundPush>().Any(), "the member's ticket", a, b);
            MatchFoundPush found = b.Got.OfType<MatchFoundPush>().First();
            Check.True(found.Match.WsPath.StartsWith("/ws/game/") && found.Match.Ticket.Length > 20, "a ticket: " + found.Match.WsPath);

            // after a refresh the socket gets the new token with auth
            int number = a.Lobby.ConnectionNumber;
            string old = a.Api.AccessToken;
            await a.Api.RefreshAsync(old);
            await Until(() => a.Lobby.WaitingAnswers == 0, "the ok of auth", a, b);
            Check.Equal(number, a.Lobby.ConnectionNumber, "the same connection");
            Check.Equal(0, a.Lobby.InternalErrors, "auth was taken");
            await AnswerOf(a.Lobby.PresenceSetAsync(PresenceStatus.Away), a, b);

            // leaving
            await AnswerOf(b.Lobby.PartyLeaveAsync(), a, b);
            await Until(() => b.Got.OfType<PartyGonePush>().Any(), "party.gone", a, b);
            Check.Equal(GoneReason.Left, b.Got.OfType<PartyGonePush>().First().Reason, "left");
            a.Lobby.Stop();
            await Until(() => a.Got.OfType<LobbyStopped>().Any(), "stopped", a, b);
            Check.Equal(0, a.Got.OfType<LobbyReconnecting>().Count() + b.Got.OfType<LobbyReconnecting>().Count(), "no reconnect");
            Check.Equal("", string.Join(", ", a.Unknown.Concat(b.Unknown).Distinct()), "every field of every push is known");
            b.Lobby.Dispose();
        }

        /// <summary>Polls until the request's task ends, and returns its result.</summary>
        static async Task<T> AnswerOf<T>(Task<T> task, params Player[] players)
        {
            await Until(() => task.IsCompleted, "an answer", players);
            return await task;
        }

        static async Task AnswerOf(Task task, params Player[] players)
        {
            await Until(() => task.IsCompleted, "an answer", players);
            await task;
        }

        static async Task TakeOver(string baseUrl)
        {
            Player a = await NewPlayer(baseUrl);
            a.Connect();
            a.Lobby.PingEveryMs = 200;
            a.Lobby.DeadAfterMs = 1000;
            await Until(() => a.Got.OfType<HelloPush>().Any(), "hello", a);
            await Task.Delay(100);
            for (int i = 0; i < 150; i++)
            {
                a.Poll();
                await Task.Delay(10);
            }
            Check.True(a.Lobby.IsOpen && a.Lobby.ConnectionNumber == 1, "pongs keep it open");

            var phone = new Player { Api = a.Api };
            phone.Connect();
            await Until(() => phone.Got.OfType<HelloPush>().Any() && a.Got.OfType<LobbyStopped>().Any(), "the take-over", a, phone);
            LobbyStopped stopped = a.Got.OfType<LobbyStopped>().Single();
            Check.Equal(LobbyStopReason.Replaced, stopped.Reason, "replaced");
            Check.Equal(4409, stopped.CloseStatus, "4409");
            await Task.Delay(300);
            phone.Poll();
            Check.True(phone.Lobby.IsOpen, "the new phone stays");
            phone.Lobby.Dispose();

            // an access token the lobby refuses (401 before the upgrade): one refresh, then hello
            Player c = await NewPlayer(baseUrl);
            TokenSet real = c.Store.Load();
            var bad = new MemoryTokenStore();
            bad.Save(new TokenSet { AccessToken = "x.y.z", RefreshToken = real.RefreshToken, AccessExpiresAt = DateTime.UtcNow.AddMinutes(30), AccountId = real.AccountId });
            var other = new Player { Api = new TanioApi(c.Api.Options, new HttpClientTransport(), bad) };
            other.Connect();
            await Until(() => other.Got.OfType<HelloPush>().Any(), "hello after the refresh", other);
            Check.True(other.Api.AccessToken != "x.y.z", "a new access token");
            Check.Equal(0, other.Got.OfType<LobbyReconnecting>().Count(), "without a wait");
            Check.Equal(c.Api.AccountId, other.Got.OfType<HelloPush>().Single().Me == null ? c.Api.AccountId : other.Got.OfType<HelloPush>().Single().Me.AccountId, "my card");
            other.Lobby.Dispose();
            Check.Equal("", string.Join(", ", a.Unknown.Concat(phone.Unknown).Concat(other.Unknown).Distinct()), "every field known");
        }
    }
}
