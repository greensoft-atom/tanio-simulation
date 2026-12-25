// Made by client/tools/gen_api.py from client/api/ranking.json. Don't change it here: change the Java code, write the OpenAPI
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
        /// <summary>The calls of LeaderboardController in ranking-service.</summary>
        public LeaderboardCalls Leaderboard { get { return leaderboard ?? (leaderboard = new LeaderboardCalls(this)); } }
        LeaderboardCalls leaderboard;

        /// <summary>The calls of MatchController in ranking-service.</summary>
        public MatchCalls Match { get { return match ?? (match = new MatchCalls(this)); } }
        MatchCalls match;

        /// <summary>The calls of MatchResultController in ranking-service.</summary>
        public MatchResultCalls MatchResult { get { return matchResult ?? (matchResult = new MatchResultCalls(this)); } }
        MatchResultCalls matchResult;

        /// <summary>The calls of StatsController in ranking-service.</summary>
        public StatsCalls Stats { get { return stats ?? (stats = new StatsCalls(this)); } }
        StatsCalls stats;
    }

    /// <summary>The calls of LeaderboardController in ranking-service: api.Leaderboard.</summary>
    public sealed class LeaderboardCalls
    {
        readonly TanioApi api;

        internal LeaderboardCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>A board: score (best life) or kills (sum) per mode and period, or level. The top and my rank</summary>
        /// <remarks>GET /api/v1/leaderboards/{board}</remarks>
        public Task<BoardPage> BoardAsync(string board, string mode = null, string period = null, int? limit = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/leaderboards/" + ApiRequest.Part(board), true);
            request.Query("mode", mode);
            request.Query("period", period);
            request.Query("limit", limit);
            return api.SendAsync(request, r => BoardPage.Read(r), cancel);
        }
    }

    /// <summary>The calls of MatchController in ranking-service: api.Match.</summary>
    public sealed class MatchCalls
    {
        readonly TanioApi api;

        internal MatchCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>My lives of the last 35 days, newest first. The next page: ?cursor=(nextCursor)</summary>
        /// <remarks>GET /api/v1/me/matches</remarks>
        public Task<PageResponseLifeInfo> MineAsync(int? limit = null, long? cursor = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/me/matches", true);
            request.Query("limit", limit);
            request.Query("cursor", cursor);
            return api.SendAsync(request, r => PageResponseLifeInfo.Read(r), cancel);
        }
    }

    /// <summary>The calls of MatchResultController in ranking-service: api.MatchResult.</summary>
    public sealed class MatchResultCalls
    {
        readonly TanioApi api;

        internal MatchResultCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>My matches of the last 35 days (Domination), newest first: outcome, qualified, score. Next page: ?cursor=</summary>
        /// <remarks>GET /api/v1/me/match-results</remarks>
        public Task<PageResponseMatchInfo> MineAsync(int? limit = null, long? cursor = null, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/me/match-results", true);
            request.Query("limit", limit);
            request.Query("cursor", cursor);
            return api.SendAsync(request, r => PageResponseMatchInfo.Read(r), cancel);
        }
    }

    /// <summary>The calls of StatsController in ranking-service: api.Stats.</summary>
    public sealed class StatsCalls
    {
        readonly TanioApi api;

        internal StatsCalls(TanioApi api)
        {
            this.api = api;
        }

        /// <summary>My totals per mode: lives, kills (without bots), deaths, best score, seconds played</summary>
        /// <remarks>GET /api/v1/me/stats</remarks>
        public Task<StatsInfo> MineAsync(CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/me/stats", true);
            return api.SendAsync(request, r => StatsInfo.Read(r), cancel);
        }

        /// <summary>The totals of another player. 404 for a deleted account</summary>
        /// <remarks>GET /api/v1/players/{id}/stats</remarks>
        public Task<StatsInfo> OfAsync(long id, CancellationToken cancel = default(CancellationToken))
        {
            var request = new ApiRequest("GET", "/api/v1/players/" + ApiRequest.Part(id) + "/stats", true);
            return api.SendAsync(request, r => StatsInfo.Read(r), cancel);
        }
    }

    /// <summary>A JSON object of ranking-service.</summary>
    public sealed partial class BoardPage : IJsonObject
    {
        public string Board { get; set; }
        public List<BoardPageEntry> Entries { get; set; }
        public BoardPageMe Me { get; set; }
        public string Mode { get; set; }
        public string Period { get; set; }
        public string PeriodKey { get; set; }

        /// <summary>Reads one BoardPage, or null.</summary>
        public static BoardPage Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new BoardPage();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "board": o.Board = r.ReadString(); break;
                    case "entries": o.Entries = r.ReadList(rr => BoardPageEntry.Read(rr)); break;
                    case "me": o.Me = BoardPageMe.Read(r); break;
                    case "mode": o.Mode = r.ReadString(); break;
                    case "period": o.Period = r.ReadString(); break;
                    case "periodKey": o.PeriodKey = r.ReadString(); break;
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
            if (Me != null) { w.Name("me"); w.Object(Me); }
            if (Mode != null) { w.Name("mode"); w.String(Mode); }
            if (Period != null) { w.Name("period"); w.String(Period); }
            if (PeriodKey != null) { w.Name("periodKey"); w.String(PeriodKey); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of ranking-service.</summary>
    public sealed partial class BoardPageEntry : IJsonObject
    {
        public long AccountId { get; set; }
        public string Avatar { get; set; }
        public string GuildTag { get; set; }
        public int Level { get; set; }
        public string Nickname { get; set; }
        public int Rank { get; set; }
        public int Tag { get; set; }
        public long Value { get; set; }

        /// <summary>Reads one BoardPageEntry, or null.</summary>
        public static BoardPageEntry Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new BoardPageEntry();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadLong(); break;
                    case "avatar": o.Avatar = r.ReadString(); break;
                    case "guildTag": o.GuildTag = r.ReadString(); break;
                    case "level": o.Level = r.ReadInt(); break;
                    case "nickname": o.Nickname = r.ReadString(); break;
                    case "rank": o.Rank = r.ReadInt(); break;
                    case "tag": o.Tag = r.ReadInt(); break;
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
            w.Name("accountId").Long(AccountId);
            if (Avatar != null) { w.Name("avatar"); w.String(Avatar); }
            if (GuildTag != null) { w.Name("guildTag"); w.String(GuildTag); }
            w.Name("level").Long(Level);
            if (Nickname != null) { w.Name("nickname"); w.String(Nickname); }
            w.Name("rank").Long(Rank);
            w.Name("tag").Long(Tag);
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

    /// <summary>A JSON object of ranking-service.</summary>
    public sealed partial class BoardPageMe : IJsonObject
    {
        public int? Rank { get; set; }
        public long Value { get; set; }

        /// <summary>Reads one BoardPageMe, or null.</summary>
        public static BoardPageMe Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new BoardPageMe();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "rank": o.Rank = r.ReadNullableInt(); break;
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
            if (Rank.HasValue) w.Name("rank").Long(Rank.Value);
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

    /// <summary>A JSON object of ranking-service.</summary>
    public sealed partial class LifeInfo : IJsonObject
    {
        public int ActiveSeconds { get; set; }
        public int BotKills { get; set; }
        public string EndReason { get; set; }
        public DateTime? EndedAt { get; set; }
        public int Gems { get; set; }
        public int Kills { get; set; }
        public string LifeId { get; set; }
        public int MaxLevel { get; set; }
        public string Mode { get; set; }
        public long Score { get; set; }
        public int Shapes { get; set; }
        public DateTime? StartedAt { get; set; }

        /// <summary>Reads one LifeInfo, or null.</summary>
        public static LifeInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new LifeInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "activeSeconds": o.ActiveSeconds = r.ReadInt(); break;
                    case "botKills": o.BotKills = r.ReadInt(); break;
                    case "endReason": o.EndReason = r.ReadString(); break;
                    case "endedAt": o.EndedAt = r.ReadNullableDateTime(); break;
                    case "gems": o.Gems = r.ReadInt(); break;
                    case "kills": o.Kills = r.ReadInt(); break;
                    case "lifeId": o.LifeId = r.ReadString(); break;
                    case "maxLevel": o.MaxLevel = r.ReadInt(); break;
                    case "mode": o.Mode = r.ReadString(); break;
                    case "score": o.Score = r.ReadLong(); break;
                    case "shapes": o.Shapes = r.ReadInt(); break;
                    case "startedAt": o.StartedAt = r.ReadNullableDateTime(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("activeSeconds").Long(ActiveSeconds);
            w.Name("botKills").Long(BotKills);
            if (EndReason != null) { w.Name("endReason"); w.String(EndReason); }
            if (EndedAt.HasValue) w.Name("endedAt").DateTime(EndedAt.Value);
            w.Name("gems").Long(Gems);
            w.Name("kills").Long(Kills);
            if (LifeId != null) { w.Name("lifeId"); w.String(LifeId); }
            w.Name("maxLevel").Long(MaxLevel);
            if (Mode != null) { w.Name("mode"); w.String(Mode); }
            w.Name("score").Long(Score);
            w.Name("shapes").Long(Shapes);
            if (StartedAt.HasValue) w.Name("startedAt").DateTime(StartedAt.Value);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of ranking-service.</summary>
    public sealed partial class MatchInfo : IJsonObject
    {
        public bool Counted { get; set; }
        public string EndReason { get; set; }
        public DateTime? EndedAt { get; set; }
        public int Kills { get; set; }
        public string MatchId { get; set; }
        public string Mode { get; set; }
        public string Outcome { get; set; }
        public bool Qualified { get; set; }
        public long Score { get; set; }
        public int Seconds { get; set; }
        public DateTime? StartedAt { get; set; }
        public int Team { get; set; }
        public int Winner { get; set; }

        /// <summary>Reads one MatchInfo, or null.</summary>
        public static MatchInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new MatchInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "counted": o.Counted = r.ReadBool(); break;
                    case "endReason": o.EndReason = r.ReadString(); break;
                    case "endedAt": o.EndedAt = r.ReadNullableDateTime(); break;
                    case "kills": o.Kills = r.ReadInt(); break;
                    case "matchId": o.MatchId = r.ReadString(); break;
                    case "mode": o.Mode = r.ReadString(); break;
                    case "outcome": o.Outcome = r.ReadString(); break;
                    case "qualified": o.Qualified = r.ReadBool(); break;
                    case "score": o.Score = r.ReadLong(); break;
                    case "seconds": o.Seconds = r.ReadInt(); break;
                    case "startedAt": o.StartedAt = r.ReadNullableDateTime(); break;
                    case "team": o.Team = r.ReadInt(); break;
                    case "winner": o.Winner = r.ReadInt(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("counted").Bool(Counted);
            if (EndReason != null) { w.Name("endReason"); w.String(EndReason); }
            if (EndedAt.HasValue) w.Name("endedAt").DateTime(EndedAt.Value);
            w.Name("kills").Long(Kills);
            if (MatchId != null) { w.Name("matchId"); w.String(MatchId); }
            if (Mode != null) { w.Name("mode"); w.String(Mode); }
            if (Outcome != null) { w.Name("outcome"); w.String(Outcome); }
            w.Name("qualified").Bool(Qualified);
            w.Name("score").Long(Score);
            w.Name("seconds").Long(Seconds);
            if (StartedAt.HasValue) w.Name("startedAt").DateTime(StartedAt.Value);
            w.Name("team").Long(Team);
            w.Name("winner").Long(Winner);
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of ranking-service.</summary>
    public sealed partial class PageResponseLifeInfo : IJsonObject
    {
        public List<LifeInfo> Items { get; set; }
        public long? NextCursor { get; set; }

        /// <summary>Reads one PageResponseLifeInfo, or null.</summary>
        public static PageResponseLifeInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PageResponseLifeInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "items": o.Items = r.ReadList(rr => LifeInfo.Read(rr)); break;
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

    /// <summary>A JSON object of ranking-service.</summary>
    public sealed partial class PageResponseMatchInfo : IJsonObject
    {
        public List<MatchInfo> Items { get; set; }
        public long? NextCursor { get; set; }

        /// <summary>Reads one PageResponseMatchInfo, or null.</summary>
        public static PageResponseMatchInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new PageResponseMatchInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "items": o.Items = r.ReadList(rr => MatchInfo.Read(rr)); break;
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

    /// <summary>A JSON object of ranking-service.</summary>
    public sealed partial class StatsInfo : IJsonObject
    {
        public long AccountId { get; set; }
        public List<StatsInfoModeStats> Modes { get; set; }
        public StatsInfoModeStats Total { get; set; }

        /// <summary>Reads one StatsInfo, or null.</summary>
        public static StatsInfo Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new StatsInfo();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "accountId": o.AccountId = r.ReadLong(); break;
                    case "modes": o.Modes = r.ReadList(rr => StatsInfoModeStats.Read(rr)); break;
                    case "total": o.Total = StatsInfoModeStats.Read(r); break;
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
            if (Modes != null) { w.Name("modes"); w.List(Modes, (ww, vv) => ww.Object(vv)); }
            if (Total != null) { w.Name("total"); w.Object(Total); }
            w.EndObject();
        }

        public override string ToString()
        {
            var w = new JsonWriter();
            Write(w);
            return w.ToString();
        }
    }

    /// <summary>A JSON object of ranking-service.</summary>
    public sealed partial class StatsInfoModeStats : IJsonObject
    {
        public long BestScore { get; set; }
        public long Deaths { get; set; }
        public long Games { get; set; }
        public long Kills { get; set; }
        public string Mode { get; set; }
        public long PlaySeconds { get; set; }
        public long Wins { get; set; }

        /// <summary>Reads one StatsInfoModeStats, or null.</summary>
        public static StatsInfoModeStats Read(JsonReader r)
        {
            if (r.ReadNull()) return null;
            var o = new StatsInfoModeStats();
            string name;
            r.BeginObject();
            while (r.NextProperty(out name))
            {
                switch (name)
                {
                    case "bestScore": o.BestScore = r.ReadLong(); break;
                    case "deaths": o.Deaths = r.ReadLong(); break;
                    case "games": o.Games = r.ReadLong(); break;
                    case "kills": o.Kills = r.ReadLong(); break;
                    case "mode": o.Mode = r.ReadString(); break;
                    case "playSeconds": o.PlaySeconds = r.ReadLong(); break;
                    case "wins": o.Wins = r.ReadLong(); break;
                    default: r.Skip(); break;
                }
            }
            return o;
        }

        /// <summary>Writes it as JSON; null values are left out.</summary>
        public void Write(JsonWriter w)
        {
            w.BeginObject();
            w.Name("bestScore").Long(BestScore);
            w.Name("deaths").Long(Deaths);
            w.Name("games").Long(Games);
            w.Name("kills").Long(Kills);
            if (Mode != null) { w.Name("mode"); w.String(Mode); }
            w.Name("playSeconds").Long(PlaySeconds);
            w.Name("wins").Long(Wins);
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
