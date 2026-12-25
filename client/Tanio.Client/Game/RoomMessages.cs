using System;
using System.Collections.Generic;

namespace Tanio.Client.Game
{
    // The connection and room messages of the server (game-protocol.md §5.1).

    /// <summary>0x40, the first message after Hello. The same packet has the full state (§7); it can come again (D128).</summary>
    public sealed class Welcome : ServerMessage
    {
        public ushort ProtocolVersion;
        public byte TickRate;
        public uint Tick;
        public GameMode Mode;
        /// <summary>The map goes from −mapHalfSize to +mapHalfSize (u) on both axes.</summary>
        public ushort MapHalfSize;
        public string RoomId = "";
        public byte YourTankId;
        public byte GraceSeconds;
        /// <summary>The game data of the server: if it differs from the app's, the app needs an update (§3.6).</summary>
        public uint GameDataVersion;
        /// <summary>Bit n = class n is unlocked on the account.</summary>
        public uint UnlockedClasses;
        public Team Team;
        /// <summary>The bases of a team mode; none without teams.</summary>
        public List<TeamBase> Bases = new List<TeamBase>();

        public override byte Type { get { return GameMessageType.Welcome; } }

        internal override void Read(PacketReader r)
        {
            ProtocolVersion = r.U16();
            TickRate = r.U8();
            Tick = r.U32();
            Mode = (GameMode)r.U8();
            MapHalfSize = r.U16();
            RoomId = r.Str();
            YourTankId = r.U8();
            GraceSeconds = r.U8();
            GameDataVersion = r.U32();
            UnlockedClasses = r.U32();
            Team = (Team)r.U8();
            int n = r.U8();
            Bases.Clear();
            Bases.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++)
            {
                Bases.Add(new TeamBase { Team = (Team)r.U8(), MinX = r.I16(), MinZ = r.I16(), MaxX = r.I16(), MaxZ = r.I16() });
            }
        }

        internal override void Write(PacketWriter w)
        {
            w.U16(ProtocolVersion);
            w.U8(TickRate);
            w.U32(Tick);
            w.U8((byte)Mode);
            w.U16(MapHalfSize);
            w.Str(RoomId);
            w.U8(YourTankId);
            w.U8(GraceSeconds);
            w.U32(GameDataVersion);
            w.U32(UnlockedClasses);
            w.U8((byte)Team);
            w.Count8(Bases.Count, "Welcome.bases");
            foreach (TeamBase b in Bases)
            {
                w.U8((byte)b.Team);
                w.I16(b.MinX);
                w.I16(b.MinZ);
                w.I16(b.MaxX);
                w.I16(b.MaxZ);
            }
        }
    }

    /// <summary>The base of a team: a rectangle in pos units (in Tag only where the team spawns).</summary>
    public struct TeamBase
    {
        public Team Team;
        public short MinX;
        public short MinZ;
        public short MaxX;
        public short MaxZ;
    }

    /// <summary>0x47, Maze only: the walls, right after Welcome. They never change in a room.</summary>
    public sealed class Walls : ServerMessage
    {
        /// <summary>The size of a cell in u.</summary>
        public byte CellSize;
        public byte Cols;
        public byte Rows;
        /// <summary>⌈cols × rows / 8⌉ bytes: bit i % 8 of byte i / 8 is cell i = row × cols + col.</summary>
        public byte[] Bits = new byte[0];

        public override byte Type { get { return GameMessageType.Walls; } }

        /// <summary>Whether a cell is a wall. Rows go from the top of the map (+z) down, columns from the left (−x).</summary>
        public bool IsWall(int col, int row)
        {
            if (col < 0 || col >= Cols || row < 0 || row >= Rows) return false;
            int i = row * Cols + col;
            return (Bits[i >> 3] & (1 << (i & 7))) != 0;
        }

        internal override void Read(PacketReader r)
        {
            CellSize = r.U8();
            Cols = r.U8();
            Rows = r.U8();
            Bits = r.Bytes(ByteCount(Cols, Rows));
        }

        internal override void Write(PacketWriter w)
        {
            int bytes = ByteCount(Cols, Rows);
            if (Bits == null || Bits.Length != bytes) throw new ArgumentException("Walls.bits must have " + bytes + " bytes");
            w.U8(CellSize);
            w.U8(Cols);
            w.U8(Rows);
            w.Bytes(Bits);
        }

        static int ByteCount(int cols, int rows)
        {
            return (cols * rows + 7) / 8;
        }
    }

    /// <summary>0x41: the server doesn't take the connection; then it closes with 4000 + code.</summary>
    public sealed class Refused : ServerMessage
    {
        public RefusedCode Code;
        public string Text = "";

        public override byte Type { get { return GameMessageType.Refused; } }

        internal override void Read(PacketReader r)
        {
            Code = (RefusedCode)r.U8();
            Text = r.Str();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8((byte)Code);
            w.Str(Text);
        }
    }

    /// <summary>0x42: the server ends the connection; then it closes with 4100 + reason.</summary>
    public sealed class Kick : ServerMessage
    {
        public KickReason Reason;
        public string Text = "";

        public override byte Type { get { return GameMessageType.Kick; } }

        internal override void Read(PacketReader r)
        {
            Reason = (KickReason)r.U8();
            Text = r.Str();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8((byte)Reason);
            w.Str(Text);
        }
    }

    /// <summary>0x43, the first message of every tick packet.</summary>
    public sealed class Tick : ServerMessage
    {
        /// <summary>The tick (the field "tick" of the protocol).</summary>
        public uint Number;
        /// <summary>The last Input of this connection used for your tank; <see cref="GameProtocol.NoInputYet"/> before the first.</summary>
        public ushort AckSeq;

        public override byte Type { get { return GameMessageType.Tick; } }

        internal override void Read(PacketReader r)
        {
            Number = r.U32();
            AckSeq = r.U16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U32(Number);
            w.U16(AckSeq);
        }
    }

    /// <summary>0x44, the answer to Ping.</summary>
    public sealed class Pong : ServerMessage
    {
        public uint ClientTime;

        public override byte Type { get { return GameMessageType.Pong; } }

        internal override void Read(PacketReader r)
        {
            ClientTime = r.U32();
        }

        internal override void Write(PacketWriter w)
        {
            w.U32(ClientTime);
        }
    }

    /// <summary>0x45: kind 1 = the server stops in so many seconds. The client shows its own text.</summary>
    public sealed class Notice : ServerMessage
    {
        public byte Kind;
        public ushort Seconds;

        public override byte Type { get { return GameMessageType.Notice; } }

        internal override void Read(PacketReader r)
        {
            Kind = r.U8();
            Seconds = r.U16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(Kind);
            w.U16(Seconds);
        }
    }

    /// <summary>0x46: forget the roster and the whole view; the roster and the full view follow in the same packet.</summary>
    public sealed class ViewReset : ServerMessage
    {
        public override byte Type { get { return GameMessageType.ViewReset; } }

        internal override void Read(PacketReader r)
        {
        }

        internal override void Write(PacketWriter w)
        {
        }
    }

    /// <summary>0x48: tanks that joined the room (everyone gets the roster, also of tanks out of view).</summary>
    public sealed class RosterAdd : ServerMessage
    {
        public List<RosterEntry> Tanks = new List<RosterEntry>();

        public override byte Type { get { return GameMessageType.RosterAdd; } }

        internal override void Read(PacketReader r)
        {
            int n = r.Count();
            Tanks.Clear();
            Tanks.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++)
            {
                int outer = r.BeginItem();
                var entry = new RosterEntry
                {
                    TankId = r.U8(),
                    AccountId = r.U32(),
                    Nickname = r.Str(),
                    Tag = r.U16(),
                    Flags = r.U8(),
                    Team = (Team)r.U8(),
                    Stars = r.U8(),
                    Avatar = r.Str(),
                    CannonShape = r.Str(),
                    Skin = r.Str(),
                    GuildTag = "",
                };
                if (r.Remaining > 0) entry.GuildTag = r.Str(); // from step 3e of the server
                Tanks.Add(entry);
                r.EndItem(outer);
            }
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Tanks.Count);
            foreach (RosterEntry t in Tanks)
            {
                int item = w.BeginItem();
                w.U8(t.TankId);
                w.U32(t.AccountId);
                w.Str(t.Nickname);
                w.U16(t.Tag);
                w.U8(t.Flags);
                w.U8((byte)t.Team);
                w.U8(t.Stars);
                w.Str(t.Avatar);
                w.Str(t.CannonShape);
                w.Str(t.Skin);
                w.Str(t.GuildTag);
                w.EndItem(item);
            }
        }
    }

    /// <summary>One tank of the roster. The looks are item codes; empty = the standard look.</summary>
    public struct RosterEntry
    {
        public byte TankId;
        /// <summary>0 = a bot.</summary>
        public uint AccountId;
        public string Nickname;
        public ushort Tag;
        /// <summary>Bit 0 bot, bit 1 dominator (<see cref="GameProtocol.RosterBot"/>).</summary>
        public byte Flags;
        public Team Team;
        public byte Stars;
        public string Avatar;
        public string CannonShape;
        public string Skin;
        /// <summary>Shown as [TAG]; empty without a guild and for bots.</summary>
        public string GuildTag;
    }

    /// <summary>0x49: tanks that left the room. Always last in the packet.</summary>
    public sealed class RosterRemove : ServerMessage
    {
        public List<byte> TankIds = new List<byte>();

        public override byte Type { get { return GameMessageType.RosterRemove; } }

        internal override void Read(PacketReader r)
        {
            Lists.ReadU8s(r, r.Count(), TankIds);
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)TankIds.Count);
            foreach (byte id in TankIds) w.U8(id);
        }
    }

    /// <summary>0x4A, once per second: the top 10 (bots too), your rank (0 = dead) and score.</summary>
    public sealed class Leaderboard : ServerMessage
    {
        public List<LeaderboardRow> Rows = new List<LeaderboardRow>();
        public byte MyRank;
        public uint MyScore;

        public override byte Type { get { return GameMessageType.Leaderboard; } }

        internal override void Read(PacketReader r)
        {
            int n = r.U8();
            Rows.Clear();
            Rows.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++) Rows.Add(new LeaderboardRow { TankId = r.U8(), Score = r.Vu() });
            MyRank = r.U8();
            MyScore = r.Vu();
        }

        internal override void Write(PacketWriter w)
        {
            w.Count8(Rows.Count, "Leaderboard.rows");
            foreach (LeaderboardRow row in Rows)
            {
                w.U8(row.TankId);
                w.Vu(row.Score);
            }
            w.U8(MyRank);
            w.Vu(MyScore);
        }
    }

    public struct LeaderboardRow
    {
        public byte TankId;
        public uint Score;
    }

    /// <summary>0x4B, the kill feed. killerTankId is 0 without a killer (a shape, a base).</summary>
    public sealed class TankDeath : ServerMessage
    {
        public byte VictimId;
        public KillerKind KillerKind;
        public byte KillerTankId;

        public override byte Type { get { return GameMessageType.TankDeath; } }

        internal override void Read(PacketReader r)
        {
            VictimId = r.U8();
            KillerKind = (KillerKind)r.U8();
            KillerTankId = r.U8();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(VictimId);
            w.U8((byte)KillerKind);
            w.U8(KillerTankId);
        }
    }

    /// <summary>0x73, match rooms only: the phase, the clock, the teams and the dominators.</summary>
    public sealed class ModeState : ServerMessage
    {
        public ModePhase Phase;
        public ushort SecondsLeft;
        public byte MinHumans;
        /// <summary>The team of the last match; None = a draw or no match yet.</summary>
        public Team LastWinner;
        public List<TeamState> Teams = new List<TeamState>();
        public List<DominatorState> Dominators = new List<DominatorState>();
        /// <summary>The score that wins; 0 without one.</summary>
        public ushort Goal;

        public override byte Type { get { return GameMessageType.ModeState; } }

        internal override void Read(PacketReader r)
        {
            Phase = (ModePhase)r.U8();
            SecondsLeft = r.U16();
            MinHumans = r.U8();
            LastWinner = (Team)r.U8();
            int n = r.U8();
            Teams.Clear();
            Teams.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++) Teams.Add(new TeamState { Team = (Team)r.U8(), Humans = r.U8(), Score = r.U16() });
            int m = r.U8();
            Dominators.Clear();
            Dominators.Capacity = Lists.Capacity(m);
            for (int i = 0; i < m; i++) Dominators.Add(new DominatorState { TankId = r.U8(), Team = (Team)r.U8() });
            Goal = r.U16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8((byte)Phase);
            w.U16(SecondsLeft);
            w.U8(MinHumans);
            w.U8((byte)LastWinner);
            w.Count8(Teams.Count, "ModeState.teams");
            foreach (TeamState t in Teams)
            {
                w.U8((byte)t.Team);
                w.U8(t.Humans);
                w.U16(t.Score);
            }
            w.Count8(Dominators.Count, "ModeState.dominators");
            foreach (DominatorState d in Dominators)
            {
                w.U8(d.TankId);
                w.U8((byte)d.Team);
            }
            w.U16(Goal);
        }
    }

    public struct TeamState
    {
        public Team Team;
        /// <summary>Connected players.</summary>
        public byte Humans;
        public ushort Score;
    }

    /// <summary>A dominator and who holds it (None = neutral).</summary>
    public struct DominatorState
    {
        public byte TankId;
        public Team Team;
    }

    /// <summary>0x74, a QuickChat: hide it if the player blocked the speaker.</summary>
    public sealed class Chat : ServerMessage
    {
        public byte TankId;
        public byte Channel;
        public ushort PhraseId;

        public override byte Type { get { return GameMessageType.Chat; } }

        internal override void Read(PacketReader r)
        {
            TankId = r.U8();
            Channel = r.U8();
            PhraseId = r.U16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(TankId);
            w.U8(Channel);
            w.U16(PhraseId);
        }
    }

    /// <summary>0x75, an Emote over a tank.</summary>
    public sealed class TankEmote : ServerMessage
    {
        public byte TankId;
        public ushort EmoteId;

        public override byte Type { get { return GameMessageType.TankEmote; } }

        internal override void Read(PacketReader r)
        {
            TankId = r.U8();
            EmoteId = r.U16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(TankId);
            w.U16(EmoteId);
        }
    }

    /// <summary>0x76, a GuildCommand of the own guild's leader or vice; with a point (flags bit 0) also a mark on the map.</summary>
    public sealed class GuildOrder : ServerMessage
    {
        public byte TankId;
        public byte CommandId;
        public byte Flags;
        public short X;
        public short Z;

        public override byte Type { get { return GameMessageType.GuildOrder; } }

        internal override void Read(PacketReader r)
        {
            TankId = r.U8();
            CommandId = r.U8();
            Flags = r.U8();
            X = r.I16();
            Z = r.I16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(TankId);
            w.U8(CommandId);
            w.U8(Flags);
            w.I16(X);
            w.I16(Z);
        }
    }

    /// <summary>0x77, Tag: tanks that are on another team now, your own too.</summary>
    public sealed class TeamChange : ServerMessage
    {
        public List<TeamOfTank> Tanks = new List<TeamOfTank>();

        public override byte Type { get { return GameMessageType.TeamChange; } }

        internal override void Read(PacketReader r)
        {
            int n = r.Count();
            Tanks.Clear();
            Tanks.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++) Tanks.Add(new TeamOfTank { TankId = r.U8(), Team = (Team)r.U8() });
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Tanks.Count);
            foreach (TeamOfTank t in Tanks)
            {
                w.U8(t.TankId);
                w.U8((byte)t.Team);
            }
        }
    }

    public struct TeamOfTank
    {
        public byte TankId;
        public Team Team;
    }

    /// <summary>Lists of plain ids, and the room a list gets.</summary>
    internal static class Lists
    {
        /// <summary>
        /// The first capacity of a list of n items: at most 256, as n comes from the server (a broken packet of 60 KB mustn't
        /// make the client take megabytes before it fails). A longer list grows as it is read.
        /// </summary>
        internal static int Capacity(int n)
        {
            return n < 256 ? n : 256;
        }

        internal static void ReadU8s(PacketReader r, int n, List<byte> into)
        {
            into.Clear();
            into.Capacity = Capacity(n);
            for (int i = 0; i < n; i++) into.Add(r.U8());
        }

        internal static void ReadU16s(PacketReader r, int n, List<ushort> into)
        {
            into.Clear();
            into.Capacity = Capacity(n);
            for (int i = 0; i < n; i++) into.Add(r.U16());
        }
    }
}
