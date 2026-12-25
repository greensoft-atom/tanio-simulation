// Made by client/tools/gen_api.py from client/api/lobby.json. Don't change it here: change the Java code, write the OpenAPI
// again (OpenApiTest, -Dtanio.openapi.write=true) and run env/client.sh gen (docs/backend/csharp-client.md 4.2).

using System;
using System.Collections.Generic;
using System.Threading;
using System.Threading.Tasks;
using Tanio.Client.Json;

namespace Tanio.Client.Api
{
    public sealed partial class TanioApi
    {
        /// <summary>The calls of CatalogController in lobby-service.</summary>
        public CatalogCalls Catalog { get { return catalog ?? (catalog = new CatalogCalls(this)); } }
        CatalogCalls catalog;

        /// <summary>The calls of ContestController in lobby-service.</summary>
        public ContestCalls Contest { get { return contest ?? (contest = new ContestCalls(this)); } }
        ContestCalls contest;

        /// <summary>The calls of FriendController in lobby-service.</summary>
        public FriendCalls Friend { get { return friend ?? (friend = new FriendCalls(this)); } }
        FriendCalls friend;

        /// <summary>The calls of GuildController in lobby-service.</summary>
        public GuildCalls Guild { get { return guild ?? (guild = new GuildCalls(this)); } }
        GuildCalls guild;

        /// <summary>The calls of GuildWarController in lobby-service.</summary>
        public GuildWarCalls GuildWar { get { return guildWar ?? (guildWar = new GuildWarCalls(this)); } }
        GuildWarCalls guildWar;

        /// <summary>The calls of PlayController in lobby-service.</summary>
        public PlayCalls Play { get { return play ?? (play = new PlayCalls(this)); } }
        PlayCalls play;

        /// <summary>The calls of TournamentController in lobby-service.</summary>
        public TournamentCalls Tournament { get { return tournament ?? (tournament = new TournamentCalls(this)); } }
        TournamentCalls tournament;
    }

    /// <summary>The calls of CatalogController in lobby-service: api.Catalog.</summary>
    public sealed class CatalogCalls
    {
        readonly TanioApi api;

        internal CatalogCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>The quick-chat phrases (en, ko) and emotes that are switched on, with their version as the ETag</summary>
        /// <remarks>GET /api/v1/social/catalog</remarks>
        public Task<Catalog> CatalogAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/catalog", true);
            return api.SendAsync(request, r => Catalog.Read(r), cancel);
        }
    }

    /// <summary>The calls of ContestController in lobby-service: api.Contest.</summary>
    public sealed class ContestCalls
    {
        readonly TanioApi api;

        internal ContestCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>The contests that run (also while their prizes are paid), that come, and the last 10 that ended</summary>
        /// <remarks>GET /api/v1/social/contests</remarks>
        public Task<ContestViewsContestList> ListAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/contests", true);
            return api.SendAsync(request, r => ContestViewsContestList.Read(r), cancel);
        }

        /// <summary>One contest: rules, prizes, the first 100 (a running season: the order now, read again after 30 s, with the prize each place would get; from the close: the places) and my guild with its place or the ranked wars it still needs</summary>
        /// <remarks>GET /api/v1/social/contests/{id}</remarks>
        public Task<ContestView> ViewAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/contests/" + ApiRequest.Part(id), true);
            return api.SendAsync(request, r => ContestView.Read(r), cancel);
        }
    }

    /// <summary>The calls of FriendController in lobby-service: api.Friend.</summary>
    public sealed class FriendCalls
    {
        readonly TanioApi api;

        internal FriendCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>The receiver accepts: both are friends and get friend.added</summary>
        /// <remarks>POST /api/v1/social/friend-requests/{id}/accept</remarks>
        public Task<CardInfo> AcceptAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/friend-requests/" + ApiRequest.Part(id) + "/accept", true);
            return api.SendAsync(request, r => CardInfo.Read(r), cancel);
        }

        /// <summary>Block a player: ends the friendship and the requests; no presence, chat or invites between us. At most 500</summary>
        /// <remarks>PUT /api/v1/social/blocks/{accountId}</remarks>
        public Task BlockAsync(long accountId, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("PUT", "/api/v1/social/blocks/" + ApiRequest.Part(accountId), true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>The players I blocked, newest first</summary>
        /// <remarks>GET /api/v1/social/blocks</remarks>
        public Task<List<CardInfo>> BlocksAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/blocks", true);
            return api.SendAsync(request, r => r.ReadList(rr => CardInfo.Read(rr)), cancel);
        }

        /// <summary>The sender takes the request back</summary>
        /// <remarks>DELETE /api/v1/social/friend-requests/{id}</remarks>
        public Task CancelAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("DELETE", "/api/v1/social/friend-requests/" + ApiRequest.Part(id), true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>The receiver declines. The sender isn't told why; the request is gone for both</summary>
        /// <remarks>POST /api/v1/social/friend-requests/{id}/decline</remarks>
        public Task DeclineAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/friend-requests/" + ApiRequest.Part(id) + "/decline", true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>My friends with their cards, by name. Presence comes over the lobby socket (hello, presence)</summary>
        /// <remarks>GET /api/v1/social/friends</remarks>
        public Task<List<CardInfo>> FriendsAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/friends", true);
            return api.SendAsync(request, r => r.ReadList(rr => CardInfo.Read(rr)), cancel);
        }

        /// <summary>Remove a friend; both sides get friend.removed. Removing someone who isn't a friend changes nothing</summary>
        /// <remarks>DELETE /api/v1/social/friends/{accountId}</remarks>
        public Task RemoveAsync(long accountId, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("DELETE", "/api/v1/social/friends/" + ApiRequest.Part(accountId), true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>Ask for a friendship by nickname and tag, or by account id. If the other one asked already: friends at once</summary>
        /// <remarks>POST /api/v1/social/friend-requests</remarks>
        public Task<RequestAnswer> RequestAsync(NewFriendRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/friend-requests", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, r => RequestAnswer.Read(r), cancel);
        }

        /// <summary>My open requests, received and sent, newest first. They are open 30 days</summary>
        /// <remarks>GET /api/v1/social/friend-requests</remarks>
        public Task<FriendRequests> RequestsAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/friend-requests", true);
            return api.SendAsync(request, r => FriendRequests.Read(r), cancel);
        }

        /// <summary>Find players: Name#0042 exactly, or at least 3 first letters of a nickname. At most 20</summary>
        /// <remarks>GET /api/v1/social/players/search</remarks>
        public Task<List<CardInfo>> SearchAsync(string q, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/players/search", true);
            request.Query("q", q);
            return api.SendAsync(request, r => r.ReadList(rr => CardInfo.Read(rr)), cancel);
        }

        /// <summary>Lift a block</summary>
        /// <remarks>DELETE /api/v1/social/blocks/{accountId}</remarks>
        public Task UnblockAsync(long accountId, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("DELETE", "/api/v1/social/blocks/" + ApiRequest.Part(accountId), true);
            return api.SendAsync(request, cancel);
        }
    }

    /// <summary>The calls of GuildController in lobby-service: api.Guild.</summary>
    public sealed class GuildCalls
    {
        readonly TanioApi api;

        internal GuildCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>The leader or a vice lets the player in; it gets notify GUILD_ACCEPTED</summary>
        /// <remarks>POST /api/v1/social/guild/join-requests/{id}/accept</remarks>
        public Task AcceptAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/join-requests/" + ApiRequest.Part(id) + "/accept", true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>Accept an invite: a member at once (the level and the join policy don't matter)</summary>
        /// <remarks>POST /api/v1/social/guild-invites/{id}/accept</remarks>
        public Task<GuildCard> AcceptInviteAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild-invites/" + ApiRequest.Part(id) + "/accept", true);
            return api.SendAsync(request, r => GuildCard.Read(r), cancel);
        }

        /// <summary>The leader or a vice takes an invite back</summary>
        /// <remarks>DELETE /api/v1/social/guild/invites/{id}</remarks>
        public Task CancelInviteAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("DELETE", "/api/v1/social/guild/invites/" + ApiRequest.Part(id), true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>Take my request back</summary>
        /// <remarks>DELETE /api/v1/social/guild-join-requests/{id}</remarks>
        public Task CancelRequestAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("DELETE", "/api/v1/social/guild-join-requests/" + ApiRequest.Part(id), true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>The card of an active guild</summary>
        /// <remarks>GET /api/v1/social/guilds/{id}</remarks>
        public Task<GuildCard> CardAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/guilds/" + ApiRequest.Part(id), true);
            return api.SendAsync(request, r => GuildCard.Read(r), cancel);
        }

        /// <summary>Take the lead after 14 days without the leader: a vice; without vices, a member</summary>
        /// <remarks>POST /api/v1/social/guild/claim</remarks>
        public Task ClaimAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/claim", true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>Create a guild: level 10 and 500 blue gems. Status CREATING if the gems couldn't be settled yet</summary>
        /// <remarks>POST /api/v1/social/guilds</remarks>
        public Task<MyGuild> CreateAsync(NewGuildRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guilds", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, r => MyGuild.Read(r), cancel);
        }

        /// <summary>Decline an invite</summary>
        /// <remarks>POST /api/v1/social/guild-invites/{id}/decline</remarks>
        public Task DeclineInviteAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild-invites/" + ApiRequest.Part(id) + "/decline", true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>The leader disbands the guild when no other member is left. Name and tag are free again</summary>
        /// <remarks>DELETE /api/v1/social/guild</remarks>
        public Task DisbandAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("DELETE", "/api/v1/social/guild", true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>The leader pays members from the treasury, within the daily limit per player (guild.md §3)</summary>
        /// <remarks>POST /api/v1/social/guild/treasury/distribute (with an Idempotency-Key)</remarks>
        public Task<PayoutAnswer> DistributeAsync(DistributeRequest body, string idempotencyKey, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/treasury/distribute", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            if (string.IsNullOrEmpty(idempotencyKey)) throw new ArgumentException("an Idempotency-Key is needed");
            request.IdempotencyKey = idempotencyKey;
            return api.SendAsync(request, r => PayoutAnswer.Read(r), cancel);
        }

        /// <summary>The leader or a vice invites a player without a guild; it gets notify GUILD_INVITE. Open 7 days</summary>
        /// <remarks>POST /api/v1/social/guild/invites</remarks>
        public Task InviteAsync(AccountRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/invites", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, cancel);
        }

        /// <summary>My open invites and my open join requests, newest first</summary>
        /// <remarks>GET /api/v1/social/guild-invites</remarks>
        public Task<MyInvites> InvitesAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/guild-invites", true);
            return api.SendAsync(request, r => MyInvites.Read(r), cancel);
        }

        /// <summary>Join: OPEN at once; REQUEST opens a request (7 days, at most 5 open); CLOSED only by invite</summary>
        /// <remarks>POST /api/v1/social/guilds/{id}/join-requests</remarks>
        public Task<JoinAnswer> JoinAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guilds/" + ApiRequest.Part(id) + "/join-requests", true);
            return api.SendAsync(request, r => JoinAnswer.Read(r), cancel);
        }

        /// <summary>Kick: the leader anybody, a vice only members. 24 h before another guild; notify GUILD_KICKED</summary>
        /// <remarks>POST /api/v1/social/guild/members/{id}/kick</remarks>
        public Task KickAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/members/" + ApiRequest.Part(id) + "/kick", true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>Leave: 24 h before another guild. The leader gives the lead away first; a leader alone disbands the guild</summary>
        /// <remarks>POST /api/v1/social/guild/leave</remarks>
        public Task LeaveAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/leave", true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>My guild: members with roles and presence; open requests and invites for the leader and the vices</summary>
        /// <remarks>GET /api/v1/social/guild</remarks>
        public Task<MyGuild> MineAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/guild", true);
            return api.SendAsync(request, r => MyGuild.Read(r), cancel);
        }

        /// <summary>The leader or a vice rejects a request</summary>
        /// <remarks>POST /api/v1/social/guild/join-requests/{id}/reject</remarks>
        public Task RejectAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/join-requests/" + ApiRequest.Part(id) + "/reject", true);
            return api.SendAsync(request, cancel);
        }

        /// <summary>The leader makes a member a vice (at most 2) or a vice a member</summary>
        /// <remarks>POST /api/v1/social/guild/members/{id}/role</remarks>
        public Task RoleAsync(long id, RoleRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/members/" + ApiRequest.Part(id) + "/role", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, cancel);
        }

        /// <summary>Find active guilds: name or tag starting with the query (2 or more characters), or the biggest. At most 20</summary>
        /// <remarks>GET /api/v1/social/guilds</remarks>
        public Task<List<GuildCard>> SearchAsync(string query = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/guilds", true);
            request.Query("query", query);
            return api.SendAsync(request, r => r.ReadList(rr => GuildCard.Read(rr)), cancel);
        }

        /// <summary>The leader changes the join policy or the lowest level</summary>
        /// <remarks>PATCH /api/v1/social/guild</remarks>
        public Task<GuildCard> SettingsAsync(GuildSettingsRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("PATCH", "/api/v1/social/guild", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, r => GuildCard.Read(r), cancel);
        }

        /// <summary>The leader gives the lead to a member and becomes a vice (a member if there are 2 vices)</summary>
        /// <remarks>POST /api/v1/social/guild/transfer</remarks>
        public Task TransferAsync(AccountRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/transfer", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, cancel);
        }

        /// <summary>The treasury of my guild: blue gems, today's income from matches and the ledger, newest first</summary>
        /// <remarks>GET /api/v1/social/guild/treasury</remarks>
        public Task<TreasuryInfo> TreasuryAsync(int? limit = null, long? cursor = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/guild/treasury", true);
            request.Query("limit", limit);
            request.Query("cursor", cursor);
            return api.SendAsync(request, r => TreasuryInfo.Read(r), cancel);
        }
    }

    /// <summary>The calls of GuildWarController in lobby-service: api.GuildWar.</summary>
    public sealed class GuildWarCalls
    {
        readonly TanioApi api;

        internal GuildWarCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>Leader or vice of the challenged guild: yes to a challenge at a time (AGREED). The leaders and vices of who challenged get notify GUILD_CHALLENGE_AGREED; from 5 min before the time to 10 min after it the opener of the challenged guild's squad starts it with squad.accept</summary>
        /// <remarks>POST /api/v1/social/guild/challenges/{id}/agree</remarks>
        public Task<ChallengeInfo> AgreeAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/challenges/" + ApiRequest.Part(id) + "/agree", true);
            return api.SendAsync(request, r => ChallengeInfo.Read(r), cancel);
        }

        /// <summary>A guild board, the top 100 with their tiers, read again after 30 s: rating (Elo of the rated wars in this season), week or season-points (guild points of this game week or season)</summary>
        /// <remarks>GET /api/v1/social/guild-boards</remarks>
        public Task<GuildBoard> BoardAsync(string board = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/guild-boards", true);
            request.Query("board", board);
            return api.SendAsync(request, r => GuildBoard.Read(r), cancel);
        }

        /// <summary>Leader or vice: who challenged takes back an open challenge, or either guild calls off an agreed one before its time. The other guild's leaders and vices get notify GUILD_CHALLENGE_CANCELLED (after the reminder every member of both guilds)</summary>
        /// <remarks>POST /api/v1/social/guild/challenges/{id}/cancel</remarks>
        public Task<ChallengeInfo> CancelAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/challenges/" + ApiRequest.Part(id) + "/cancel", true);
            return api.SendAsync(request, r => ChallengeInfo.Read(r), cancel);
        }

        /// <summary>Leader or vice: challenge another guild to a friendly match, 5 v 5 or 10 v 10, KILLS (default) or DOMINATION, NORMAL (default) or EQUAL stats; for now (open 10 min) or startsAt a full minute 15 min to 7 days ahead (the minute of now + 15 min counts; answered within 24 h, before its time). At most 5 pending, one to the same guild. Its leader and vices get notify GUILD_CHALLENGE</summary>
        /// <remarks>POST /api/v1/social/guild/challenges</remarks>
        public Task<ChallengeInfo> ChallengeAsync(ChallengeRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/challenges", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, r => ChallengeInfo.Read(r), cancel);
        }

        /// <summary>The pending challenges that my guild sent or got (OPEN, or AGREED at a time), oldest first</summary>
        /// <remarks>GET /api/v1/social/guild/challenges</remarks>
        public Task<List<ChallengeInfo>> ChallengesAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/guild/challenges", true);
            return api.SendAsync(request, r => r.ReadList(rr => ChallengeInfo.Read(rr)), cancel);
        }

        /// <summary>Leader or vice of the challenged guild: no to an open challenge. Who challenged gets notify GUILD_CHALLENGE_DECLINED</summary>
        /// <remarks>POST /api/v1/social/guild/challenges/{id}/decline</remarks>
        public Task<ChallengeInfo> DeclineAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/challenges/" + ApiRequest.Part(id) + "/decline", true);
            return api.SendAsync(request, r => ChallengeInfo.Read(r), cancel);
        }

        /// <summary>Any member: the guild matches of my guild, newest first, with their sides and results</summary>
        /// <remarks>GET /api/v1/social/guild/matches</remarks>
        public Task<PageResponseGuildMatchInfo> MatchesAsync(int? limit = null, long? cursor = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/social/guild/matches", true);
            request.Query("limit", limit);
            request.Query("cursor", cursor);
            return api.SendAsync(request, r => PageResponseGuildMatchInfo.Read(r), cancel);
        }
    }

    /// <summary>The calls of PlayController in lobby-service: api.Play.</summary>
    public sealed class PlayCalls
    {
        readonly TanioApi api;

        internal PlayCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>A seat in a game and the ticket for it, valid 30 s. Then open wsPath and send Hello with the ticket. With friendId: a seat in the room where that friend plays this mode now</summary>
        /// <remarks>POST /api/v1/play</remarks>
        public Task<PlayAnswer> PlayAsync(PlayRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/play", true);
            if (body == null) throw new ArgumentNullException("body");
            if (body.GameDataVersion == 0) body.GameDataVersion = api.Options.GameDataVersion;
            request.Json(w => body.Write(w));
            return api.SendAsync(request, r => PlayAnswer.Read(r), cancel);
        }
    }

    /// <summary>The calls of TournamentController in lobby-service: api.Tournament.</summary>
    public sealed class TournamentCalls
    {
        readonly TanioApi api;

        internal TournamentCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>My guild is present: from 20 to 5 minutes before the start. From then on until it is out it can't queue, challenge or accept a challenge</summary>
        /// <remarks>POST /api/v1/social/guild/contests/{id}/check-in</remarks>
        public Task<TournamentsEntryInfo> CheckInAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("POST", "/api/v1/social/guild/contests/" + ApiRequest.Part(id) + "/check-in", true);
            return api.SendAsync(request, r => TournamentsEntryInfo.Read(r), cancel);
        }

        /// <summary>Register my guild's roster, or change it, until registration closes; beyond maxGuilds it waits, in the order of registration</summary>
        /// <remarks>PUT /api/v1/social/guild/contests/{id}/entry</remarks>
        public Task<TournamentsEntryInfo> RegisterAsync(long id, TournamentControllerEntryRequest body, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("PUT", "/api/v1/social/guild/contests/" + ApiRequest.Part(id) + "/entry", true);
            if (body == null) throw new ArgumentNullException("body");
            request.Json(w => body.Write(w));
            return api.SendAsync(request, r => TournamentsEntryInfo.Read(r), cancel);
        }

        /// <summary>My guild leaves the tournament, until 5 minutes before the start</summary>
        /// <remarks>DELETE /api/v1/social/guild/contests/{id}/entry</remarks>
        public Task WithdrawAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("DELETE", "/api/v1/social/guild/contests/" + ApiRequest.Part(id) + "/entry", true);
            return api.SendAsync(request, cancel);
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class AccountRequest : IJsonObject
    {
        public long AccountId { get; set; }

        /// <summary>Reads one AccountRequest, or null.</summary>
        public static AccountRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new AccountRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("accountId").Long(AccountId);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class CardInfo : IJsonObject
    {
        public long AccountId { get; set; }
        public string Avatar { get; set; }
        public int Level { get; set; }
        public string Name { get; set; }
        public int VipLevel { get; set; }

        /// <summary>Reads one CardInfo, or null.</summary>
        public static CardInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new CardInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadLong(); break;
                    case "avatar": o.Avatar = r.ReadString(); break;
                    case "level": o.Level = r.ReadInt(); break;
                    case "name": o.Name = r.ReadString(); break;
                    case "vipLevel": o.VipLevel = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("accountId").Long(AccountId);
            if (Avatar != null) { w.Name("avatar"); w.String(Avatar); }
            w.Name("level").Long(Level);
            if (Name != null) { w.Name("name"); w.String(Name); }
            w.Name("vipLevel").Long(VipLevel);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class Catalog : IJsonObject
    {
        public List<CatalogCommand> Commands { get; set; }
        public List<CatalogEmote> Emotes { get; set; }
        public List<CatalogPhrase> Phrases { get; set; }
        public string Version { get; set; }

        /// <summary>Reads one Catalog, or null.</summary>
        public static Catalog Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new Catalog();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "commands": o.Commands = r.ReadList(rr => CatalogCommand.Read(rr)); break;
                    case "emotes": o.Emotes = r.ReadList(rr => CatalogEmote.Read(rr)); break;
                    case "phrases": o.Phrases = r.ReadList(rr => CatalogPhrase.Read(rr)); break;
                    case "version": o.Version = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Commands != null) { w.Name("commands"); w.List(Commands, (ww, vv) => ww.Object(vv)); }
            if (Emotes != null) { w.Name("emotes"); w.List(Emotes, (ww, vv) => ww.Object(vv)); }
            if (Phrases != null) { w.Name("phrases"); w.List(Phrases, (ww, vv) => ww.Object(vv)); }
            if (Version != null) { w.Name("version"); w.String(Version); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class CatalogCommand : IJsonObject
    {
        public string Code { get; set; }
        public int Id { get; set; }
        public bool NeedsPing { get; set; }
        public Dictionary<string, string> Text { get; set; }

        /// <summary>Reads one CatalogCommand, or null.</summary>
        public static CatalogCommand Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new CatalogCommand();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "code": o.Code = r.ReadString(); break;
                    case "id": o.Id = r.ReadInt(); break;
                    case "needsPing": o.NeedsPing = r.ReadBool(); break;
                    case "text": o.Text = r.ReadMap(rr => rr.ReadString()); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Code != null) { w.Name("code"); w.String(Code); }
            w.Name("id").Long(Id);
            w.Name("needsPing").Bool(NeedsPing);
            if (Text != null) { w.Name("text"); w.Map(Text, (ww, vv) => ww.String(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class CatalogEmote : IJsonObject
    {
        public string Code { get; set; }
        public int Id { get; set; }
        public string Sprite { get; set; }

        /// <summary>Reads one CatalogEmote, or null.</summary>
        public static CatalogEmote Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new CatalogEmote();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "code": o.Code = r.ReadString(); break;
                    case "id": o.Id = r.ReadInt(); break;
                    case "sprite": o.Sprite = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Code != null) { w.Name("code"); w.String(Code); }
            w.Name("id").Long(Id);
            if (Sprite != null) { w.Name("sprite"); w.String(Sprite); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class CatalogPhrase : IJsonObject
    {
        public string Code { get; set; }
        public int Id { get; set; }
        public Dictionary<string, string> Text { get; set; }

        /// <summary>Reads one CatalogPhrase, or null.</summary>
        public static CatalogPhrase Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new CatalogPhrase();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "code": o.Code = r.ReadString(); break;
                    case "id": o.Id = r.ReadInt(); break;
                    case "text": o.Text = r.ReadMap(rr => rr.ReadString()); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Code != null) { w.Name("code"); w.String(Code); }
            w.Name("id").Long(Id);
            if (Text != null) { w.Name("text"); w.Map(Text, (ww, vv) => ww.String(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class ChallengeInfo : IJsonObject
    {
        public long ChallengeId { get; set; }
        public DateTime? CreatedAt { get; set; }
        public long CreatedBy { get; set; }
        public DateTime? ExpiresAt { get; set; }
        public GuildBadge From { get; set; }
        public long? GuildMatchId { get; set; }
        public int PlayersPerSide { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see RuleSetRaw.</summary>
        public RuleSet RuleSet { get; set; }
        /// <summary>The text of RuleSet as the server sent it.</summary>
        public string RuleSetRaw { get; set; }
        public DateTime? StartsAt { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see StatPolicyRaw.</summary>
        public StatPolicy StatPolicy { get; set; }
        /// <summary>The text of StatPolicy as the server sent it.</summary>
        public string StatPolicyRaw { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see StatusRaw.</summary>
        public GuildChallengeStatus Status { get; set; }
        /// <summary>The text of Status as the server sent it.</summary>
        public string StatusRaw { get; set; }
        public GuildBadge To { get; set; }

        /// <summary>Reads one ChallengeInfo, or null.</summary>
        public static ChallengeInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ChallengeInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "challengeId": o.ChallengeId = r.ReadLong(); break;
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "createdBy": o.CreatedBy = r.ReadLong(); break;
                    case "expiresAt": o.ExpiresAt = r.ReadNullableDateTime(); break;
                    case "from": o.From = GuildBadge.Read(r); break;
                    case "guildMatchId": o.GuildMatchId = r.ReadNullableLong(); break;
                    case "playersPerSide": o.PlayersPerSide = r.ReadInt(); break;
                    case "ruleSet": o.RuleSetRaw = r.ReadString(); o.RuleSet = EnumText.ParseRuleSet(o.RuleSetRaw); break;
                    case "startsAt": o.StartsAt = r.ReadNullableDateTime(); break;
                    case "statPolicy": o.StatPolicyRaw = r.ReadString(); o.StatPolicy = EnumText.ParseStatPolicy(o.StatPolicyRaw); break;
                    case "status": o.StatusRaw = r.ReadString(); o.Status = EnumText.ParseGuildChallengeStatus(o.StatusRaw); break;
                    case "to": o.To = GuildBadge.Read(r); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("challengeId").Long(ChallengeId);
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            w.Name("createdBy").Long(CreatedBy);
            if (ExpiresAt.HasValue) w.Name("expiresAt").DateTime(ExpiresAt.Value);
            if (From != null) { w.Name("from"); w.Object(From); }
            if (GuildMatchId.HasValue) w.Name("guildMatchId").Long(GuildMatchId.Value);
            w.Name("playersPerSide").Long(PlayersPerSide);
            if (RuleSet != 0 || RuleSetRaw != null) w.Name("ruleSet").String(RuleSet != 0 ? EnumText.Text(RuleSet) : RuleSetRaw);
            if (StartsAt.HasValue) w.Name("startsAt").DateTime(StartsAt.Value);
            if (StatPolicy != 0 || StatPolicyRaw != null) w.Name("statPolicy").String(StatPolicy != 0 ? EnumText.Text(StatPolicy) : StatPolicyRaw);
            if (Status != 0 || StatusRaw != null) w.Name("status").String(Status != 0 ? EnumText.Text(Status) : StatusRaw);
            if (To != null) { w.Name("to"); w.Object(To); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class ChallengeRequest : IJsonObject
    {
        public long GuildId { get; set; }
        public int PlayersPerSide { get; set; }
        public string RuleSet { get; set; }
        public DateTime? StartsAt { get; set; }
        public string StatPolicy { get; set; }

        /// <summary>Reads one ChallengeRequest, or null.</summary>
        public static ChallengeRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ChallengeRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "guildId": o.GuildId = r.ReadLong(); break;
                    case "playersPerSide": o.PlayersPerSide = r.ReadInt(); break;
                    case "ruleSet": o.RuleSet = r.ReadString(); break;
                    case "startsAt": o.StartsAt = r.ReadNullableDateTime(); break;
                    case "statPolicy": o.StatPolicy = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("guildId").Long(GuildId);
            w.Name("playersPerSide").Long(PlayersPerSide);
            if (RuleSet != null) { w.Name("ruleSet"); w.String(RuleSet); }
            if (StartsAt.HasValue) w.Name("startsAt").DateTime(StartsAt.Value);
            if (StatPolicy != null) { w.Name("statPolicy"); w.String(StatPolicy); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class ContestStanding : IJsonObject
    {
        public bool Box { get; set; }
        public GuildBadge Guild { get; set; }
        public DateTime? PaidAt { get; set; }
        public int Place { get; set; }
        public long Points { get; set; }
        public int? RankedWars { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see TierRaw.</summary>
        public GuildTier Tier { get; set; }
        /// <summary>The text of Tier as the server sent it.</summary>
        public string TierRaw { get; set; }
        public long TreasuryBlue { get; set; }

        /// <summary>Reads one ContestStanding, or null.</summary>
        public static ContestStanding Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ContestStanding();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "box": o.Box = r.ReadBool(); break;
                    case "guild": o.Guild = GuildBadge.Read(r); break;
                    case "paidAt": o.PaidAt = r.ReadNullableDateTime(); break;
                    case "place": o.Place = r.ReadInt(); break;
                    case "points": o.Points = r.ReadLong(); break;
                    case "rankedWars": o.RankedWars = r.ReadNullableInt(); break;
                    case "tier": o.TierRaw = r.ReadString(); o.Tier = EnumText.ParseGuildTier(o.TierRaw); break;
                    case "treasuryBlue": o.TreasuryBlue = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("box").Bool(Box);
            if (Guild != null) { w.Name("guild"); w.Object(Guild); }
            if (PaidAt.HasValue) w.Name("paidAt").DateTime(PaidAt.Value);
            w.Name("place").Long(Place);
            w.Name("points").Long(Points);
            if (RankedWars.HasValue) w.Name("rankedWars").Long(RankedWars.Value);
            if (Tier != 0 || TierRaw != null) w.Name("tier").String(Tier != 0 ? EnumText.Text(Tier) : TierRaw);
            w.Name("treasuryBlue").Long(TreasuryBlue);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class ContestView : IJsonObject
    {
        public List<TournamentsSlotInfo> Bracket { get; set; }
        public ContestViewsContestCard Contest { get; set; }
        public List<TournamentsEntryInfo> Entries { get; set; }
        public TournamentsEntryInfo MyEntry { get; set; }
        public ContestViewsMyGuild MyGuild { get; set; }
        public long? MyPoints { get; set; }
        public JsonValue Prizes { get; set; } = JsonValue.Null;
        public JsonValue Rules { get; set; } = JsonValue.Null;
        public List<ContestStanding> Standings { get; set; }

        /// <summary>Reads one ContestView, or null.</summary>
        public static ContestView Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ContestView();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "bracket": o.Bracket = r.ReadList(rr => TournamentsSlotInfo.Read(rr)); break;
                    case "contest": o.Contest = ContestViewsContestCard.Read(r); break;
                    case "entries": o.Entries = r.ReadList(rr => TournamentsEntryInfo.Read(rr)); break;
                    case "myEntry": o.MyEntry = TournamentsEntryInfo.Read(r); break;
                    case "myGuild": o.MyGuild = ContestViewsMyGuild.Read(r); break;
                    case "myPoints": o.MyPoints = r.ReadNullableLong(); break;
                    case "prizes": o.Prizes = r.ReadValue(); break;
                    case "rules": o.Rules = r.ReadValue(); break;
                    case "standings": o.Standings = r.ReadList(rr => ContestStanding.Read(rr)); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Bracket != null) { w.Name("bracket"); w.List(Bracket, (ww, vv) => ww.Object(vv)); }
            if (Contest != null) { w.Name("contest"); w.Object(Contest); }
            if (Entries != null) { w.Name("entries"); w.List(Entries, (ww, vv) => ww.Object(vv)); }
            if (MyEntry != null) { w.Name("myEntry"); w.Object(MyEntry); }
            if (MyGuild != null) { w.Name("myGuild"); w.Object(MyGuild); }
            if (MyPoints.HasValue) w.Name("myPoints").Long(MyPoints.Value);
            if (Prizes != null && !Prizes.IsNull) { w.Name("prizes"); w.Value(Prizes); }
            if (Rules != null && !Rules.IsNull) { w.Name("rules"); w.Value(Rules); }
            if (Standings != null) { w.Name("standings"); w.List(Standings, (ww, vv) => ww.Object(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class ContestViewsContestCard : IJsonObject
    {
        public long ContestId { get; set; }
        public DateTime? EndsAt { get; set; }
        public int? MaxGuilds { get; set; }
        public int MinGuildLevel { get; set; }
        public Dictionary<string, string> Name { get; set; }
        public DateTime? RegistrationClosesAt { get; set; }
        public DateTime? RegistrationOpensAt { get; set; }
        public string SeasonKey { get; set; }
        public DateTime? StartsAt { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see StatPolicyRaw.</summary>
        public StatPolicy StatPolicy { get; set; }
        /// <summary>The text of StatPolicy as the server sent it.</summary>
        public string StatPolicyRaw { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see StatusRaw.</summary>
        public ContestStatus Status { get; set; }
        /// <summary>The text of Status as the server sent it.</summary>
        public string StatusRaw { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see TypeRaw.</summary>
        public ContestType Type { get; set; }
        /// <summary>The text of Type as the server sent it.</summary>
        public string TypeRaw { get; set; }

        /// <summary>Reads one ContestViewsContestCard, or null.</summary>
        public static ContestViewsContestCard Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ContestViewsContestCard();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "contestId": o.ContestId = r.ReadLong(); break;
                    case "endsAt": o.EndsAt = r.ReadNullableDateTime(); break;
                    case "maxGuilds": o.MaxGuilds = r.ReadNullableInt(); break;
                    case "minGuildLevel": o.MinGuildLevel = r.ReadInt(); break;
                    case "name": o.Name = r.ReadMap(rr => rr.ReadString()); break;
                    case "registrationClosesAt": o.RegistrationClosesAt = r.ReadNullableDateTime(); break;
                    case "registrationOpensAt": o.RegistrationOpensAt = r.ReadNullableDateTime(); break;
                    case "seasonKey": o.SeasonKey = r.ReadString(); break;
                    case "startsAt": o.StartsAt = r.ReadNullableDateTime(); break;
                    case "statPolicy": o.StatPolicyRaw = r.ReadString(); o.StatPolicy = EnumText.ParseStatPolicy(o.StatPolicyRaw); break;
                    case "status": o.StatusRaw = r.ReadString(); o.Status = EnumText.ParseContestStatus(o.StatusRaw); break;
                    case "type": o.TypeRaw = r.ReadString(); o.Type = EnumText.ParseContestType(o.TypeRaw); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("contestId").Long(ContestId);
            if (EndsAt.HasValue) w.Name("endsAt").DateTime(EndsAt.Value);
            if (MaxGuilds.HasValue) w.Name("maxGuilds").Long(MaxGuilds.Value);
            w.Name("minGuildLevel").Long(MinGuildLevel);
            if (Name != null) { w.Name("name"); w.Map(Name, (ww, vv) => ww.String(vv)); }
            if (RegistrationClosesAt.HasValue) w.Name("registrationClosesAt").DateTime(RegistrationClosesAt.Value);
            if (RegistrationOpensAt.HasValue) w.Name("registrationOpensAt").DateTime(RegistrationOpensAt.Value);
            if (SeasonKey != null) { w.Name("seasonKey"); w.String(SeasonKey); }
            if (StartsAt.HasValue) w.Name("startsAt").DateTime(StartsAt.Value);
            if (StatPolicy != 0 || StatPolicyRaw != null) w.Name("statPolicy").String(StatPolicy != 0 ? EnumText.Text(StatPolicy) : StatPolicyRaw);
            if (Status != 0 || StatusRaw != null) w.Name("status").String(Status != 0 ? EnumText.Text(Status) : StatusRaw);
            if (Type != 0 || TypeRaw != null) w.Name("type").String(Type != 0 ? EnumText.Text(Type) : TypeRaw);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class ContestViewsContestList : IJsonObject
    {
        public List<ContestViewsContestCard> Coming { get; set; }
        public List<ContestViewsContestCard> Ended { get; set; }
        public List<ContestViewsContestCard> Running { get; set; }

        /// <summary>Reads one ContestViewsContestList, or null.</summary>
        public static ContestViewsContestList Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ContestViewsContestList();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "coming": o.Coming = r.ReadList(rr => ContestViewsContestCard.Read(rr)); break;
                    case "ended": o.Ended = r.ReadList(rr => ContestViewsContestCard.Read(rr)); break;
                    case "running": o.Running = r.ReadList(rr => ContestViewsContestCard.Read(rr)); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Coming != null) { w.Name("coming"); w.List(Coming, (ww, vv) => ww.Object(vv)); }
            if (Ended != null) { w.Name("ended"); w.List(Ended, (ww, vv) => ww.Object(vv)); }
            if (Running != null) { w.Name("running"); w.List(Running, (ww, vv) => ww.Object(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class ContestViewsMyGuild : IJsonObject
    {
        public bool Box { get; set; }
        public long GuildId { get; set; }
        public DateTime? PaidAt { get; set; }
        public int? Place { get; set; }
        public long Points { get; set; }
        public int? RankedWars { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see TierRaw.</summary>
        public GuildTier Tier { get; set; }
        /// <summary>The text of Tier as the server sent it.</summary>
        public string TierRaw { get; set; }
        public long TreasuryBlue { get; set; }
        public int? WarsNeeded { get; set; }

        /// <summary>Reads one ContestViewsMyGuild, or null.</summary>
        public static ContestViewsMyGuild Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new ContestViewsMyGuild();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "box": o.Box = r.ReadBool(); break;
                    case "guildId": o.GuildId = r.ReadLong(); break;
                    case "paidAt": o.PaidAt = r.ReadNullableDateTime(); break;
                    case "place": o.Place = r.ReadNullableInt(); break;
                    case "points": o.Points = r.ReadLong(); break;
                    case "rankedWars": o.RankedWars = r.ReadNullableInt(); break;
                    case "tier": o.TierRaw = r.ReadString(); o.Tier = EnumText.ParseGuildTier(o.TierRaw); break;
                    case "treasuryBlue": o.TreasuryBlue = r.ReadLong(); break;
                    case "warsNeeded": o.WarsNeeded = r.ReadNullableInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("box").Bool(Box);
            w.Name("guildId").Long(GuildId);
            if (PaidAt.HasValue) w.Name("paidAt").DateTime(PaidAt.Value);
            if (Place.HasValue) w.Name("place").Long(Place.Value);
            w.Name("points").Long(Points);
            if (RankedWars.HasValue) w.Name("rankedWars").Long(RankedWars.Value);
            if (Tier != 0 || TierRaw != null) w.Name("tier").String(Tier != 0 ? EnumText.Text(Tier) : TierRaw);
            w.Name("treasuryBlue").Long(TreasuryBlue);
            if (WarsNeeded.HasValue) w.Name("warsNeeded").Long(WarsNeeded.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class DistributeRequest : IJsonObject
    {
        public List<DistributeRequestPart> Allocations { get; set; }
        /// <summary>A predefined phrase of the catalog (no free text between players); empty = none</summary>
        public int? PhraseId { get; set; }

        /// <summary>Reads one DistributeRequest, or null.</summary>
        public static DistributeRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new DistributeRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "allocations": o.Allocations = r.ReadList(rr => DistributeRequestPart.Read(rr)); break;
                    case "phraseId": o.PhraseId = r.ReadNullableInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Allocations != null) { w.Name("allocations"); w.List(Allocations, (ww, vv) => ww.Object(vv)); }
            if (PhraseId.HasValue) w.Name("phraseId").Long(PhraseId.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class DistributeRequestPart : IJsonObject
    {
        public long AccountId { get; set; }
        /// <summary>Blue gems (example 100)</summary>
        public long Amount { get; set; }

        /// <summary>Reads one DistributeRequestPart, or null.</summary>
        public static DistributeRequestPart Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new DistributeRequestPart();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadLong(); break;
                    case "amount": o.Amount = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("accountId").Long(AccountId);
            w.Name("amount").Long(Amount);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class FriendRequestInfo : IJsonObject
    {
        public CardInfo Card { get; set; }
        public DateTime? CreatedAt { get; set; }
        public long Id { get; set; }

        /// <summary>Reads one FriendRequestInfo, or null.</summary>
        public static FriendRequestInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new FriendRequestInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "card": o.Card = CardInfo.Read(r); break;
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "id": o.Id = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Card != null) { w.Name("card"); w.Object(Card); }
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            w.Name("id").Long(Id);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class FriendRequests : IJsonObject
    {
        public List<FriendRequestInfo> Incoming { get; set; }
        public List<FriendRequestInfo> Outgoing { get; set; }

        /// <summary>Reads one FriendRequests, or null.</summary>
        public static FriendRequests Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new FriendRequests();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "incoming": o.Incoming = r.ReadList(rr => FriendRequestInfo.Read(rr)); break;
                    case "outgoing": o.Outgoing = r.ReadList(rr => FriendRequestInfo.Read(rr)); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Incoming != null) { w.Name("incoming"); w.List(Incoming, (ww, vv) => ww.Object(vv)); }
            if (Outgoing != null) { w.Name("outgoing"); w.List(Outgoing, (ww, vv) => ww.Object(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class GuildBadge : IJsonObject
    {
        public long GuildId { get; set; }
        public int Level { get; set; }
        public string Name { get; set; }
        public string Tag { get; set; }

        /// <summary>Reads one GuildBadge, or null.</summary>
        public static GuildBadge Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GuildBadge();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "guildId": o.GuildId = r.ReadLong(); break;
                    case "level": o.Level = r.ReadInt(); break;
                    case "name": o.Name = r.ReadString(); break;
                    case "tag": o.Tag = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("guildId").Long(GuildId);
            w.Name("level").Long(Level);
            if (Name != null) { w.Name("name"); w.String(Name); }
            if (Tag != null) { w.Name("tag"); w.String(Tag); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class GuildBoard : IJsonObject
    {
        public string Board { get; set; }
        public List<GuildBoardsEntry> Entries { get; set; }
        public string PeriodKey { get; set; }
        public DateTime? ReadAt { get; set; }

        /// <summary>Reads one GuildBoard, or null.</summary>
        public static GuildBoard Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GuildBoard();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "board": o.Board = r.ReadString(); break;
                    case "entries": o.Entries = r.ReadList(rr => GuildBoardsEntry.Read(rr)); break;
                    case "periodKey": o.PeriodKey = r.ReadString(); break;
                    case "readAt": o.ReadAt = r.ReadNullableDateTime(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Board != null) { w.Name("board"); w.String(Board); }
            if (Entries != null) { w.Name("entries"); w.List(Entries, (ww, vv) => ww.Object(vv)); }
            if (PeriodKey != null) { w.Name("periodKey"); w.String(PeriodKey); }
            if (ReadAt.HasValue) w.Name("readAt").DateTime(ReadAt.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class GuildBoardsEntry : IJsonObject
    {
        public GuildBadge Guild { get; set; }
        public int Rank { get; set; }
        public int RankedWars { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see TierRaw.</summary>
        public GuildTier Tier { get; set; }
        /// <summary>The text of Tier as the server sent it.</summary>
        public string TierRaw { get; set; }
        public long Value { get; set; }

        /// <summary>Reads one GuildBoardsEntry, or null.</summary>
        public static GuildBoardsEntry Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GuildBoardsEntry();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "guild": o.Guild = GuildBadge.Read(r); break;
                    case "rank": o.Rank = r.ReadInt(); break;
                    case "rankedWars": o.RankedWars = r.ReadInt(); break;
                    case "tier": o.TierRaw = r.ReadString(); o.Tier = EnumText.ParseGuildTier(o.TierRaw); break;
                    case "value": o.Value = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Guild != null) { w.Name("guild"); w.Object(Guild); }
            w.Name("rank").Long(Rank);
            w.Name("rankedWars").Long(RankedWars);
            if (Tier != 0 || TierRaw != null) w.Name("tier").String(Tier != 0 ? EnumText.Text(Tier) : TierRaw);
            w.Name("value").Long(Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class GuildCard : IJsonObject
    {
        public DateTime? CreatedAt { get; set; }
        public long GuildId { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see JoinPolicyRaw.</summary>
        public JoinPolicy JoinPolicy { get; set; }
        /// <summary>The text of JoinPolicy as the server sent it.</summary>
        public string JoinPolicyRaw { get; set; }
        public CardInfo Leader { get; set; }
        public int Level { get; set; }
        public int MemberCap { get; set; }
        public int Members { get; set; }
        public int MinLevelToJoin { get; set; }
        public string Name { get; set; }
        public string Tag { get; set; }

        /// <summary>Reads one GuildCard, or null.</summary>
        public static GuildCard Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GuildCard();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "guildId": o.GuildId = r.ReadLong(); break;
                    case "joinPolicy": o.JoinPolicyRaw = r.ReadString(); o.JoinPolicy = EnumText.ParseJoinPolicy(o.JoinPolicyRaw); break;
                    case "leader": o.Leader = CardInfo.Read(r); break;
                    case "level": o.Level = r.ReadInt(); break;
                    case "memberCap": o.MemberCap = r.ReadInt(); break;
                    case "members": o.Members = r.ReadInt(); break;
                    case "minLevelToJoin": o.MinLevelToJoin = r.ReadInt(); break;
                    case "name": o.Name = r.ReadString(); break;
                    case "tag": o.Tag = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            w.Name("guildId").Long(GuildId);
            if (JoinPolicy != 0 || JoinPolicyRaw != null) w.Name("joinPolicy").String(JoinPolicy != 0 ? EnumText.Text(JoinPolicy) : JoinPolicyRaw);
            if (Leader != null) { w.Name("leader"); w.Object(Leader); }
            w.Name("level").Long(Level);
            w.Name("memberCap").Long(MemberCap);
            w.Name("members").Long(Members);
            w.Name("minLevelToJoin").Long(MinLevelToJoin);
            if (Name != null) { w.Name("name"); w.String(Name); }
            if (Tag != null) { w.Name("tag"); w.String(Tag); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class GuildMatchInfo : IJsonObject
    {
        public DateTime? CreatedAt { get; set; }
        public DateTime? DeadlineAt { get; set; }
        public string EndReason { get; set; }
        public DateTime? EndedAt { get; set; }
        public long GuildMatchId { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see KindRaw.</summary>
        public GuildMatchKind Kind { get; set; }
        /// <summary>The text of Kind as the server sent it.</summary>
        public string KindRaw { get; set; }
        public string MatchId { get; set; }
        public int? Node { get; set; }
        public bool Paid { get; set; }
        public List<GuildMatchInfoPlayerInfo> Players { get; set; }
        public int PlayersPerSide { get; set; }
        public bool Rated { get; set; }
        public string RoomId { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see RuleSetRaw.</summary>
        public RuleSet RuleSet { get; set; }
        /// <summary>The text of RuleSet as the server sent it.</summary>
        public string RuleSetRaw { get; set; }
        public List<GuildMatchInfoSideInfo> Sides { get; set; }
        public DateTime? StartedAt { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see StatPolicyRaw.</summary>
        public StatPolicy StatPolicy { get; set; }
        /// <summary>The text of StatPolicy as the server sent it.</summary>
        public string StatPolicyRaw { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see StatusRaw.</summary>
        public GuildMatchStatus Status { get; set; }
        /// <summary>The text of Status as the server sent it.</summary>
        public string StatusRaw { get; set; }

        /// <summary>Reads one GuildMatchInfo, or null.</summary>
        public static GuildMatchInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GuildMatchInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "deadlineAt": o.DeadlineAt = r.ReadNullableDateTime(); break;
                    case "endReason": o.EndReason = r.ReadString(); break;
                    case "endedAt": o.EndedAt = r.ReadNullableDateTime(); break;
                    case "guildMatchId": o.GuildMatchId = r.ReadLong(); break;
                    case "kind": o.KindRaw = r.ReadString(); o.Kind = EnumText.ParseGuildMatchKind(o.KindRaw); break;
                    case "matchId": o.MatchId = r.ReadString(); break;
                    case "node": o.Node = r.ReadNullableInt(); break;
                    case "paid": o.Paid = r.ReadBool(); break;
                    case "players": o.Players = r.ReadList(rr => GuildMatchInfoPlayerInfo.Read(rr)); break;
                    case "playersPerSide": o.PlayersPerSide = r.ReadInt(); break;
                    case "rated": o.Rated = r.ReadBool(); break;
                    case "roomId": o.RoomId = r.ReadString(); break;
                    case "ruleSet": o.RuleSetRaw = r.ReadString(); o.RuleSet = EnumText.ParseRuleSet(o.RuleSetRaw); break;
                    case "sides": o.Sides = r.ReadList(rr => GuildMatchInfoSideInfo.Read(rr)); break;
                    case "startedAt": o.StartedAt = r.ReadNullableDateTime(); break;
                    case "statPolicy": o.StatPolicyRaw = r.ReadString(); o.StatPolicy = EnumText.ParseStatPolicy(o.StatPolicyRaw); break;
                    case "status": o.StatusRaw = r.ReadString(); o.Status = EnumText.ParseGuildMatchStatus(o.StatusRaw); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            if (DeadlineAt.HasValue) w.Name("deadlineAt").DateTime(DeadlineAt.Value);
            if (EndReason != null) { w.Name("endReason"); w.String(EndReason); }
            if (EndedAt.HasValue) w.Name("endedAt").DateTime(EndedAt.Value);
            w.Name("guildMatchId").Long(GuildMatchId);
            if (Kind != 0 || KindRaw != null) w.Name("kind").String(Kind != 0 ? EnumText.Text(Kind) : KindRaw);
            if (MatchId != null) { w.Name("matchId"); w.String(MatchId); }
            if (Node.HasValue) w.Name("node").Long(Node.Value);
            w.Name("paid").Bool(Paid);
            if (Players != null) { w.Name("players"); w.List(Players, (ww, vv) => ww.Object(vv)); }
            w.Name("playersPerSide").Long(PlayersPerSide);
            w.Name("rated").Bool(Rated);
            if (RoomId != null) { w.Name("roomId"); w.String(RoomId); }
            if (RuleSet != 0 || RuleSetRaw != null) w.Name("ruleSet").String(RuleSet != 0 ? EnumText.Text(RuleSet) : RuleSetRaw);
            if (Sides != null) { w.Name("sides"); w.List(Sides, (ww, vv) => ww.Object(vv)); }
            if (StartedAt.HasValue) w.Name("startedAt").DateTime(StartedAt.Value);
            if (StatPolicy != 0 || StatPolicyRaw != null) w.Name("statPolicy").String(StatPolicy != 0 ? EnumText.Text(StatPolicy) : StatPolicyRaw);
            if (Status != 0 || StatusRaw != null) w.Name("status").String(Status != 0 ? EnumText.Text(Status) : StatusRaw);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class GuildMatchInfoPlayerInfo : IJsonObject
    {
        public long AccountId { get; set; }
        public int Kills { get; set; }
        public bool Played { get; set; }
        public long Seconds { get; set; }
        public int Team { get; set; }

        /// <summary>Reads one GuildMatchInfoPlayerInfo, or null.</summary>
        public static GuildMatchInfoPlayerInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GuildMatchInfoPlayerInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadLong(); break;
                    case "kills": o.Kills = r.ReadInt(); break;
                    case "played": o.Played = r.ReadBool(); break;
                    case "seconds": o.Seconds = r.ReadLong(); break;
                    case "team": o.Team = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("accountId").Long(AccountId);
            w.Name("kills").Long(Kills);
            w.Name("played").Bool(Played);
            w.Name("seconds").Long(Seconds);
            w.Name("team").Long(Team);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class GuildMatchInfoSideInfo : IJsonObject
    {
        public GuildBadge Guild { get; set; }
        public int? Place { get; set; }
        public int? RatingAfter { get; set; }
        public int? RatingBefore { get; set; }
        public int Score { get; set; }
        public int Team { get; set; }
        public long TreasuryReward { get; set; }

        /// <summary>Reads one GuildMatchInfoSideInfo, or null.</summary>
        public static GuildMatchInfoSideInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GuildMatchInfoSideInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "guild": o.Guild = GuildBadge.Read(r); break;
                    case "place": o.Place = r.ReadNullableInt(); break;
                    case "ratingAfter": o.RatingAfter = r.ReadNullableInt(); break;
                    case "ratingBefore": o.RatingBefore = r.ReadNullableInt(); break;
                    case "score": o.Score = r.ReadInt(); break;
                    case "team": o.Team = r.ReadInt(); break;
                    case "treasuryReward": o.TreasuryReward = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Guild != null) { w.Name("guild"); w.Object(Guild); }
            if (Place.HasValue) w.Name("place").Long(Place.Value);
            if (RatingAfter.HasValue) w.Name("ratingAfter").Long(RatingAfter.Value);
            if (RatingBefore.HasValue) w.Name("ratingBefore").Long(RatingBefore.Value);
            w.Name("score").Long(Score);
            w.Name("team").Long(Team);
            w.Name("treasuryReward").Long(TreasuryReward);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class GuildRatingsStanding : IJsonObject
    {
        public int RankedWars { get; set; }
        public int Rating { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see TierRaw.</summary>
        public GuildTier Tier { get; set; }
        /// <summary>The text of Tier as the server sent it.</summary>
        public string TierRaw { get; set; }

        /// <summary>Reads one GuildRatingsStanding, or null.</summary>
        public static GuildRatingsStanding Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GuildRatingsStanding();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "rankedWars": o.RankedWars = r.ReadInt(); break;
                    case "rating": o.Rating = r.ReadInt(); break;
                    case "tier": o.TierRaw = r.ReadString(); o.Tier = EnumText.ParseGuildTier(o.TierRaw); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("rankedWars").Long(RankedWars);
            w.Name("rating").Long(Rating);
            if (Tier != 0 || TierRaw != null) w.Name("tier").String(Tier != 0 ? EnumText.Text(Tier) : TierRaw);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class GuildSettingsRequest : IJsonObject
    {
        /// <summary>OPEN, REQUEST or CLOSED Unknown if the server sent a value this client doesn't know: see JoinPolicyRaw.</summary>
        public JoinPolicy JoinPolicy { get; set; }
        /// <summary>The text of JoinPolicy as the server sent it.</summary>
        public string JoinPolicyRaw { get; set; }
        /// <summary>the lowest player level for a request or an OPEN join; invites don't need it (example 10)</summary>
        public int? MinLevelToJoin { get; set; }

        /// <summary>Reads one GuildSettingsRequest, or null.</summary>
        public static GuildSettingsRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new GuildSettingsRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "joinPolicy": o.JoinPolicyRaw = r.ReadString(); o.JoinPolicy = EnumText.ParseJoinPolicy(o.JoinPolicyRaw); break;
                    case "minLevelToJoin": o.MinLevelToJoin = r.ReadNullableInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (JoinPolicy != 0 || JoinPolicyRaw != null) w.Name("joinPolicy").String(JoinPolicy != 0 ? EnumText.Text(JoinPolicy) : JoinPolicyRaw);
            if (MinLevelToJoin.HasValue) w.Name("minLevelToJoin").Long(MinLevelToJoin.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class JoinAnswer : IJsonObject
    {
        public GuildCard Guild { get; set; }
        public bool Joined { get; set; }
        public long? RequestId { get; set; }

        /// <summary>Reads one JoinAnswer, or null.</summary>
        public static JoinAnswer Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new JoinAnswer();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "guild": o.Guild = GuildCard.Read(r); break;
                    case "joined": o.Joined = r.ReadBool(); break;
                    case "requestId": o.RequestId = r.ReadNullableLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Guild != null) { w.Name("guild"); w.Object(Guild); }
            w.Name("joined").Bool(Joined);
            if (RequestId.HasValue) w.Name("requestId").Long(RequestId.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class MyGuild : IJsonObject
    {
        public long Exp { get; set; }
        public long ExpToNext { get; set; }
        public GuildCard Guild { get; set; }
        public List<MyGuildInvite> Invites { get; set; }
        public List<MyGuildMember> Members { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see MyRoleRaw.</summary>
        public GuildRole MyRole { get; set; }
        /// <summary>The text of MyRole as the server sent it.</summary>
        public string MyRoleRaw { get; set; }
        public List<MyGuildRequest> Requests { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see StatusRaw.</summary>
        public GuildStatus Status { get; set; }
        /// <summary>The text of Status as the server sent it.</summary>
        public string StatusRaw { get; set; }
        public GuildRatingsStanding War { get; set; }

        /// <summary>Reads one MyGuild, or null.</summary>
        public static MyGuild Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new MyGuild();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "exp": o.Exp = r.ReadLong(); break;
                    case "expToNext": o.ExpToNext = r.ReadLong(); break;
                    case "guild": o.Guild = GuildCard.Read(r); break;
                    case "invites": o.Invites = r.ReadList(rr => MyGuildInvite.Read(rr)); break;
                    case "members": o.Members = r.ReadList(rr => MyGuildMember.Read(rr)); break;
                    case "myRole": o.MyRoleRaw = r.ReadString(); o.MyRole = EnumText.ParseGuildRole(o.MyRoleRaw); break;
                    case "requests": o.Requests = r.ReadList(rr => MyGuildRequest.Read(rr)); break;
                    case "status": o.StatusRaw = r.ReadString(); o.Status = EnumText.ParseGuildStatus(o.StatusRaw); break;
                    case "war": o.War = GuildRatingsStanding.Read(r); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("exp").Long(Exp);
            w.Name("expToNext").Long(ExpToNext);
            if (Guild != null) { w.Name("guild"); w.Object(Guild); }
            if (Invites != null) { w.Name("invites"); w.List(Invites, (ww, vv) => ww.Object(vv)); }
            if (Members != null) { w.Name("members"); w.List(Members, (ww, vv) => ww.Object(vv)); }
            if (MyRole != 0 || MyRoleRaw != null) w.Name("myRole").String(MyRole != 0 ? EnumText.Text(MyRole) : MyRoleRaw);
            if (Requests != null) { w.Name("requests"); w.List(Requests, (ww, vv) => ww.Object(vv)); }
            if (Status != 0 || StatusRaw != null) w.Name("status").String(Status != 0 ? EnumText.Text(Status) : StatusRaw);
            if (War != null) { w.Name("war"); w.Object(War); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class MyGuildInvite : IJsonObject
    {
        public CardInfo Card { get; set; }
        public DateTime? CreatedAt { get; set; }
        public DateTime? ExpiresAt { get; set; }
        public long InviteId { get; set; }
        public long InvitedBy { get; set; }

        /// <summary>Reads one MyGuildInvite, or null.</summary>
        public static MyGuildInvite Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new MyGuildInvite();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "card": o.Card = CardInfo.Read(r); break;
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "expiresAt": o.ExpiresAt = r.ReadNullableDateTime(); break;
                    case "inviteId": o.InviteId = r.ReadLong(); break;
                    case "invitedBy": o.InvitedBy = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Card != null) { w.Name("card"); w.Object(Card); }
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            if (ExpiresAt.HasValue) w.Name("expiresAt").DateTime(ExpiresAt.Value);
            w.Name("inviteId").Long(InviteId);
            w.Name("invitedBy").Long(InvitedBy);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class MyGuildMember : IJsonObject
    {
        public CardInfo Card { get; set; }
        public DateTime? JoinedAt { get; set; }
        public JsonValue Presence { get; set; } = JsonValue.Null;
        /// <summary>Unknown if the server sent a value this client doesn't know: see RoleRaw.</summary>
        public GuildRole Role { get; set; }
        /// <summary>The text of Role as the server sent it.</summary>
        public string RoleRaw { get; set; }

        /// <summary>Reads one MyGuildMember, or null.</summary>
        public static MyGuildMember Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new MyGuildMember();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "card": o.Card = CardInfo.Read(r); break;
                    case "joinedAt": o.JoinedAt = r.ReadNullableDateTime(); break;
                    case "presence": o.Presence = r.ReadValue(); break;
                    case "role": o.RoleRaw = r.ReadString(); o.Role = EnumText.ParseGuildRole(o.RoleRaw); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Card != null) { w.Name("card"); w.Object(Card); }
            if (JoinedAt.HasValue) w.Name("joinedAt").DateTime(JoinedAt.Value);
            if (Presence != null && !Presence.IsNull) { w.Name("presence"); w.Value(Presence); }
            if (Role != 0 || RoleRaw != null) w.Name("role").String(Role != 0 ? EnumText.Text(Role) : RoleRaw);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class MyGuildRequest : IJsonObject
    {
        public CardInfo Card { get; set; }
        public DateTime? CreatedAt { get; set; }
        public DateTime? ExpiresAt { get; set; }
        public long RequestId { get; set; }

        /// <summary>Reads one MyGuildRequest, or null.</summary>
        public static MyGuildRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new MyGuildRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "card": o.Card = CardInfo.Read(r); break;
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "expiresAt": o.ExpiresAt = r.ReadNullableDateTime(); break;
                    case "requestId": o.RequestId = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Card != null) { w.Name("card"); w.Object(Card); }
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            if (ExpiresAt.HasValue) w.Name("expiresAt").DateTime(ExpiresAt.Value);
            w.Name("requestId").Long(RequestId);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class MyInvites : IJsonObject
    {
        public List<MyInvitesInvite> Invites { get; set; }
        public List<MyInvitesRequest> Requests { get; set; }

        /// <summary>Reads one MyInvites, or null.</summary>
        public static MyInvites Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new MyInvites();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "invites": o.Invites = r.ReadList(rr => MyInvitesInvite.Read(rr)); break;
                    case "requests": o.Requests = r.ReadList(rr => MyInvitesRequest.Read(rr)); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Invites != null) { w.Name("invites"); w.List(Invites, (ww, vv) => ww.Object(vv)); }
            if (Requests != null) { w.Name("requests"); w.List(Requests, (ww, vv) => ww.Object(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class MyInvitesInvite : IJsonObject
    {
        public DateTime? CreatedAt { get; set; }
        public DateTime? ExpiresAt { get; set; }
        public GuildCard Guild { get; set; }
        public long InviteId { get; set; }
        public CardInfo InvitedBy { get; set; }

        /// <summary>Reads one MyInvitesInvite, or null.</summary>
        public static MyInvitesInvite Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new MyInvitesInvite();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "expiresAt": o.ExpiresAt = r.ReadNullableDateTime(); break;
                    case "guild": o.Guild = GuildCard.Read(r); break;
                    case "inviteId": o.InviteId = r.ReadLong(); break;
                    case "invitedBy": o.InvitedBy = CardInfo.Read(r); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            if (ExpiresAt.HasValue) w.Name("expiresAt").DateTime(ExpiresAt.Value);
            if (Guild != null) { w.Name("guild"); w.Object(Guild); }
            w.Name("inviteId").Long(InviteId);
            if (InvitedBy != null) { w.Name("invitedBy"); w.Object(InvitedBy); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class MyInvitesRequest : IJsonObject
    {
        public DateTime? CreatedAt { get; set; }
        public DateTime? ExpiresAt { get; set; }
        public GuildCard Guild { get; set; }
        public long RequestId { get; set; }

        /// <summary>Reads one MyInvitesRequest, or null.</summary>
        public static MyInvitesRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new MyInvitesRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "expiresAt": o.ExpiresAt = r.ReadNullableDateTime(); break;
                    case "guild": o.Guild = GuildCard.Read(r); break;
                    case "requestId": o.RequestId = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            if (ExpiresAt.HasValue) w.Name("expiresAt").DateTime(ExpiresAt.Value);
            if (Guild != null) { w.Name("guild"); w.Object(Guild); }
            w.Name("requestId").Long(RequestId);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class NewFriendRequest : IJsonObject
    {
        /// <summary>instead of nickname and tag</summary>
        public long? AccountId { get; set; }
        /// <summary>(length 1 to 32; example "Tank48213")</summary>
        public string Nickname { get; set; }
        /// <summary>(example 42)</summary>
        public int? Tag { get; set; }

        /// <summary>Reads one NewFriendRequest, or null.</summary>
        public static NewFriendRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new NewFriendRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadNullableLong(); break;
                    case "nickname": o.Nickname = r.ReadString(); break;
                    case "tag": o.Tag = r.ReadNullableInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (AccountId.HasValue) w.Name("accountId").Long(AccountId.Value);
            if (Nickname != null) { w.Name("nickname"); w.String(Nickname); }
            if (Tag.HasValue) w.Name("tag").Long(Tag.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class NewGuildRequest : IJsonObject
    {
        /// <summary>OPEN, REQUEST (the default) or CLOSED Unknown if the server sent a value this client doesn't know: see JoinPolicyRaw.</summary>
        public JoinPolicy JoinPolicy { get; set; }
        /// <summary>The text of JoinPolicy as the server sent it.</summary>
        public string JoinPolicyRaw { get; set; }
        /// <summary>(example "Tank Lords")</summary>
        public string Name { get; set; }
        /// <summary>(example "TL")</summary>
        public string Tag { get; set; }

        /// <summary>Reads one NewGuildRequest, or null.</summary>
        public static NewGuildRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new NewGuildRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "joinPolicy": o.JoinPolicyRaw = r.ReadString(); o.JoinPolicy = EnumText.ParseJoinPolicy(o.JoinPolicyRaw); break;
                    case "name": o.Name = r.ReadString(); break;
                    case "tag": o.Tag = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (JoinPolicy != 0 || JoinPolicyRaw != null) w.Name("joinPolicy").String(JoinPolicy != 0 ? EnumText.Text(JoinPolicy) : JoinPolicyRaw);
            if (Name != null) { w.Name("name"); w.String(Name); }
            if (Tag != null) { w.Name("tag"); w.String(Tag); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class PageResponseGuildMatchInfo : IJsonObject
    {
        public List<GuildMatchInfo> Items { get; set; }
        public long? NextCursor { get; set; }

        /// <summary>Reads one PageResponseGuildMatchInfo, or null.</summary>
        public static PageResponseGuildMatchInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PageResponseGuildMatchInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "items": o.Items = r.ReadList(rr => GuildMatchInfo.Read(rr)); break;
                    case "nextCursor": o.NextCursor = r.ReadNullableLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Items != null) { w.Name("items"); w.List(Items, (ww, vv) => ww.Object(vv)); }
            if (NextCursor.HasValue) w.Name("nextCursor").Long(NextCursor.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class PageResponseTreasuryInfoEntry : IJsonObject
    {
        public List<TreasuryInfoEntry> Items { get; set; }
        public long? NextCursor { get; set; }

        /// <summary>Reads one PageResponseTreasuryInfoEntry, or null.</summary>
        public static PageResponseTreasuryInfoEntry Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PageResponseTreasuryInfoEntry();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "items": o.Items = r.ReadList(rr => TreasuryInfoEntry.Read(rr)); break;
                    case "nextCursor": o.NextCursor = r.ReadNullableLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Items != null) { w.Name("items"); w.List(Items, (ww, vv) => ww.Object(vv)); }
            if (NextCursor.HasValue) w.Name("nextCursor").Long(NextCursor.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class PayoutAnswer : IJsonObject
    {
        public long Blue { get; set; }
        public List<PayoutAnswerPayout> Payouts { get; set; }

        /// <summary>Reads one PayoutAnswer, or null.</summary>
        public static PayoutAnswer Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PayoutAnswer();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "blue": o.Blue = r.ReadLong(); break;
                    case "payouts": o.Payouts = r.ReadList(rr => PayoutAnswerPayout.Read(rr)); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("blue").Long(Blue);
            if (Payouts != null) { w.Name("payouts"); w.List(Payouts, (ww, vv) => ww.Object(vv)); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class PayoutAnswerPayout : IJsonObject
    {
        public long AccountId { get; set; }
        public long Amount { get; set; }
        public long PayoutId { get; set; }

        /// <summary>Reads one PayoutAnswerPayout, or null.</summary>
        public static PayoutAnswerPayout Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PayoutAnswerPayout();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadLong(); break;
                    case "amount": o.Amount = r.ReadLong(); break;
                    case "payoutId": o.PayoutId = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("accountId").Long(AccountId);
            w.Name("amount").Long(Amount);
            w.Name("payoutId").Long(PayoutId);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class PlayAnswer : IJsonObject
    {
        public DateTime? ExpiresAt { get; set; }
        public string Mode { get; set; }
        public string Ticket { get; set; }
        public string WsPath { get; set; }

        /// <summary>Reads one PlayAnswer, or null.</summary>
        public static PlayAnswer Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PlayAnswer();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "expiresAt": o.ExpiresAt = r.ReadNullableDateTime(); break;
                    case "mode": o.Mode = r.ReadString(); break;
                    case "ticket": o.Ticket = r.ReadString(); break;
                    case "wsPath": o.WsPath = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (ExpiresAt.HasValue) w.Name("expiresAt").DateTime(ExpiresAt.Value);
            if (Mode != null) { w.Name("mode"); w.String(Mode); }
            if (Ticket != null) { w.Name("ticket"); w.String(Ticket); }
            if (WsPath != null) { w.Name("wsPath"); w.String(WsPath); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class PlayRequest : IJsonObject
    {
        /// <summary>(example 1042)</summary>
        public long? FriendId { get; set; }
        /// <summary>(example 1)</summary>
        public int GameDataVersion { get; set; }
        /// <summary>(length 0 to 20; example "FFA")</summary>
        public string Mode { get; set; }

        /// <summary>Reads one PlayRequest, or null.</summary>
        public static PlayRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PlayRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "friendId": o.FriendId = r.ReadNullableLong(); break;
                    case "gameDataVersion": o.GameDataVersion = r.ReadInt(); break;
                    case "mode": o.Mode = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (FriendId.HasValue) w.Name("friendId").Long(FriendId.Value);
            w.Name("gameDataVersion").Long(GameDataVersion);
            if (Mode != null) { w.Name("mode"); w.String(Mode); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class RequestAnswer : IJsonObject
    {
        public CardInfo Friend { get; set; }
        public FriendRequestInfo Request { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see ResultRaw.</summary>
        public RequestAnswerResult Result { get; set; }
        /// <summary>The text of Result as the server sent it.</summary>
        public string ResultRaw { get; set; }

        /// <summary>Reads one RequestAnswer, or null.</summary>
        public static RequestAnswer Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new RequestAnswer();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "friend": o.Friend = CardInfo.Read(r); break;
                    case "request": o.Request = FriendRequestInfo.Read(r); break;
                    case "result": o.ResultRaw = r.ReadString(); o.Result = EnumText.ParseRequestAnswerResult(o.ResultRaw); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Friend != null) { w.Name("friend"); w.Object(Friend); }
            if (Request != null) { w.Name("request"); w.Object(Request); }
            if (Result != 0 || ResultRaw != null) w.Name("result").String(Result != 0 ? EnumText.Text(Result) : ResultRaw);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class RoleRequest : IJsonObject
    {
        /// <summary>VICE or MEMBER Unknown if the server sent a value this client doesn't know: see RoleRaw.</summary>
        public GuildRole Role { get; set; }
        /// <summary>The text of Role as the server sent it.</summary>
        public string RoleRaw { get; set; }

        /// <summary>Reads one RoleRequest, or null.</summary>
        public static RoleRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new RoleRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "role": o.RoleRaw = r.ReadString(); o.Role = EnumText.ParseGuildRole(o.RoleRaw); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Role != 0 || RoleRaw != null) w.Name("role").String(Role != 0 ? EnumText.Text(Role) : RoleRaw);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class TournamentControllerEntryRequest : IJsonObject
    {
        /// <summary>playersPerSide to playersPerSide + 3 members of the guild for guild.treasury-member-hours (24 h); any of them may play; the first playersPerSide are the starters (example [1001, 1002, 1003, 1004, 1005, 1006])</summary>
        public List<long?> AccountIds { get; set; }

        /// <summary>Reads one TournamentControllerEntryRequest, or null.</summary>
        public static TournamentControllerEntryRequest Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new TournamentControllerEntryRequest();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountIds": o.AccountIds = r.ReadList(rr => rr.ReadNullableLong()); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (AccountIds != null) { w.Name("accountIds"); w.List(AccountIds, (ww, vv) => { if (vv.HasValue) ww.Long(vv.Value); else ww.Null(); }); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class TournamentsEntryInfo : IJsonObject
    {
        public GuildBadge Guild { get; set; }
        public int Position { get; set; }
        public DateTime? RegisteredAt { get; set; }
        public List<long?> Roster { get; set; }
        public int? Seed { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see StatusRaw.</summary>
        public ContestEntryStatus Status { get; set; }
        /// <summary>The text of Status as the server sent it.</summary>
        public string StatusRaw { get; set; }
        public bool Waiting { get; set; }

        /// <summary>Reads one TournamentsEntryInfo, or null.</summary>
        public static TournamentsEntryInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new TournamentsEntryInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "guild": o.Guild = GuildBadge.Read(r); break;
                    case "position": o.Position = r.ReadInt(); break;
                    case "registeredAt": o.RegisteredAt = r.ReadNullableDateTime(); break;
                    case "roster": o.Roster = r.ReadList(rr => rr.ReadNullableLong()); break;
                    case "seed": o.Seed = r.ReadNullableInt(); break;
                    case "status": o.StatusRaw = r.ReadString(); o.Status = EnumText.ParseContestEntryStatus(o.StatusRaw); break;
                    case "waiting": o.Waiting = r.ReadBool(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (Guild != null) { w.Name("guild"); w.Object(Guild); }
            w.Name("position").Long(Position);
            if (RegisteredAt.HasValue) w.Name("registeredAt").DateTime(RegisteredAt.Value);
            if (Roster != null) { w.Name("roster"); w.List(Roster, (ww, vv) => { if (vv.HasValue) ww.Long(vv.Value); else ww.Null(); }); }
            if (Seed.HasValue) w.Name("seed").Long(Seed.Value);
            if (Status != 0 || StatusRaw != null) w.Name("status").String(Status != 0 ? EnumText.Text(Status) : StatusRaw);
            w.Name("waiting").Bool(Waiting);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class TournamentsSlotInfo : IJsonObject
    {
        public DateTime? DecidedAt { get; set; }
        public GuildBadge GuildA { get; set; }
        public GuildBadge GuildB { get; set; }
        public int Round { get; set; }
        public int Slot { get; set; }
        public DateTime? StartsAt { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see StatusRaw.</summary>
        public BracketStatus Status { get; set; }
        /// <summary>The text of Status as the server sent it.</summary>
        public string StatusRaw { get; set; }
        public long? WinnerGuildId { get; set; }
        public int WinsA { get; set; }
        public int WinsB { get; set; }

        /// <summary>Reads one TournamentsSlotInfo, or null.</summary>
        public static TournamentsSlotInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new TournamentsSlotInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "decidedAt": o.DecidedAt = r.ReadNullableDateTime(); break;
                    case "guildA": o.GuildA = GuildBadge.Read(r); break;
                    case "guildB": o.GuildB = GuildBadge.Read(r); break;
                    case "round": o.Round = r.ReadInt(); break;
                    case "slot": o.Slot = r.ReadInt(); break;
                    case "startsAt": o.StartsAt = r.ReadNullableDateTime(); break;
                    case "status": o.StatusRaw = r.ReadString(); o.Status = EnumText.ParseBracketStatus(o.StatusRaw); break;
                    case "winnerGuildId": o.WinnerGuildId = r.ReadNullableLong(); break;
                    case "winsA": o.WinsA = r.ReadInt(); break;
                    case "winsB": o.WinsB = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (DecidedAt.HasValue) w.Name("decidedAt").DateTime(DecidedAt.Value);
            if (GuildA != null) { w.Name("guildA"); w.Object(GuildA); }
            if (GuildB != null) { w.Name("guildB"); w.Object(GuildB); }
            w.Name("round").Long(Round);
            w.Name("slot").Long(Slot);
            if (StartsAt.HasValue) w.Name("startsAt").DateTime(StartsAt.Value);
            if (Status != 0 || StatusRaw != null) w.Name("status").String(Status != 0 ? EnumText.Text(Status) : StatusRaw);
            if (WinnerGuildId.HasValue) w.Name("winnerGuildId").Long(WinnerGuildId.Value);
            w.Name("winsA").Long(WinsA);
            w.Name("winsB").Long(WinsB);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class TreasuryInfo : IJsonObject
    {
        public long Blue { get; set; }
        public long DailyCap { get; set; }
        public long GuildId { get; set; }
        public PageResponseTreasuryInfoEntry History { get; set; }
        public long TodayIncome { get; set; }

        /// <summary>Reads one TreasuryInfo, or null.</summary>
        public static TreasuryInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new TreasuryInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "blue": o.Blue = r.ReadLong(); break;
                    case "dailyCap": o.DailyCap = r.ReadLong(); break;
                    case "guildId": o.GuildId = r.ReadLong(); break;
                    case "history": o.History = PageResponseTreasuryInfoEntry.Read(r); break;
                    case "todayIncome": o.TodayIncome = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("blue").Long(Blue);
            w.Name("dailyCap").Long(DailyCap);
            w.Name("guildId").Long(GuildId);
            if (History != null) { w.Name("history"); w.Object(History); }
            w.Name("todayIncome").Long(TodayIncome);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of lobby-service.</summary>
    public sealed partial class TreasuryInfoEntry : IJsonObject
    {
        public long? AccountId { get; set; }
        public long BalanceAfter { get; set; }
        public DateTime? CreatedAt { get; set; }
        public long Delta { get; set; }
        public long Id { get; set; }
        public int? PhraseId { get; set; }
        /// <summary>Unknown if the server sent a value this client doesn't know: see ReasonRaw.</summary>
        public TreasuryReason Reason { get; set; }
        /// <summary>The text of Reason as the server sent it.</summary>
        public string ReasonRaw { get; set; }
        public string RefId { get; set; }

        /// <summary>Reads one TreasuryInfoEntry, or null.</summary>
        public static TreasuryInfoEntry Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new TreasuryInfoEntry();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadNullableLong(); break;
                    case "balanceAfter": o.BalanceAfter = r.ReadLong(); break;
                    case "createdAt": o.CreatedAt = r.ReadNullableDateTime(); break;
                    case "delta": o.Delta = r.ReadLong(); break;
                    case "id": o.Id = r.ReadLong(); break;
                    case "phraseId": o.PhraseId = r.ReadNullableInt(); break;
                    case "reason": o.ReasonRaw = r.ReadString(); o.Reason = EnumText.ParseTreasuryReason(o.ReasonRaw); break;
                    case "refId": o.RefId = r.ReadString(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            if (AccountId.HasValue) w.Name("accountId").Long(AccountId.Value);
            w.Name("balanceAfter").Long(BalanceAfter);
            if (CreatedAt.HasValue) w.Name("createdAt").DateTime(CreatedAt.Value);
            w.Name("delta").Long(Delta);
            w.Name("id").Long(Id);
            if (PhraseId.HasValue) w.Name("phraseId").Long(PhraseId.Value);
            if (Reason != 0 || ReasonRaw != null) w.Name("reason").String(Reason != 0 ? EnumText.Text(Reason) : ReasonRaw);
            if (RefId != null) { w.Name("refId"); w.String(RefId); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }
}
