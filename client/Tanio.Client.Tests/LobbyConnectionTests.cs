using System;
using System.Collections.Generic;
using System.Linq;
using System.Text;
using System.Threading.Tasks;
using Tanio.Client.Api;
using Tanio.Client.Json;
using Tanio.Client.Lobby;
using Tanio.Client.Net;

namespace Tanio.Client.Tests
{
    /// <summary>The lobby socket against a fake socket and a fake REST server (csharp-client.md §5).</summary>
    public static class LobbyConnectionTests
    {
        static readonly DateTime Start = new DateTime(2026, 12, 25, 10, 0, 0, DateTimeKind.Utc);

        public static void Add(List<TestCase> tests)
        {
            tests.Add(new TestCase { Name = "lobby: the URL, hello, requests with rid, ok and error, inviteId", Run = HelloAndRequests });
            tests.Add(new TestCase { Name = "lobby: every push as its class, unknown types and kinds, unknown fields reported", Run = Pushes });
            tests.Add(new TestCase { Name = "lobby: one queue: match.found before the ok of party.play that came after it", Run = Order });
            tests.Add(new TestCase { Name = "lobby: close codes: reconnect with a new hello, 4409 and 4403 stop, a Close is answered", Run = Closes });
            tests.Add(new TestCase { Name = "lobby: 4401 and a refused handshake refresh the token; a refused refresh stops", Run = Tokens });
            tests.Add(new TestCase { Name = "lobby: a new token is sent with auth; ping; a dead socket and a late answer reconnect", Run = Timers });
            tests.Add(new TestCase { Name = "lobby: not connected, too many requests, too long; Stop, Start again, Dispose", Run = Limits });
            tests.Add(new TestCase { Name = "lobby: the status of a refused handshake from the text of the error", Run = HandshakeTexts });
            tests.Add(new TestCase { Name = "lobby: a frozen app, a Close during a waiting send, a Stop during the connect", Run = Edges });
            tests.Add(new TestCase { Name = "lobby: no hello, a hello that doesn't fit, failed refreshes, AWAY again, another account", Run = Recovery });
            tests.Add(new TestCase { Name = "lobby: the send task pings without Poll; a freeze shifts the timers up to now only", Run = SendTaskTimers });
            tests.Add(new TestCase { Name = "lobby: a game that doesn't poll: closed at MaxWaitingMessages, again after Poll; Poll ends", Run = Backlog });
        }

        sealed class Setup
        {
            public readonly FakeHttp Http = new FakeHttp();
            public readonly MemoryTokenStore Store = new MemoryTokenStore();
            public readonly TanioApi Api;
            public readonly LobbyConnection Lobby;
            public readonly List<FakeSocket> Sockets = new List<FakeSocket>();
            public readonly Queue<Exception> ConnectErrors = new Queue<Exception>();
            public bool HoldConnect;
            public readonly List<LobbyMessage> Got = new List<LobbyMessage>();
            public readonly List<string> Unknown = new List<string>();
            public DateTime Now = Start;
            public long Ms = 1000;

            public Setup()
            {
                Store.Save(new TokenSet { AccessToken = "a1", RefreshToken = "r1", AccessExpiresAt = Start.AddMinutes(30), AccountId = 42 });
                Api = new TanioApi(new TanioOptions { BaseUrl = "https://game.test", ClientVersion = "1.2.3", GameDataVersion = 7 }, Http, Store);
                Api.Clock = () => Now;
                Api.RefreshRetryDelays = new[] { TimeSpan.Zero, TimeSpan.Zero };
                Http.Handle = r => FakeHttp.Error(500, "UNEXPECTED");
                Lobby = new LobbyConnection(Api, () =>
                {
                    var s = new FakeSocket();
                    lock (Sockets)
                    {
                        if (ConnectErrors.Count > 0) s.ConnectError = ConnectErrors.Dequeue();
                        if (HoldConnect) s.ConnectGate = new TaskCompletionSource<bool>();
                        Sockets.Add(s);
                    }
                    return s;
                });
                Lobby.NowMs = () => Ms;
                Lobby.PingEveryMs = 0;
                Lobby.FrozenAfterMs = long.MaxValue; // the tests move the clock in jumps
                Lobby.TimerEveryMs = System.Threading.Timeout.Infinite; // the timers only in Poll, except where a test sets it
                Lobby.RetryDelayMs = n => 1;
                Lobby.UnknownField = name => { lock (Unknown) Unknown.Add(name); };
            }

            public FakeSocket Socket(int number)
            {
                lock (Sockets) return Sockets.Count >= number ? Sockets[number - 1] : null;
            }

            public int SocketCount
            {
                get { lock (Sockets) return Sockets.Count; }
            }

            public async Task Until(Func<bool> condition, string what)
            {
                for (int i = 0; i < 400; i++)
                {
                    Lobby.Poll(Got.Add);
                    if (condition()) return;
                    await Task.Delay(5);
                }
                throw new Exception("waited in vain for " + what + "; got " + string.Join(", ", Got.Select(m => m.GetType().Name)));
            }

            /// <summary>Starts, waits for socket n, sends a hello and waits until it is handed out.</summary>
            public async Task Open(int number = 1)
            {
                Lobby.Start(); // nothing while it runs
                await Until(() => Socket(number) != null && Socket(number).Url != null, "socket " + number);
                int hellos = Got.OfType<HelloPush>().Count();
                Socket(number).Text(Hello);
                await Until(() => Got.OfType<HelloPush>().Count() > hellos && Lobby.IsOpen, "hello " + number);
            }

            /// <summary>The frames sent on socket n, as JSON, without pings.</summary>
            public List<JsonValue> Sent(int number = 1)
            {
                return Socket(number).SentNow().Select(b => JsonValue.Parse(Encoding.UTF8.GetString(b))).Where(v => v["t"].AsString() != "ping").ToList();
            }

            public async Task<JsonValue> NextSent(int count, int number = 1)
            {
                await Until(() => Sent(number).Count >= count, count + " frames sent");
                return Sent(number)[count - 1];
            }
        }

        static string J(string json)
        {
            return json.Replace('\'', '"');
        }

        const string Card7 = "{'accountId':7,'avatar':'av2','level':9,'name':'Kim','vipLevel':1}";
        static readonly string Hello = J("{'t':'hello','d':{'me':{'accountId':42,'avatar':'av1','level':5,'name':'Hero','vipLevel':0},"
            + "'friends':[{'card':" + Card7 + ",'presence':{'accountId':7,'status':'IN_GAME','mode':'FFA','roomId':'1-3'}}],"
            + "'requests':{'incoming':[{'id':3,'card':" + Card7 + ",'createdAt':'2026-12-25T09:00:00Z'}],'outgoing':[]},"
            + "'party':{'partyId':11,'leader':42,'members':[{'card':" + Card7 + ",'presence':{'accountId':7,'status':'ONLINE'}}],'createdAt':'2026-12-25T09:30:00Z'},"
            + "'guild':{'guildId':5,'tag':'ABC','role':'LEADER'},'modes':['FFA','TEAMS'],'catalogVersion':'c1','serverTime':'2026-12-25T10:00:00.123Z',"
            + "'squad':null}}");

        static async Task HelloAndRequests()
        {
            var t = new Setup();
            await t.Open();
            Check.Equal("wss://game.test/ws/lobby?access_token=a1&game_data=7&client=1.2.3", t.Socket(1).Url, "the URL");
            HelloPush hello = t.Got.OfType<HelloPush>().Single();
            Check.Equal("hello", hello.Type, "its type");
            Check.Equal("Hero", hello.Me.Name, "me");
            Check.Equal("IN_GAME", hello.Friends[0].Presence.Status, "a friend's presence");
            Check.Equal("1-3", hello.Friends[0].Presence.RoomId, "its room");
            Check.Equal(3L, hello.Requests.Incoming[0].Id, "a request");
            Check.Equal(11L, hello.Party.PartyId, "the party");
            Check.Equal("Kim", hello.Party.Members[0].Card.Name, "a member");
            Check.Equal("LEADER", hello.Guild.Role, "the guild");
            Check.Equal("FFA,TEAMS", string.Join(",", hello.Modes), "the modes");
            Check.Equal(new DateTime(2026, 12, 25, 10, 0, 0, 123, DateTimeKind.Utc), hello.ServerTime.Value, "the server time");
            Check.True(hello.Squad == null, "no squad");
            Check.Equal("c1", hello.Data["catalogVersion"].AsString(), "the raw data too");
            Check.Equal(1, t.Lobby.ConnectionNumber, "the first connection");

            Task chat = t.Lobby.ChatQuickAsync(LobbyTo.Party, 12);
            JsonValue sent = await t.NextSent(1);
            Check.Equal(J("{'t':'chat.quick','rid':1,'d':{'to':'party','phraseId':12}}"), sent.ToJson(), "the frame");
            t.Socket(1).Text(J("{'t':'ok','rid':1}"));
            await t.Until(() => chat.IsCompleted, "the ok");
            Check.True(chat.Status == TaskStatus.RanToCompletion, "ok");

            Task<long> invite = t.Lobby.PartyInviteAsync(7);
            Check.Equal(J("{'t':'party.invite','rid':2,'d':{'accountId':7}}"), (await t.NextSent(2)).ToJson(), "an invite");
            t.Socket(1).Text(J("{'t':'ok','rid':2,'d':{'inviteId':55}}"));
            await t.Until(() => invite.IsCompleted, "its ok");
            Check.Equal(55L, invite.Result, "the invite id");

            Task play = t.Lobby.PartyPlayAsync("FFA");
            await t.NextSent(3);
            t.Socket(1).Text(J("{'t':'error','rid':3,'d':{'code':'PARTY_NOT_READY','message':'not ready','accountIds':[7]}}"));
            TanioApiException refused = await Check.ThrowsAsync<TanioApiException>(async () =>
            {
                await t.Until(() => play.IsCompleted, "the error");
                await play;
            }, "the error");
            Check.Equal("PARTY_NOT_READY", refused.Code, "its code");
            Check.Equal(7L, refused.Details["accountIds"][0].AsLong(), "who isn't ready");

            Task leave = t.Lobby.PartyLeaveAsync();
            Check.Equal(J("{'t':'party.leave','rid':4}"), (await t.NextSent(4)).ToJson(), "no d without data");
            Task queued = t.Lobby.SquadQueueAsync();
            Check.Equal(J("{'t':'squad.queue','rid':5}"), (await t.NextSent(5)).ToJson(), "the default queue");
            Task ready = t.Lobby.SquadReadyAsync(true);
            Check.Equal(J("{'t':'squad.ready','rid':6,'d':{'ready':true}}"), (await t.NextSent(6)).ToJson(), "a bool");
            Task presence = t.Lobby.PresenceSetAsync(PresenceStatus.Away);
            Check.Equal(J("{'t':'presence.set','rid':7,'d':{'status':'AWAY'}}"), (await t.NextSent(7)).ToJson(), "presence");
            Task<JsonValue> any = t.Lobby.SendAsync("future.thing", w => w.Name("x").Long(1));
            Check.Equal(J("{'t':'future.thing','rid':8,'d':{'x':1}}"), (await t.NextSent(8)).ToJson(), "any request");
            t.Socket(1).Text(J("{'t':'ok','rid':8,'d':{'y':2}}"));
            t.Socket(1).Text(J("{'t':'ok','rid':999}")); // an answer to nothing: left out
            await t.Until(() => any.IsCompleted, "its answer");
            Check.Equal(2L, any.Result["y"].AsLong(), "its data");
            Check.Equal(0, t.Unknown.Count, "every field known: " + string.Join(", ", t.Unknown));
            GC.KeepAlive(leave);
            GC.KeepAlive(ready);
            GC.KeepAlive(presence);
            GC.KeepAlive(queued);
        }

        static async Task Pushes()
        {
            var t = new Setup();
            await t.Open();
            string guildCard = "{'guildId':5,'name':'Tigers','tag':'ABC','level':3,'members':12,'memberCap':30,'joinPolicy':'OPEN',"
                + "'minLevelToJoin':1,'leader':" + Card7 + ",'createdAt':'2026-01-01T00:00:00Z'}";
            string[] frames =
            {
                "{'t':'presence','d':{'accountId':7,'status':'AWAY'}}",
                "{'t':'friend.request','d':{'id':4,'card':" + Card7 + ",'createdAt':'2026-12-25T10:01:00Z'}}",
                "{'t':'friend.added','d':{'card':" + Card7 + ",'presence':{'accountId':7,'status':'ONLINE'}}}",
                "{'t':'friend.removed','d':{'accountId':7}}",
                "{'t':'friend.request.gone','d':{'id':4}}",
                "{'t':'chat.quick','d':{'from':7,'channel':'party','phraseId':12}}",
                "{'t':'emote','d':{'from':7,'channel':'friend','emoteId':3}}",
                "{'t':'party.invited','d':{'inviteId':55,'from':" + Card7 + ",'members':[" + Card7 + "],'expiresAt':'2026-12-25T10:02:00Z'}}",
                "{'t':'party','d':{'partyId':11,'leader':7,'members':[],'createdAt':'2026-12-25T10:00:00Z'}}",
                "{'t':'party.gone','d':{'partyId':11,'reason':'KICKED'}}",
                "{'t':'match.found','d':{'mode':'FFA','wsPath':'/ws/game/1','ticket':'tk','expiresAt':'2026-12-25T10:03:00Z'}}",
                "{'t':'squad','d':{'squadId':8,'guildId':5,'opener':42,'size':3,'state':'QUEUED','mode':'GUILD_WAR','members':[{'card':" + Card7
                    + ",'ready':true}],'queuedAt':'2026-12-25T10:04:00Z','guildMatchId':null,'createdAt':'2026-12-25T10:00:00Z',"
                    + "'tournament':{'contestId':2,'round':1,'slot':3,'gameNo':1,'dueAt':'2026-12-25T10:05:00Z'}}}",
                "{'t':'squad.gone','d':{'squadId':8,'reason':'CLOSED'}}",
                "{'t':'squad.closed','d':{'squadId':8,'guildId':5}}",
                "{'t':'squad.failed','d':{'code':'GUILD_MATCH_FAILED','message':'no room','accountIds':[7,9]}}",
                "{'t':'guild.updated','d':{'guildId':5}}",
                "{'t':'guild.broadcast','d':{'from':7,'phraseId':null,'emoteId':4}}",
                "{'t':'notify','d':{'kind':'NOTICE','data':{'text':'Maintenance at 3'}}}",
                "{'t':'notify','d':{'kind':'GUILD_INVITE','data':{'inviteId':6,'guild':" + guildCard + ",'invitedBy':null}}}",
                "{'t':'notify','d':{'kind':'GUILD_REQUEST','data':{'requestId':9,'guildId':5,'card':" + Card7 + "}}}",
                "{'t':'notify','d':{'kind':'GUILD_KICKED','data':{'guildId':5}}}",
                "{'t':'notify','d':{'kind':'GUILD_CHALLENGE_SOON','data':{'challengeId':3}}}",
                "{'t':'notify','d':{'kind':'CONTEST_PRIZE','data':{'contestId':2,'name':{'en':'Cup','ko':'컵'},'place':1,'treasuryBlue':5000,'box':true}}}",
                "{'t':'notify','d':{'kind':'CONTEST_MATCH_SOON','data':{'contestId':2,'name':{'en':'Cup'},'round':2,'slot':1,'gameNo':2,"
                    + "'finalSlot':false,'startsAt':'2026-12-25T10:06:00Z','opponent':{'guildId':6,'name':'Lions','tag':'LNS','level':2}}}}",
                "{'t':'notify','d':{'kind':'SOMETHING_NEW','data':{'a':1}}}",
                "{'t':'future.push','d':{'b':2}}",
                "{'t':'guild.updated','d':{'guildId':6,'newField':true}}",
            };
            foreach (string f in frames) t.Socket(1).Text(J(f));
            await t.Until(() => t.Got.Count >= 1 + frames.Length, "every push");
            List<LobbyMessage> got = t.Got.Skip(1).ToList();
            string types = string.Join(",", got.Select(m => m.GetType().Name));
            Check.Equal("PresencePush,FriendRequestPush,FriendAddedPush,FriendRemovedPush,FriendRequestGonePush,ChatQuickPush,EmotePush,"
                + "PartyInvitedPush,PartyPush,PartyGonePush,MatchFoundPush,SquadPush,SquadGonePush,SquadClosedPush,SquadFailedPush,"
                + "GuildUpdatedPush,GuildBroadcastPush,AdminNoticePush,GuildInvitePush,GuildRequestPush,GuildChangePush,GuildChallengePush,"
                + "ContestPrizePush,ContestMatchSoonPush,NotifyPush,UnknownPush,GuildUpdatedPush", types, "the classes");
            Check.Equal(PresenceStatus.Away, ((PresencePush)got[0]).Presence.Status, "presence");
            Check.Equal("Kim", ((FriendRequestPush)got[1]).Card.Name, "a request's card");
            Check.Equal(PresenceStatus.Online, ((FriendAddedPush)got[2]).Friend.Presence.Status, "a new friend");
            Check.Equal(12, ((ChatQuickPush)got[5]).PhraseId, "a phrase");
            Check.Equal("friend", ((EmotePush)got[6]).Channel, "an emote's channel");
            Check.Equal(1, ((PartyInvitedPush)got[7]).Members.Count, "an invite's members");
            Check.Equal(7L, ((PartyPush)got[8]).Party.Leader, "a party");
            Check.Equal(GoneReason.Kicked, ((PartyGonePush)got[9]).Reason, "gone");
            Check.Equal("tk", ((MatchFoundPush)got[10]).Match.Ticket, "the ticket");
            SquadInfo squad = ((SquadPush)got[11]).Squad;
            Check.True(squad.Members[0].Ready && squad.GuildMatchId == null && squad.Tournament.Slot == 3, "a squad");
            Check.Equal(2, ((SquadFailedPush)got[14]).AccountIds.Count, "who couldn't play");
            var broadcast = (GuildBroadcastPush)got[16];
            Check.True(broadcast.PhraseId == null && broadcast.EmoteId == 4, "a broadcast");
            Check.Equal("Maintenance at 3", ((AdminNoticePush)got[17]).Text, "a notice");
            var guildInvite = (GuildInvitePush)got[18];
            Check.True(guildInvite.Guild.Name == "Tigers" && guildInvite.InvitedBy == null, "a guild invite");
            Check.Equal(NotifyKind.GuildKicked, ((GuildChangePush)got[20]).Kind, "the kind");
            Check.Equal(3L, ((GuildChallengePush)got[21]).Challenge.ChallengeId, "a challenge");
            Check.Equal("컵", ((ContestPrizePush)got[22]).Name["ko"], "Korean");
            Check.Equal("LNS", ((ContestMatchSoonPush)got[23]).Opponent.Tag, "the opponent");
            var newKind = (NotifyPush)got[24];
            Check.Equal("SOMETHING_NEW", newKind.Kind, "a new kind");
            Check.Equal(1L, newKind.Content["a"].AsLong(), "its content");
            Check.Equal("future.push", got[25].Type, "an unknown type");
            Check.Equal(2L, got[25].Data["b"].AsLong(), "its data");
            Check.Equal("guild.updated: newField", string.Join(", ", t.Unknown), "only the new field is reported");
        }

        static async Task Order()
        {
            var t = new Setup();
            await t.Open();
            var seen = new List<string>();
            Task play = t.Lobby.PartyPlayAsync("FFA").ContinueWith(_ => seen.Add("ok"), TaskContinuationOptions.ExecuteSynchronously);
            await t.NextSent(1);
            t.Socket(1).Text(J("{'t':'match.found','d':{'mode':'FFA','wsPath':'/ws/game/1','ticket':'tk','expiresAt':'2026-12-25T10:03:00Z'}}"));
            t.Socket(1).Text(J("{'t':'ok','rid':1}"));
            t.Socket(1).Text(J("{'t':'guild.updated','d':{'guildId':5}}"));
            for (int i = 0; i < 200 && seen.Count < 3; i++)
            {
                t.Lobby.Poll(m => seen.Add(m.Type));
                await Task.Delay(5);
            }
            Check.Equal("hello,match.found,ok,guild.updated".Substring(6), string.Join(",", seen), "in the order they came");
            GC.KeepAlive(play);
        }

        static async Task Closes()
        {
            var t = new Setup();
            await t.Open();
            Task waiting = t.Lobby.ChatQuickAsync(LobbyTo.Guild, 1);
            await t.NextSent(1);
            t.Socket(1).Close(1001, "restart");
            await t.Until(() => t.Got.OfType<LobbyReconnecting>().Any() && waiting.IsCompleted, "reconnecting");
            Check.True(waiting.IsFaulted && waiting.Exception.InnerException is TanioNetworkException, "the request failed");
            LobbyReconnecting again = t.Got.OfType<LobbyReconnecting>().Single();
            Check.Equal(1001, again.CloseStatus, "the status");
            Check.True(!t.Lobby.IsOpen, "not open before the next hello");
            await t.Until(() => t.Socket(1).ClosedWith == 1000, "the Close answered (1001 isn't a status a client sends: 1000)");
            await t.Open(2);
            Check.Equal(2, t.Lobby.ConnectionNumber, "a new connection");
            Check.Equal(2, t.Got.OfType<HelloPush>().Count(), "a new hello");

            t.Socket(2).Close(4410, "admin");
            await t.Until(() => t.Got.OfType<LobbyReconnecting>().Count() == 2, "after the admin");
            Check.Equal(60000, t.Got.OfType<LobbyReconnecting>().Last().RetryInMs, "a minute after 4410");
            await t.Until(() => t.Socket(2).ClosedWith == 4410, "the Close answered with the lobby's own status");

            // Stop and Start at once: the old socket still receives (its Close waits for the lobby's), and all of it is dropped
            var o = new Setup();
            await o.Open();
            o.Lobby.Stop();
            o.Lobby.Start();
            await o.Open(2);
            Check.Equal(1000, o.Socket(1).ClosedWith, "the old socket was closed");
            Check.True(!o.Socket(1).Aborted, "and its receive goes on");
            Check.Equal("HelloPush,LobbyStopped,HelloPush", string.Join(",", o.Got.Select(m => m.GetType().Name)), "the stop between the hellos");
            o.Socket(1).Text(J("{'t':'guild.updated','d':{'guildId':5}}"));
            o.Socket(1).Close(4409, "replaced");
            await o.Until(() => o.Socket(1).Aborted, "the old socket's end"); // its receive took both
            await Task.Delay(20);
            o.Lobby.Poll(o.Got.Add);
            Check.Equal("HelloPush,LobbyStopped,HelloPush", string.Join(",", o.Got.Select(m => m.GetType().Name)), "nothing of the old socket");
            Check.True(o.Lobby.IsOpen && o.Lobby.ConnectionNumber == 2 && o.SocketCount == 2, "the new one is still open");

            var u = new Setup();
            await u.Open();
            u.Socket(1).Close(4409, "replaced");
            await u.Until(() => u.Got.OfType<LobbyStopped>().Any(), "stopped");
            Check.Equal(LobbyStopReason.Replaced, u.Got.OfType<LobbyStopped>().Single().Reason, "replaced");
            await Task.Delay(30);
            u.Lobby.Poll(u.Got.Add);
            Check.Equal(1, u.SocketCount, "no reconnect after 4409");
            u.Lobby.Start(); // the player connects here again
            await u.Open(2);
            Check.Equal(2, u.SocketCount, "connected again");

            var v = new Setup();
            int loggedOut = 0;
            v.Api.LoggedOut += () => loggedOut++;
            await v.Open();
            v.Socket(1).Close(4403, "banned");
            await v.Until(() => v.Got.OfType<LobbyStopped>().Any(), "stopped");
            Check.Equal(LobbyStopReason.LoggedOut, v.Got.OfType<LobbyStopped>().Single().Reason, "logged out");
            await v.Until(() => loggedOut == 1, "LoggedOut of the api");
            Check.True(!v.Api.IsLoggedIn && v.Store.Load() == null, "the tokens of the banned account are gone");

            var w = new Setup();
            await w.Open();
            w.Socket(1).Break();
            await w.Until(() => w.Got.OfType<LobbyReconnecting>().Any(), "after a broken socket");
            Check.Equal(0, w.Got.OfType<LobbyReconnecting>().Single().CloseStatus, "no status");
            Check.True(w.Socket(1).Aborted, "aborted");
            await w.Open(2);
        }

        static async Task Tokens()
        {
            var t = new Setup();
            int refreshes = 0;
            t.Http.Handle = r =>
            {
                if (!r.Url.EndsWith("/auth/refresh")) return FakeHttp.Error(500, "UNEXPECTED");
                refreshes++;
                return FakeHttp.Json(200, FakeHttp.Tokens("a" + (refreshes + 1), "r" + (refreshes + 1)));
            };
            await t.Open();
            t.Socket(1).Close(4401, "token expired");
            await t.Until(() => t.SocketCount == 2 && t.Socket(2).Url != null, "the next socket");
            Check.Equal(1, refreshes, "one refresh");
            Check.True(t.Socket(2).Url.Contains("access_token=a2&"), "the new token: " + t.Socket(2).Url);
            Check.Equal(0, t.Got.OfType<LobbyReconnecting>().Single().RetryInMs, "at once");
            await t.Open(2);

            // a refused handshake: one refresh, then the next try
            var u = new Setup();
            u.Http.Handle = t.Http.Handle;
            refreshes = 0;
            u.ConnectErrors.Enqueue(new TanioNetworkException("WebSocket connect: The server returned status code '401' when status code '101' was expected."));
            await u.Open(2);
            Check.Equal(1, refreshes, "a refresh after 401");
            Check.True(u.Socket(2).Url.Contains("access_token=a2&"), "with the new token");
            Check.Equal(0, u.Got.OfType<LobbyReconnecting>().Count(), "no wait");

            // 403 twice: a refresh once, then the waits
            var v = new Setup();
            v.Http.Handle = t.Http.Handle;
            refreshes = 0;
            for (int i = 0; i < 3; i++)
            {
                v.ConnectErrors.Enqueue(new TanioNetworkException("The server returned status code '403' when status code '101' was expected."));
            }
            await v.Open(4);
            Check.Equal(1, refreshes, "one refresh for 403");
            Check.Equal(2, v.Got.OfType<LobbyReconnecting>().Count(), "then waits");

            // a banned account: the refresh is refused
            var w = new Setup();
            w.Http.Handle = r => FakeHttp.Error(401, ErrorCodes.AUTH_REFRESH_INVALID);
            w.ConnectErrors.Enqueue(new TanioNetworkException("The server returned status code '403' when status code '101' was expected."));
            w.Lobby.Start();
            await w.Until(() => w.Got.OfType<LobbyStopped>().Any(), "stopped");
            Check.Equal(LobbyStopReason.LoggedOut, w.Got.OfType<LobbyStopped>().Single().Reason, "logged out");
            Check.True(!w.Api.IsLoggedIn, "the tokens are gone");

            // the token ends soon: refreshed before the connect
            var x = new Setup();
            x.Http.Handle = t.Http.Handle;
            refreshes = 0;
            x.Now = Start.AddMinutes(29);
            await x.Open();
            Check.True(x.Socket(1).Url.Contains("access_token=a2&"), "a fresh token for the connect");

            // CLIENT_TOO_OLD at the refresh
            var y = new Setup();
            y.Http.Handle = r => FakeHttp.Error(426, ErrorCodes.CLIENT_TOO_OLD);
            y.Now = Start.AddMinutes(29);
            y.Lobby.Start();
            await y.Until(() => y.Got.OfType<LobbyStopped>().Any(), "stopped");
            Check.Equal(LobbyStopReason.UpdateNeeded, y.Got.OfType<LobbyStopped>().Single().Reason, "an update");
        }

        static async Task Timers()
        {
            var t = new Setup();
            int refreshes = 0;
            t.Http.Handle = r =>
            {
                refreshes++;
                return FakeHttp.Json(200, FakeHttp.Tokens("a" + (refreshes + 1), "r" + (refreshes + 1)));
            };
            await t.Open();
            await t.Api.RefreshAsync("a1"); // a REST call refreshed
            t.Lobby.Poll(t.Got.Add);
            JsonValue auth = await t.NextSent(1);
            Check.Equal(J("{'t':'auth','rid':1,'d':{'accessToken':'a2'}}"), auth.ToJson(), "auth with the new token");
            int before = t.Got.Count;
            t.Socket(1).Text(J("{'t':'ok','rid':1}"));
            await Task.Delay(30);
            t.Lobby.Poll(t.Got.Add);
            Check.Equal(before, t.Got.Count, "the ok of auth isn't handed out");
            Check.Equal(0, t.Lobby.WaitingAnswers, "and it was taken");
            Check.Equal(0, t.Lobby.InternalErrors, "auth was taken");

            // the token ends within 2 minutes: the lobby refreshes by itself
            t.Now = Start.AddMinutes(29);
            t.Ms += 30000;
            await t.Until(() => refreshes == 2 && t.Sent().Count == 2, "a refresh and its auth");
            Check.Equal("a3", t.Sent()[1]["d"]["accessToken"].AsString(), "auth again");
            t.Socket(1).Text(J("{'t':'ok','rid':2}"));
            await t.Until(() => t.Lobby.WaitingAnswers == 0, "the ok of the second auth");

            // ping, pong, and a dead socket
            t.Lobby.PingEveryMs = 15000;
            t.Ms += 15000;
            t.Lobby.Poll(t.Got.Add);
            await t.Until(() => t.Socket(1).SentNow().Any(b => Encoding.UTF8.GetString(b) == "{\"t\":\"ping\"}"), "a ping");
            Check.True(t.Lobby.WaitingForPong, "waiting for the pong");
            t.Socket(1).Text(J("{'t':'pong'}"));
            await t.Until(() => !t.Lobby.WaitingForPong, "the pong");
            t.Ms += 15000;
            t.Lobby.Poll(t.Got.Add); // the second ping
            t.Ms += 19999;
            t.Lobby.Poll(t.Got.Add);
            Check.True(t.Lobby.IsOpen, "still open 19.999 s after the ping");
            t.Ms += 1;
            await t.Until(() => t.Got.OfType<LobbyReconnecting>().Any(), "dead");
            Check.True(t.Socket(1).Aborted, "the dead socket is aborted");
            Check.True(t.Got.OfType<LobbyReconnecting>().Single().Text.Contains("nothing heard"), "why");
            Check.Equal("HelloPush,LobbyReconnecting", string.Join(",", t.Got.Select(m => m.GetType().Name)), "nothing else");
            t.Lobby.PingEveryMs = 0;
            await t.Open(2);

            // a request without an answer in 10 s: it fails, and the socket is taken as dead
            Task late = t.Lobby.EmoteAsync(LobbyTo.Friend(7), 3);
            Check.Equal("friend:7", (await t.NextSent(1, 2))["d"]["to"].AsString(), "to a friend");
            t.Ms += 10000;
            await t.Until(() => late.IsCompleted && t.Got.OfType<LobbyReconnecting>().Count() == 2, "the timeout");
            Check.True(late.IsFaulted, "failed");
            Check.True(t.Socket(2).Aborted, "aborted");
        }

        static async Task Limits()
        {
            var t = new Setup();
            Task early = t.Lobby.ChatQuickAsync(LobbyTo.Party, 1);
            t.Lobby.Poll(t.Got.Add);
            Check.True(early.IsFaulted && early.Exception.InnerException is TanioNetworkException, "not connected");
            await t.Open();
            var tasks = new List<Task>();
            for (int i = 0; i < 16; i++) tasks.Add(t.Lobby.ChatQuickAsync(LobbyTo.Party, 1));
            t.Lobby.Poll(t.Got.Add);
            var tooFast = tasks[15].Exception.InnerException as TanioApiException;
            Check.True(tooFast != null && tooFast.Code == ErrorCodes.LOBBY_TOO_FAST, "the 16th in a second");
            Check.True(tasks.Take(15).All(x => !x.IsCompleted), "the others are sent");
            t.Ms += 1000;
            Task next = t.Lobby.ChatQuickAsync(LobbyTo.Party, 1);
            Task big = t.Lobby.SendAsync("x", w => w.Name("text").String(new string('x', 5000)));
            t.Lobby.Poll(t.Got.Add);
            Check.True(!next.IsCompleted, "a second later again");
            Check.True(big.IsFaulted && big.Exception.InnerException is ArgumentException, "over 4 KB");

            t.Lobby.Stop();
            await t.Until(() => t.Got.OfType<LobbyStopped>().Any() && next.IsCompleted, "stopped");
            Check.Equal(LobbyStopReason.Stopped, t.Got.OfType<LobbyStopped>().Single().Reason, "stopped by the game");
            Check.True(t.Got.Last() is LobbyStopped, "LobbyStopped is the last");
            Check.True(next.IsFaulted && tasks[0].IsFaulted, "the waiting requests failed");
            await t.Until(() => t.Socket(1).ClosedWith == 1000, "the Close with 1000");
            Check.True(!t.Lobby.IsOpen, "closed");

            t.Lobby.Start();
            await t.Open(2);
            Task last = t.Lobby.ChatQuickAsync(LobbyTo.Party, 1);
            t.Lobby.Dispose();
            Check.True(last.IsFaulted, "a request fails at the dispose");
            Check.Equal(0, t.Lobby.Poll(t.Got.Add), "nothing after the dispose");
            Check.Throws<ObjectDisposedException>(() => t.Lobby.Start(), "no start after the dispose");

            var u = new Setup();
            u.Api.ForgetTokens();
            u.Lobby.Start();
            await u.Until(() => u.Got.OfType<LobbyStopped>().Any(), "stopped");
            Check.Equal(LobbyStopReason.LoggedOut, u.Got.OfType<LobbyStopped>().Single().Reason, "nobody logged in");
            var v = new Setup();
            await v.Open();
            v.Api.ForgetTokens(); // a logout of the game
            await v.Until(() => v.Got.OfType<LobbyStopped>().Any(), "stopped after the logout");
            await v.Until(() => v.Socket(1).ClosedWith == 1000, "closed with 1000");
        }

        static async Task Edges()
        {
            var f = new Setup();
            f.Lobby.FrozenAfterMs = 2000;
            await f.Open();
            Task chat = f.Lobby.ChatQuickAsync(LobbyTo.Party, 1);
            await f.NextSent(1);
            f.Ms += 60000; // the app was in the background for a minute
            f.Lobby.Poll(f.Got.Add);
            Check.True(!chat.IsCompleted && f.Lobby.IsOpen, "a freeze doesn't count for the answer's 10 s");
            for (int i = 0; i < 9; i++)
            {
                f.Ms += 1000;
                f.Lobby.Poll(f.Got.Add);
            }
            Check.True(!chat.IsCompleted, "9 s of polling");
            f.Ms += 1000;
            await f.Until(() => chat.IsCompleted && f.Got.OfType<LobbyReconnecting>().Any(), "10 s of polling: no answer, dead");

            var c = new Setup();
            await c.Open();
            c.Socket(1).SendGate = new TaskCompletionSource<bool>();
            Task waiting = c.Lobby.ChatQuickAsync(LobbyTo.Party, 1);
            await c.Until(() => c.Socket(1).Busy, "the send waits at the gate"); // else the Close may come first, on a busy machine
            c.Socket(1).Close(4410, "admin");
            await c.Until(() => c.Got.OfType<LobbyReconnecting>().Any(), "the end");
            await Task.Delay(20);
            Check.Equal(-1, c.Socket(1).ClosedWith, "no Close while the send waits");
            c.Socket(1).SendGate.SetResult(true);
            await c.Until(() => c.Socket(1).ClosedWith == 4410, "the Close after the send");
            Check.Equal(0, c.Socket(1).Overlaps.Count, "one send at a time: " + string.Join(",", c.Socket(1).Overlaps));
            Check.True(waiting.IsFaulted, "the request failed");

            var s = new Setup();
            s.HoldConnect = true;
            s.Lobby.Start();
            await s.Until(() => s.Socket(1) != null && s.Socket(1).Url != null, "connecting");
            s.Lobby.Stop();
            await s.Until(() => s.Got.OfType<LobbyStopped>().Any(), "stopped");
            await s.Until(() => s.Socket(1).Aborted, "the connect aborted");
            await Task.Delay(30);
            Check.Equal(1, s.SocketCount, "no other socket");
            Check.Equal("LobbyStopped", string.Join(",", s.Got.Select(m => m.GetType().Name)), "only LobbyStopped");
            Check.Equal("wss://game.test/ws/lobby?…", SystemWebSocket.WithoutQuery(s.Socket(1).Url), "no token in an error text");
        }

        static async Task Recovery()
        {
            // no hello: the socket is taken as dead after ConnectTimeoutSeconds
            var n = new Setup();
            n.Lobby.Start();
            await n.Until(() => { n.Ms += 1000; return n.Got.OfType<LobbyReconnecting>().Any(); }, "no hello");
            Check.True(n.Got.OfType<LobbyReconnecting>().Single().Text.Contains("no hello in 10 s"), "why");
            Check.True(n.Socket(1).Aborted, "aborted");
            await n.Open(2);

            // a hello that doesn't fit this client: an UnknownPush, and the connection is open
            var b = new Setup();
            b.Lobby.Start();
            await b.Until(() => b.Socket(1) != null && b.Socket(1).Url != null, "socket 1");
            b.Socket(1).Text(J("{'t':'hello','d':{'me':5}}"));
            await b.Until(() => b.Got.Count == 1 && b.Lobby.IsOpen, "open");
            Check.True(b.Got[0] is UnknownPush && b.Got[0].Type == "hello", "an UnknownPush: " + b.Got[0].GetType().Name);

            // 4401 and a refresh that fails: one LobbyReconnecting, then the next connect with the token the client has
            var r = new Setup();
            r.Http.Handle = q => FakeHttp.Error(500, "INTERNAL");
            await r.Open();
            r.Socket(1).Close(4401, "token expired");
            await r.Open(2);
            Check.Equal(1, r.Http.Count("/auth/refresh"), "one refresh");
            Check.Equal("HelloPush,LobbyReconnecting,HelloPush", string.Join(",", r.Got.Select(m => m.GetType().Name)), "one LobbyReconnecting");
            Check.True(r.Socket(2).Url.Contains("access_token=a1&"), "the token of before");

            // a refused handshake and a refresh that fails: the next refused handshake refreshes again
            var h = new Setup();
            int calls = 0;
            h.Http.Handle = q => ++calls == 1 ? FakeHttp.Error(500, "INTERNAL") : FakeHttp.Json(200, FakeHttp.Tokens("a2", "r2"));
            for (int i = 0; i < 2; i++)
            {
                h.ConnectErrors.Enqueue(new TanioNetworkException("The server returned status code '401' when status code '101' was expected."));
            }
            await h.Open(3);
            Check.Equal(2, h.Http.Count("/auth/refresh"), "a refresh after each 401");
            Check.True(h.Socket(3).Url.Contains("access_token=a2&"), "the new token");
            Check.Equal(1, h.Got.OfType<LobbyReconnecting>().Count(), "a wait after the failed refresh only");

            // AWAY is sent again on the next connection; its refusal is counted, not handed out
            var a = new Setup();
            await a.Open();
            Task away = a.Lobby.PresenceSetAsync(PresenceStatus.Away);
            Check.Equal(J("{'t':'presence.set','rid':1,'d':{'status':'AWAY'}}"), (await a.NextSent(1)).ToJson(), "AWAY");
            a.Socket(1).Text(J("{'t':'ok','rid':1}"));
            await a.Until(() => away.IsCompleted, "its ok");
            a.Socket(1).Close(1001, "restart");
            await a.Open(2);
            JsonValue again = await a.NextSent(1, 2);
            Check.Equal("presence.set", again["t"].AsString(), "AWAY again after the hello");
            Check.Equal("AWAY", again["d"]["status"].AsString(), "its status");
            int before = a.Got.Count;
            a.Socket(2).Text(J("{'t':'error','rid':" + again["rid"].AsLong() + ",'d':{'code':'VALIDATION_FAILED','message':'x'}}"));
            await a.Until(() => a.Lobby.InternalErrors == 1, "the refusal counted");
            Check.Equal(before, a.Got.Count, "and not handed out");
            Task online = a.Lobby.PresenceSetAsync(PresenceStatus.Online);
            long rid = (await a.NextSent(2, 2))["rid"].AsLong();
            a.Socket(2).Text(J("{'t':'ok','rid':" + rid + "}"));
            await a.Until(() => online.IsCompleted, "ONLINE");
            a.Socket(2).Close(1001, "restart");
            await a.Open(3);
            await Task.Delay(20);
            Check.Equal(0, a.Sent(3).Count, "ONLINE isn't sent again (a new socket is ONLINE)");

            // another account logs in without a logout: the socket closes, and the next one has the new account's token
            var x = new Setup();
            x.Http.Handle = q => FakeHttp.Json(200, FakeHttp.Tokens("b1", "s1", 1800, 43));
            await x.Open();
            await x.Api.Auth.LoginAsync(new LoginRequest { Username = "other", Password = "secret-123", ClientVersion = "1" });
            await x.Until(() => x.Got.OfType<LobbyReconnecting>().Any(), "the end of the old account's socket");
            Check.Equal(0, x.Got.OfType<LobbyReconnecting>().Single().RetryInMs, "at once");
            await x.Until(() => x.Socket(1).ClosedWith == 1000, "closed with 1000");
            Check.Equal(0, x.Sent(1).Count, "no auth of the new account on the old socket");
            await x.Open(2);
            Check.True(x.Socket(2).Url.Contains("access_token=b1&"), "the new account's token: " + x.Socket(2).Url);
        }

        static async Task SendTaskTimers()
        {
            // the game doesn't poll (Android in the background): the send task pings, and finds a dead socket
            var t = new Setup();
            t.Lobby.TimerEveryMs = 5;
            await t.Open();
            t.Lobby.PingEveryMs = 15000;
            t.Ms += 15000;
            for (int i = 0; i < 400 && t.Socket(1).SentNow().Count == 0; i++) await Task.Delay(5);
            Check.Equal("{\"t\":\"ping\"}", Encoding.UTF8.GetString(t.Socket(1).SentNow().Single()), "a ping without Poll");
            t.Ms += 20000;
            for (int i = 0; i < 400 && !t.Socket(1).Aborted; i++) await Task.Delay(5);
            Check.True(t.Socket(1).Aborted, "a dead socket found without Poll");
            await t.Until(() => t.Got.OfType<LobbyReconnecting>().Any(), "handed out at the next Poll");
            Check.True(t.Got.OfType<LobbyReconnecting>().Single().Text.Contains("nothing heard"), "why");

            // a freeze shifts the timers by its length, but not past now: a request sent after the last timer times out 10 s later
            var f = new Setup();
            f.Lobby.FrozenAfterMs = 2000;
            await f.Open();
            f.Lobby.Poll(f.Got.Add); // the last timer before the freeze
            f.Ms += 1500;
            Task chat = f.Lobby.ChatQuickAsync(LobbyTo.Party, 1);
            for (int i = 0; i < 400 && f.Sent().Count == 0; i++) await Task.Delay(5);
            f.Ms += 60000;
            f.Lobby.Poll(f.Got.Add); // 61.5 s since the last timer: a freeze
            for (int i = 0; i < 9; i++)
            {
                f.Ms += 1000;
                f.Lobby.Poll(f.Got.Add);
            }
            f.Ms += 999;
            f.Lobby.Poll(f.Got.Add);
            Check.True(!chat.IsCompleted && f.Lobby.IsOpen, "9.999 s after the freeze");
            f.Ms += 1;
            await f.Until(() => chat.IsCompleted, "10 s after the freeze");
            Check.True(chat.IsFaulted, "no answer");

            // a new socket after a long stop: its hello timer starts at the connect, not 10 minutes later
            var g = new Setup();
            g.Lobby.FrozenAfterMs = 2000;
            await g.Open();
            g.Lobby.Stop();
            g.Lobby.Poll(g.Got.Add);
            g.Ms += 600000;
            g.Lobby.Start();
            for (int i = 0; i < 400 && (g.Socket(2) == null || g.Socket(2).Url == null); i++) await Task.Delay(5);
            await Task.Delay(30); // connected, and no timer since the stop
            int polls = 0;
            await g.Until(() => { g.Ms += 1000; polls++; return g.Got.OfType<LobbyReconnecting>().Any(); }, "no hello");
            Check.True(polls <= 15, "no hello in about 10 s: " + polls + " polls");
        }

        static async Task Backlog()
        {
            // Android runs on in the background, Unity doesn't poll: at MaxWaitingMessages the socket closes, and waits for the game
            var t = new Setup();
            t.Lobby.MaxWaitingMessages = 5;
            t.Lobby.DrainCheckMs = 1;
            await t.Open();
            for (int i = 0; i < 6; i++) t.Socket(1).Text(J("{'t':'guild.updated','d':{'guildId':5}}"));
            for (int i = 0; i < 400 && t.Socket(1).ClosedWith != 1000; i++) await Task.Delay(5);
            Check.Equal(1000, t.Socket(1).ClosedWith, "closed with 1000, without Poll");
            await Task.Delay(50);
            Check.Equal(1, t.SocketCount, "no new socket while the game doesn't poll");
            await t.Until(() => t.Got.OfType<LobbyReconnecting>().Any(), "polled again");
            Check.Equal(5, t.Got.OfType<GuildUpdatedPush>().Count(), "the 5 that waited, nothing after the 5th");
            Check.True(t.Got.OfType<LobbyReconnecting>().Single().Text.Contains("didn't poll"), "why");
            await t.Open(2);

            // a continuation that runs inside Poll and asks again: the new answer waits for the next Poll, Poll ends
            var u = new Setup(); // not started: every request is refused, in the queue
            int tries = 0;
            Action again = null;
            again = () =>
            {
                if (++tries > 100) return;
                u.Lobby.ChatQuickAsync(LobbyTo.Party, 1).ContinueWith(done => again(), TaskContinuationOptions.ExecuteSynchronously);
            };
            again();
            u.Lobby.Poll(u.Got.Add);
            Check.True(tries <= 2, "one more try per Poll: " + tries);
            u.Lobby.Poll(u.Got.Add);
            Check.True(tries <= 3, "and one more: " + tries);

            // the refresh before the connect: a transport's own timeout (TaskCanceledException) is retried, not a stop
            var x = new Setup();
            x.Now = Start.AddMinutes(29);
            int calls = 0;
            x.Http.Handle = r => ++calls <= 3 ? Task.FromException<HttpResponseData>(new TaskCanceledException("the transport's timeout"))
                : FakeHttp.Json(200, FakeHttp.Tokens("a2", "r2"));
            await x.Open();
            Check.True(x.Socket(1).Url.Contains("access_token=a2&"), "connected after the next refresh");
            Check.Equal(1, x.Got.OfType<LobbyReconnecting>().Count(), "one wait");
        }

        static Task HandshakeTexts()
        {
            Check.Equal(401, LobbyConnection.HandshakeStatus(new Exception("x", new Exception("The server returned status code '401' when status code '101' was expected."))), ".NET");
            Check.Equal(403, LobbyConnection.HandshakeStatus(new Exception("The remote server returned an error: (403) Forbidden.")), "WebException");
            Check.Equal(503, LobbyConnection.HandshakeStatus(new Exception("status code 503")), "short");
            Check.Equal(0, LobbyConnection.HandshakeStatus(new Exception("Unable to connect to the remote server")), "no status");
            Check.Equal(0, LobbyConnection.HandshakeStatus(new Exception("port 4443 refused")), "no status in a number");
            return Task.CompletedTask;
        }
    }
}
