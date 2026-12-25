using System;
using System.Collections.Generic;
using Tanio.Client.Api;
using Tanio.Client.Json;

namespace Tanio.Client.Lobby
{
    /// <summary>
    /// An object of the lobby socket's JSON (lobby.md §3). The classes read only: the lobby's pushes come in, the requests go out
    /// through the methods of <see cref="LobbyConnection"/>.
    /// </summary>
    public abstract class LobbyObject
    {
        /// <summary>Reads the value of one property; false for a name it doesn't know (then it is skipped).</summary>
        internal abstract bool ReadField(string name, JsonReader r);

        /// <summary>Reads one object into <paramref name="into"/>, or null for a JSON null.</summary>
        internal static T Read<T>(JsonReader r, T into) where T : LobbyObject
        {
            if (r.ReadNull()) return null;
            r.BeginObject();
            string name;
            while (r.NextProperty(out name))
            {
                if (!into.ReadField(name, r)) r.Skip();
            }
            return into;
        }
    }

    /// <summary>
    /// What <see cref="LobbyConnection.Poll"/> hands out: a push of the lobby (the classes ending in <c>Push</c>), or a change of the
    /// connection (<see cref="LobbyReconnecting"/>, <see cref="LobbyStopped"/>). <see cref="Data"/> is the whole <c>d</c> as it came,
    /// for a field this version of the client doesn't know yet.
    /// </summary>
    public abstract class LobbyMessage : LobbyObject
    {
        /// <summary>The <c>t</c> of the message ("presence", "party", …); empty for the changes of the connection.</summary>
        public string Type { get; internal set; }

        /// <summary>The <c>d</c> as it came; <see cref="JsonValue.Null"/> if it had none.</summary>
        public JsonValue Data { get; internal set; }

        protected LobbyMessage()
        {
            Type = "";
            Data = JsonValue.Null;
        }

        internal override bool ReadField(string name, JsonReader r)
        {
            return false;
        }

        public override string ToString()
        {
            return GetType().Name + " " + Data.ToJson();
        }
    }

    // ---- what the pushes are made of ----

    /// <summary>The values of <see cref="PresenceInfo.Status"/> (lobby.md §7).</summary>
    public static class PresenceStatus
    {
        public const string Online = "ONLINE";
        public const string Away = "AWAY";
        public const string InGame = "IN_GAME";
        public const string Offline = "OFFLINE";
    }

    /// <summary>Where a quick chat or an emote goes: <c>to</c> of <c>chat.quick</c> and <c>emote.send</c> (lobby.md §9).</summary>
    public static class LobbyTo
    {
        public const string Party = "party";
        public const string Guild = "guild";

        public static string Friend(long accountId)
        {
            return "friend:" + ApiRequest.Part(accountId);
        }
    }

    /// <summary>The presence of a friend or a party member: <c>{accountId, status, mode?, roomId?}</c>.</summary>
    public sealed class PresenceInfo : LobbyObject
    {
        public long AccountId { get; set; }

        /// <summary><see cref="PresenceStatus"/>.</summary>
        public string Status { get; set; }

        /// <summary>IN_GAME only: the mode of the game.</summary>
        public string Mode { get; set; }

        /// <summary>IN_GAME only: the room, to join it.</summary>
        public string RoomId { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "accountId": AccountId = r.ReadLong(); return true;
                case "status": Status = r.ReadString(); return true;
                case "mode": Mode = r.ReadString(); return true;
                case "roomId": RoomId = r.ReadString(); return true;
                default: return false;
            }
        }
    }

    /// <summary>A player with its presence: a friend of <c>hello</c> and <c>friend.added</c>, a member of a party.</summary>
    public sealed class PlayerEntry : LobbyObject
    {
        public CardInfo Card { get; set; }
        public PresenceInfo Presence { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "card": Card = CardInfo.Read(r); return true;
                case "presence": Presence = Read(r, new PresenceInfo()); return true;
                default: return false;
            }
        }
    }

    /// <summary>My guild in <c>hello</c>: <c>{guildId, tag, role}</c>; the rest with <c>GET /social/guild</c>.</summary>
    public sealed class GuildEntry : LobbyObject
    {
        public long GuildId { get; set; }
        public string Tag { get; set; }

        /// <summary>LEADER, VICE or MEMBER.</summary>
        public string Role { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "guildId": GuildId = r.ReadLong(); return true;
                case "tag": Tag = r.ReadString(); return true;
                case "role": Role = r.ReadString(); return true;
                default: return false;
            }
        }
    }

    /// <summary>A party (lobby.md §10): the members in the order they joined.</summary>
    public sealed class PartyInfo : LobbyObject
    {
        public long PartyId { get; set; }

        /// <summary>The account id of the leader.</summary>
        public long Leader { get; set; }

        public List<PlayerEntry> Members { get; set; }
        public DateTime? CreatedAt { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "partyId": PartyId = r.ReadLong(); return true;
                case "leader": Leader = r.ReadLong(); return true;
                case "members": Members = r.ReadList(rr => Read(rr, new PlayerEntry())); return true;
                case "createdAt": CreatedAt = r.ReadNullableDateTime(); return true;
                default: return false;
            }
        }
    }

    /// <summary>The squad of my guild for a guild match (lobby.md §11).</summary>
    public sealed class SquadInfo : LobbyObject
    {
        public long SquadId { get; set; }
        public long GuildId { get; set; }

        /// <summary>The account id of who opened it.</summary>
        public long Opener { get; set; }

        public int Size { get; set; }

        /// <summary>FORMING, QUEUED, STARTING or PLAYING.</summary>
        public string State { get; set; }

        /// <summary>GUILD_WAR or GUILD_CLASH; null while FORMING.</summary>
        public string Mode { get; set; }

        public List<SquadMember> Members { get; set; }

        /// <summary>Only while QUEUED.</summary>
        public DateTime? QueuedAt { get; set; }

        /// <summary>Only while PLAYING.</summary>
        public long? GuildMatchId { get; set; }

        public DateTime? CreatedAt { get; set; }

        /// <summary>The squad of a tournament game, else null.</summary>
        public SquadTournament Tournament { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "squadId": SquadId = r.ReadLong(); return true;
                case "guildId": GuildId = r.ReadLong(); return true;
                case "opener": Opener = r.ReadLong(); return true;
                case "size": Size = r.ReadInt(); return true;
                case "state": State = r.ReadString(); return true;
                case "mode": Mode = r.ReadString(); return true;
                case "members": Members = r.ReadList(rr => Read(rr, new SquadMember())); return true;
                case "queuedAt": QueuedAt = r.ReadNullableDateTime(); return true;
                case "guildMatchId": GuildMatchId = r.ReadNullableLong(); return true;
                case "createdAt": CreatedAt = r.ReadNullableDateTime(); return true;
                case "tournament": Tournament = Read(r, new SquadTournament()); return true;
                default: return false;
            }
        }
    }

    public sealed class SquadMember : LobbyObject
    {
        public CardInfo Card { get; set; }
        public bool Ready { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "card": Card = CardInfo.Read(r); return true;
                case "ready": Ready = r.ReadBool(); return true;
                default: return false;
            }
        }
    }

    /// <summary>The tournament game of a squad: <c>{contestId, round, slot, gameNo, dueAt}</c>.</summary>
    public sealed class SquadTournament : LobbyObject
    {
        public long ContestId { get; set; }
        public int Round { get; set; }
        public int Slot { get; set; }
        public int GameNo { get; set; }
        public DateTime? DueAt { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "contestId": ContestId = r.ReadLong(); return true;
                case "round": Round = r.ReadInt(); return true;
                case "slot": Slot = r.ReadInt(); return true;
                case "gameNo": GameNo = r.ReadInt(); return true;
                case "dueAt": DueAt = r.ReadNullableDateTime(); return true;
                default: return false;
            }
        }
    }

    // ---- the pushes (lobby.md §3) ----

    /// <summary>
    /// <c>hello</c>: the first message of every connection, also after a reconnect; the state of now, so the game draws its lists
    /// again from it.
    /// </summary>
    public sealed class HelloPush : LobbyMessage
    {
        /// <summary>My card; null in the first second of a new player.</summary>
        public CardInfo Me { get; set; }

        public List<PlayerEntry> Friends { get; set; }

        /// <summary>The open friend requests, incoming and outgoing.</summary>
        public FriendRequests Requests { get; set; }

        /// <summary>My party, or null.</summary>
        public PartyInfo Party { get; set; }

        /// <summary>My guild, or null.</summary>
        public GuildEntry Guild { get; set; }

        /// <summary>The modes open now.</summary>
        public List<string> Modes { get; set; }

        /// <summary><c>GET /social/catalog</c> again only when this differs from the kept one.</summary>
        public string CatalogVersion { get; set; }

        public DateTime? ServerTime { get; set; }

        /// <summary>The squad of my guild, or null.</summary>
        public SquadInfo Squad { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "me": Me = CardInfo.Read(r); return true;
                case "friends": Friends = r.ReadList(rr => Read(rr, new PlayerEntry())); return true;
                case "requests": Requests = FriendRequests.Read(r); return true;
                case "party": Party = Read(r, new PartyInfo()); return true;
                case "guild": Guild = Read(r, new GuildEntry()); return true;
                case "modes": Modes = r.ReadList(rr => rr.ReadString()); return true;
                case "catalogVersion": CatalogVersion = r.ReadString(); return true;
                case "serverTime": ServerTime = r.ReadNullableDateTime(); return true;
                case "squad": Squad = Read(r, new SquadInfo()); return true;
                default: return false;
            }
        }
    }

    /// <summary><c>presence</c>: a friend or a party member changed.</summary>
    public sealed class PresencePush : LobbyMessage
    {
        public PresenceInfo Presence { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            if (Presence == null) Presence = new PresenceInfo();
            return Presence.ReadField(name, r);
        }
    }

    /// <summary><c>friend.request</c>: a request to me, with the sender's card.</summary>
    public sealed class FriendRequestPush : LobbyMessage
    {
        public long Id { get; set; }
        public CardInfo Card { get; set; }
        public DateTime? CreatedAt { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "id": Id = r.ReadLong(); return true;
                case "card": Card = CardInfo.Read(r); return true;
                case "createdAt": CreatedAt = r.ReadNullableDateTime(); return true;
                default: return false;
            }
        }
    }

    /// <summary><c>friend.added</c>: a new friend, with its presence.</summary>
    public sealed class FriendAddedPush : LobbyMessage
    {
        public PlayerEntry Friend { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            if (Friend == null) Friend = new PlayerEntry();
            return Friend.ReadField(name, r);
        }
    }

    /// <summary><c>friend.removed</c>.</summary>
    public sealed class FriendRemovedPush : LobbyMessage
    {
        public long AccountId { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            if (name != "accountId") return false;
            AccountId = r.ReadLong();
            return true;
        }
    }

    /// <summary><c>friend.request.gone</c>: a request was taken back, accepted or declined (to both sides).</summary>
    public sealed class FriendRequestGonePush : LobbyMessage
    {
        public long Id { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            if (name != "id") return false;
            Id = r.ReadLong();
            return true;
        }
    }

    /// <summary><c>chat.quick</c>: a phrase of the catalog from a friend, the party or the guild.</summary>
    public sealed class ChatQuickPush : LobbyMessage
    {
        public long From { get; set; }

        /// <summary>party, guild or friend.</summary>
        public string Channel { get; set; }

        public int PhraseId { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "from": From = r.ReadLong(); return true;
                case "channel": Channel = r.ReadString(); return true;
                case "phraseId": PhraseId = r.ReadInt(); return true;
                default: return false;
            }
        }
    }

    /// <summary><c>emote</c>: an emote of the catalog.</summary>
    public sealed class EmotePush : LobbyMessage
    {
        public long From { get; set; }

        /// <summary>party, guild or friend.</summary>
        public string Channel { get; set; }

        public int EmoteId { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "from": From = r.ReadLong(); return true;
                case "channel": Channel = r.ReadString(); return true;
                case "emoteId": EmoteId = r.ReadInt(); return true;
                default: return false;
            }
        }
    }

    /// <summary><c>party.invited</c>: an invite to a party, open until <see cref="ExpiresAt"/> (60 s).</summary>
    public sealed class PartyInvitedPush : LobbyMessage
    {
        public long InviteId { get; set; }
        public CardInfo From { get; set; }

        /// <summary>The members of that party now.</summary>
        public List<CardInfo> Members { get; set; }

        public DateTime? ExpiresAt { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "inviteId": InviteId = r.ReadLong(); return true;
                case "from": From = CardInfo.Read(r); return true;
                case "members": Members = r.ReadList(rr => CardInfo.Read(rr)); return true;
                case "expiresAt": ExpiresAt = r.ReadNullableDateTime(); return true;
                default: return false;
            }
        }
    }

    /// <summary><c>party</c>: my party as it is now (after every change).</summary>
    public sealed class PartyPush : LobbyMessage
    {
        public PartyInfo Party { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            if (Party == null) Party = new PartyInfo();
            return Party.ReadField(name, r);
        }
    }

    /// <summary>The values of <see cref="PartyGonePush.Reason"/> and <see cref="SquadGonePush.Reason"/>.</summary>
    public static class GoneReason
    {
        public const string Left = "LEFT";
        public const string Kicked = "KICKED";
        public const string Offline = "OFFLINE";

        /// <summary>A party: the last other member left.</summary>
        public const string Ended = "ENDED";

        /// <summary>An admin broke it up.</summary>
        public const string Broken = "BROKEN";

        /// <summary>A squad: I am no longer a member of its guild.</summary>
        public const string NotMember = "NOT_MEMBER";

        /// <summary>A squad: the opener closed it.</summary>
        public const string Closed = "CLOSED";

        /// <summary>A squad: a tournament game took the place.</summary>
        public const string Contest = "CONTEST";
    }

    /// <summary><c>party.gone</c>: I am no longer in that party (<see cref="GoneReason"/>).</summary>
    public sealed class PartyGonePush : LobbyMessage
    {
        public long PartyId { get; set; }
        public string Reason { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "partyId": PartyId = r.ReadLong(); return true;
                case "reason": Reason = r.ReadString(); return true;
                default: return false;
            }
        }
    }

    /// <summary>
    /// <c>match.found</c>: my ticket after <c>party.play</c> or for a guild match: connect to the game socket at once
    /// (<see cref="Game.GameConnection.ConnectAsync"/> with <c>Match.WsPath</c> and <c>Match.Ticket</c>).
    /// </summary>
    public sealed class MatchFoundPush : LobbyMessage
    {
        public PlayAnswer Match { get; set; }
    }

    /// <summary><c>squad</c>: the squad of my guild as it is now.</summary>
    public sealed class SquadPush : LobbyMessage
    {
        public SquadInfo Squad { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            if (Squad == null) Squad = new SquadInfo();
            return Squad.ReadField(name, r);
        }
    }

    /// <summary><c>squad.gone</c>: I am no longer in that squad (<see cref="GoneReason"/>).</summary>
    public sealed class SquadGonePush : LobbyMessage
    {
        public long SquadId { get; set; }
        public string Reason { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "squadId": SquadId = r.ReadLong(); return true;
                case "reason": Reason = r.ReadString(); return true;
                default: return false;
            }
        }
    }

    /// <summary><c>squad.closed</c>: the squad of my guild ended.</summary>
    public sealed class SquadClosedPush : LobbyMessage
    {
        public long SquadId { get; set; }
        public long GuildId { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "squadId": SquadId = r.ReadLong(); return true;
                case "guildId": GuildId = r.ReadLong(); return true;
                default: return false;
            }
        }
    }

    /// <summary><c>squad.failed</c>: the start of a guild match failed; <see cref="AccountIds"/> couldn't play (may be empty).</summary>
    public sealed class SquadFailedPush : LobbyMessage
    {
        public string Code { get; set; }
        public string Message { get; set; }
        public List<long> AccountIds { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "code": Code = r.ReadString(); return true;
                case "message": Message = r.ReadString(); return true;
                case "accountIds": AccountIds = r.ReadList(rr => rr.ReadLong()); return true;
                default: return false;
            }
        }
    }

    /// <summary><c>guild.updated</c>: something of my guild changed, or I joined or left one: load <c>GET /social/guild</c> again.</summary>
    public sealed class GuildUpdatedPush : LobbyMessage
    {
        public long GuildId { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            if (name != "guildId") return false;
            GuildId = r.ReadLong();
            return true;
        }
    }

    /// <summary><c>guild.broadcast</c>: a phrase or an emote of the leader or a vice to the whole guild.</summary>
    public sealed class GuildBroadcastPush : LobbyMessage
    {
        public long From { get; set; }
        public int? PhraseId { get; set; }
        public int? EmoteId { get; set; }

        internal override bool ReadField(string name, JsonReader r)
        {
            switch (name)
            {
                case "from": From = r.ReadLong(); return true;
                case "phraseId": PhraseId = r.ReadNullableInt(); return true;
                case "emoteId": EmoteId = r.ReadNullableInt(); return true;
                default: return false;
            }
        }
    }

    /// <summary>The values of <see cref="NotifyPush.Kind"/> (lobby.md §3).</summary>
    public static class NotifyKind
    {
        public const string Notice = "NOTICE";
        public const string GuildInvite = "GUILD_INVITE";
        public const string GuildRequest = "GUILD_REQUEST";
        public const string GuildAccepted = "GUILD_ACCEPTED";
        public const string GuildKicked = "GUILD_KICKED";
        public const string GuildChallenge = "GUILD_CHALLENGE";
        public const string GuildChallengeDeclined = "GUILD_CHALLENGE_DECLINED";
        public const string GuildChallengeAgreed = "GUILD_CHALLENGE_AGREED";
        public const string GuildChallengeCancelled = "GUILD_CHALLENGE_CANCELLED";
        public const string GuildChallengeSoon = "GUILD_CHALLENGE_SOON";
        public const string ContestPrize = "CONTEST_PRIZE";
        public const string ContestMatchSoon = "CONTEST_MATCH_SOON";
    }

    /// <summary>
    /// <c>notify {kind, data}</c>. The kinds this client knows come as the classes below (all of them are a <c>NotifyPush</c>);
    /// a newer kind comes as a plain <c>NotifyPush</c> with its <see cref="Content"/>.
    /// </summary>
    public class NotifyPush : LobbyMessage
    {
        /// <summary><see cref="NotifyKind"/>.</summary>
        public string Kind { get; internal set; }

        /// <summary>The <c>data</c> of the notification, as it came.</summary>
        public JsonValue Content { get; internal set; }

        internal NotifyPush()
        {
            Content = JsonValue.Null;
        }

        /// <summary>Reads the fields of <c>data</c>; false for a name it doesn't know.</summary>
        internal virtual bool ReadContent(string name, JsonReader r)
        {
            return false;
        }
    }

    /// <summary>NOTICE: a text of an admin to everybody online.</summary>
    public sealed class AdminNoticePush : NotifyPush
    {
        public string Text { get; set; }

        internal override bool ReadContent(string name, JsonReader r)
        {
            if (name != "text") return false;
            Text = r.ReadString();
            return true;
        }
    }

    /// <summary>GUILD_INVITE: a guild invites me (open 7 days; accept with <c>POST /social/guild/invites/{id}/accept</c>).</summary>
    public sealed class GuildInvitePush : NotifyPush
    {
        public long InviteId { get; set; }
        public GuildCard Guild { get; set; }

        /// <summary>Null while that card isn't visible.</summary>
        public CardInfo InvitedBy { get; set; }

        internal override bool ReadContent(string name, JsonReader r)
        {
            switch (name)
            {
                case "inviteId": InviteId = r.ReadLong(); return true;
                case "guild": Guild = GuildCard.Read(r); return true;
                case "invitedBy": InvitedBy = CardInfo.Read(r); return true;
                default: return false;
            }
        }
    }

    /// <summary>GUILD_REQUEST: to the leader and the vices, a player asks to join.</summary>
    public sealed class GuildRequestPush : NotifyPush
    {
        public long RequestId { get; set; }
        public long GuildId { get; set; }
        public CardInfo Card { get; set; }

        internal override bool ReadContent(string name, JsonReader r)
        {
            switch (name)
            {
                case "requestId": RequestId = r.ReadLong(); return true;
                case "guildId": GuildId = r.ReadLong(); return true;
                case "card": Card = CardInfo.Read(r); return true;
                default: return false;
            }
        }
    }

    /// <summary>GUILD_ACCEPTED (my request was accepted) or GUILD_KICKED (I was kicked): only the guild id.</summary>
    public sealed class GuildChangePush : NotifyPush
    {
        public long GuildId { get; set; }

        internal override bool ReadContent(string name, JsonReader r)
        {
            if (name != "guildId") return false;
            GuildId = r.ReadLong();
            return true;
        }
    }

    /// <summary>
    /// GUILD_CHALLENGE, GUILD_CHALLENGE_DECLINED, GUILD_CHALLENGE_AGREED, GUILD_CHALLENGE_CANCELLED and GUILD_CHALLENGE_SOON: the
    /// challenge as <c>GET /social/guild/challenges</c> shows it; <see cref="NotifyPush.Kind"/> says what happened.
    /// </summary>
    public sealed class GuildChallengePush : NotifyPush
    {
        public ChallengeInfo Challenge { get; set; }
    }

    /// <summary>CONTEST_PRIZE: the contest prize of my guild was paid.</summary>
    public sealed class ContestPrizePush : NotifyPush
    {
        public long ContestId { get; set; }

        /// <summary>The name of the contest by language ("en", "ko").</summary>
        public Dictionary<string, string> Name { get; set; }

        public int Place { get; set; }
        public long TreasuryBlue { get; set; }

        /// <summary>A box for the members who took part.</summary>
        public bool Box { get; set; }

        internal override bool ReadContent(string name, JsonReader r)
        {
            switch (name)
            {
                case "contestId": ContestId = r.ReadLong(); return true;
                case "name": Name = r.ReadMap(rr => rr.ReadString()); return true;
                case "place": Place = r.ReadInt(); return true;
                case "treasuryBlue": TreasuryBlue = r.ReadLong(); return true;
                case "box": Box = r.ReadBool(); return true;
                default: return false;
            }
        }
    }

    /// <summary>CONTEST_MATCH_SOON: to the roster of a tournament game, 3 minutes before it; the squad is open.</summary>
    public sealed class ContestMatchSoonPush : NotifyPush
    {
        public long ContestId { get; set; }

        /// <summary>The name of the contest by language ("en", "ko").</summary>
        public Dictionary<string, string> Name { get; set; }

        public int Round { get; set; }
        public int Slot { get; set; }
        public int GameNo { get; set; }
        public bool FinalSlot { get; set; }
        public DateTime? StartsAt { get; set; }
        public GuildBadge Opponent { get; set; }

        internal override bool ReadContent(string name, JsonReader r)
        {
            switch (name)
            {
                case "contestId": ContestId = r.ReadLong(); return true;
                case "name": Name = r.ReadMap(rr => rr.ReadString()); return true;
                case "round": Round = r.ReadInt(); return true;
                case "slot": Slot = r.ReadInt(); return true;
                case "gameNo": GameNo = r.ReadInt(); return true;
                case "finalSlot": FinalSlot = r.ReadBool(); return true;
                case "startsAt": StartsAt = r.ReadNullableDateTime(); return true;
                case "opponent": Opponent = GuildBadge.Read(r); return true;
                default: return false;
            }
        }
    }

    /// <summary>A push of a type this client doesn't know (a newer lobby): only <see cref="LobbyMessage.Type"/> and its data.</summary>
    public sealed class UnknownPush : LobbyMessage
    {
    }

    // ---- the changes of the connection ----

    /// <summary>
    /// The connection ended and the library connects again after <see cref="RetryInMs"/> (0 = at once). A <see cref="HelloPush"/>
    /// follows when it is back: the lists are drawn again from it. Requests fail meanwhile.
    /// </summary>
    public sealed class LobbyReconnecting : LobbyMessage
    {
        /// <summary>The close status of the lobby (lobby.md §2), or 0: no connection, a refused handshake, a dead socket.</summary>
        public int CloseStatus { get; internal set; }

        /// <summary>What happened, for the log.</summary>
        public string Text { get; internal set; }

        public int RetryInMs { get; internal set; }
    }

    /// <summary>Why the lobby stopped for good (<see cref="LobbyStopped"/>).</summary>
    public enum LobbyStopReason
    {
        /// <summary><see cref="LobbyConnection.Stop"/> was called.</summary>
        Stopped,

        /// <summary>Nobody is logged in any more: the refresh token is no longer valid, or the account was banned (4403). Show the login.</summary>
        LoggedOut,

        /// <summary>Another phone of this account connected (4409). Offer to connect here again (<see cref="LobbyConnection.Start"/>).</summary>
        Replaced,

        /// <summary>The refresh answered CLIENT_TOO_OLD: the app must be updated.</summary>
        UpdateNeeded,
    }

    /// <summary>The lobby stopped and doesn't connect again by itself; the last message of a connection.</summary>
    public sealed class LobbyStopped : LobbyMessage
    {
        public LobbyStopReason Reason { get; internal set; }

        /// <summary>The close status, or 0.</summary>
        public int CloseStatus { get; internal set; }

        public string Text { get; internal set; }
    }

    /// <summary>Makes the push of one frame of the lobby.</summary>
    internal static class LobbyPushes
    {
        internal static LobbyMessage New(string type, JsonValue d)
        {
            switch (type)
            {
                case "hello": return new HelloPush();
                case "presence": return new PresencePush();
                case "friend.request": return new FriendRequestPush();
                case "friend.added": return new FriendAddedPush();
                case "friend.removed": return new FriendRemovedPush();
                case "friend.request.gone": return new FriendRequestGonePush();
                case "chat.quick": return new ChatQuickPush();
                case "emote": return new EmotePush();
                case "party.invited": return new PartyInvitedPush();
                case "party": return new PartyPush();
                case "party.gone": return new PartyGonePush();
                case "match.found": return new MatchFoundPush();
                case "squad": return new SquadPush();
                case "squad.gone": return new SquadGonePush();
                case "squad.closed": return new SquadClosedPush();
                case "squad.failed": return new SquadFailedPush();
                case "guild.updated": return new GuildUpdatedPush();
                case "guild.broadcast": return new GuildBroadcastPush();
                case "notify": return NewNotify(d["kind"].AsString());
                default: return new UnknownPush();
            }
        }

        static NotifyPush NewNotify(string kind)
        {
            switch (kind)
            {
                case NotifyKind.Notice: return new AdminNoticePush();
                case NotifyKind.GuildInvite: return new GuildInvitePush();
                case NotifyKind.GuildRequest: return new GuildRequestPush();
                case NotifyKind.GuildAccepted:
                case NotifyKind.GuildKicked: return new GuildChangePush();
                case NotifyKind.GuildChallenge:
                case NotifyKind.GuildChallengeDeclined:
                case NotifyKind.GuildChallengeAgreed:
                case NotifyKind.GuildChallengeCancelled:
                case NotifyKind.GuildChallengeSoon: return new GuildChallengePush();
                case NotifyKind.ContestPrize: return new ContestPrizePush();
                case NotifyKind.ContestMatchSoon: return new ContestMatchSoonPush();
                default: return new NotifyPush();
            }
        }

        /// <summary>
        /// Reads the <c>d</c> of a push into its class. <paramref name="skipped"/> (tests) hears every property this client
        /// doesn't know. A JsonException for a <c>d</c> that doesn't fit.
        /// </summary>
        internal static LobbyMessage Read(string type, JsonValue d, Action<string> skipped)
        {
            LobbyMessage m = New(type, d);
            m.Type = type;
            m.Data = d;
            if (m is UnknownPush) return m;
            var r = new JsonReader(d.ToJson()) { SkippedProperty = skipped };
            var notify = m as NotifyPush;
            if (notify != null) ReadNotify(notify, r);
            else if (m is MatchFoundPush) ((MatchFoundPush)m).Match = PlayAnswer.Read(r);
            else LobbyObject.Read(r, m);
            r.End();
            return m;
        }

        static void ReadNotify(NotifyPush m, JsonReader r)
        {
            if (r.ReadNull()) return;
            r.BeginObject();
            string name;
            while (r.NextProperty(out name))
            {
                if (name == "kind")
                {
                    m.Kind = r.ReadString();
                }
                else if (name == "data")
                {
                    m.Content = m.Data["data"];
                    var challenge = m as GuildChallengePush;
                    if (challenge != null) challenge.Challenge = ChallengeInfo.Read(r);
                    else ReadContent(m, r);
                }
                else
                {
                    r.Skip();
                }
            }
        }

        static void ReadContent(NotifyPush m, JsonReader r)
        {
            if (r.ReadNull()) return;
            if (m.GetType() == typeof(NotifyPush)) // a kind this client doesn't know: the content as it came, nothing skipped
            {
                r.ReadValue();
                return;
            }
            r.BeginObject();
            string name;
            while (r.NextProperty(out name))
            {
                if (!m.ReadContent(name, r)) r.Skip();
            }
        }
    }
}
