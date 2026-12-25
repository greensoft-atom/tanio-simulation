using System;
using System.Collections.Generic;

namespace Tanio.Client.Game
{
    /// <summary>
    /// One message of game-protocol.md §4 and §5. The fields are public and in the units of the wire (pos in 1/64 u, angles in
    /// steps of a turn, health as frac8): <see cref="GameUnits"/> turns them into game units. A message read from a packet is new
    /// each time, so the game may keep it.
    /// </summary>
    public abstract class GameMessage
    {
        /// <summary>The type byte (<see cref="GameMessageType"/>).</summary>
        public abstract byte Type { get; }

        internal abstract void Read(PacketReader r);

        internal abstract void Write(PacketWriter w);

        public override string ToString()
        {
            return GetType().Name;
        }
    }

    /// <summary>A message from the client to the game-server (§4).</summary>
    public abstract class ClientMessage : GameMessage
    {
    }

    /// <summary>A message from the game-server to the client (§5).</summary>
    public abstract class ServerMessage : GameMessage
    {
    }

    /// <summary>The numbers of game-protocol.md that the client needs.</summary>
    public static class GameProtocol
    {
        /// <summary>The protocol version of this library (Hello.protocolVersion).</summary>
        public const ushort Version = 1;

        /// <summary>Ticks per second of the server, and inputs per second of the client.</summary>
        public const int TickRate = 20;

        /// <summary>The first packet of the client (Hello) and the later ones may have at most so many bytes (§10).</summary>
        public const int MaxFirstPacket = 4096;
        public const int MaxPacket = 1024;

        public const int MaxTicket = 2048;
        public const int MaxClientVersion = 16;

        /// <summary>Tick.ackSeq before the first Input of the connection was used.</summary>
        public const ushort NoInputYet = 0xFFFF;

        /// <summary>SelfState.buffId without a buff.</summary>
        public const byte NoBuff = 255;

        /// <summary>The WebSocket close status after Leave; Refused closes with 4000 + code, Kick with 4100 + reason.</summary>
        public const int CloseLeave = 1000;
        public const int CloseRefusedBase = 4000;
        public const int CloseKickBase = 4100;

        /// <summary>Input.buttons: bit 0 fires.</summary>
        public const byte ButtonFire = 1;

        /// <summary>QuickChat.channel and Chat.channel.</summary>
        public const byte ChannelRoom = 0;
        public const byte ChannelTeam = 1;

        /// <summary>GuildCommand.flags and GuildOrder.flags: the command has a point.</summary>
        public const byte CommandWithPoint = 1;

        /// <summary>Equipment (§3.5): the item codes LEVEL_UP, MINE, CAMO_NET, SCOPE of the shop.</summary>
        public const byte ItemLevelUp = 1;
        public const byte ItemMine = 2;
        public const byte ItemCamouflage = 3;
        public const byte ItemScope = 4;

        /// <summary>RosterEntry.flags.</summary>
        public const byte RosterBot = 1;
        public const byte RosterDominator = 2;

        /// <summary>TankEntry.flags and TankChange.flags.</summary>
        public const byte TankProtected = 1;
        public const byte TankFiring = 2;
        public const byte TankCamouflaged = 4;

        /// <summary>SelfState.flags.</summary>
        public const byte SelfProtected = 1;
        public const byte SelfIdle = 2;

        /// <summary>ItemState.flags: the item can't be used now for another reason than its cooldown.</summary>
        public const byte ItemBlocked = 1;

        /// <summary>Notice.kind: the server stops in Notice.seconds.</summary>
        public const byte NoticeServerStop = 1;
    }

    /// <summary>The type bytes of game-protocol.md §4 and §5.</summary>
    public static class GameMessageType
    {
        public const byte Hello = 0x01;
        public const byte Input = 0x03;
        public const byte AddStat = 0x04;
        public const byte ChooseClass = 0x05;
        public const byte ChooseBuff = 0x06;
        public const byte Respawn = 0x07;
        public const byte Leave = 0x08;
        public const byte Ping = 0x09;
        public const byte Resync = 0x0A;
        public const byte UseItem = 0x10;
        public const byte QuickChat = 0x11;
        public const byte Emote = 0x12;
        public const byte GuildCommand = 0x13;

        public const byte Welcome = 0x40;
        public const byte Refused = 0x41;
        public const byte Kick = 0x42;
        public const byte Tick = 0x43;
        public const byte Pong = 0x44;
        public const byte Notice = 0x45;
        public const byte ViewReset = 0x46;
        public const byte Walls = 0x47;
        public const byte RosterAdd = 0x48;
        public const byte RosterRemove = 0x49;
        public const byte Leaderboard = 0x4A;
        public const byte TankDeath = 0x4B;
        public const byte SelfMotion = 0x50;
        public const byte SelfState = 0x51;
        public const byte LifeStart = 0x52;
        public const byte LifeEnd = 0x53;
        public const byte SelfVolley = 0x54;
        public const byte TankEnter = 0x58;
        public const byte TankUpdate = 0x59;
        public const byte TankLeave = 0x5A;
        public const byte Drones = 0x5B;
        public const byte Volley = 0x60;
        public const byte BulletEnd = 0x61;
        public const byte ShapeEnter = 0x68;
        public const byte ShapeHealth = 0x69;
        public const byte ShapeLeave = 0x6A;
        public const byte GemEnter = 0x6B;
        public const byte GemLeave = 0x6C;
        public const byte MineEnter = 0x70;
        public const byte MineLeave = 0x71;
        public const byte MineBlast = 0x72;
        public const byte ModeState = 0x73;
        public const byte Chat = 0x74;
        public const byte TankEmote = 0x75;
        public const byte GuildOrder = 0x76;
        public const byte TeamChange = 0x77;
    }

    /// <summary>Refused.code (§10): the server closes with 4000 + code.</summary>
    public enum RefusedCode : byte
    {
        Version = 1, TicketInvalid = 2, TicketExpired = 3, TicketUsed = 4, WrongNode = 5, RoomClosed = 6, ServerStopping = 7
    }

    /// <summary>Kick.reason (§10): the server closes with 4100 + reason.</summary>
    public enum KickReason : byte
    {
        Duplicate = 1, Idle = 2, ProtocolError = 3, Slow = 4, RoomClosed = 5, ServerStop = 6, Admin = 7, Banned = 8
    }

    /// <summary>LifeEnd.reason (§10).</summary>
    public enum LifeEndReason : byte
    {
        Killed = 1, Left = 2, Disconnected = 3, Kicked = 4, Drain = 5, RoomError = 6, MatchEnd = 7, MatchStart = 8
    }

    /// <summary>TankDeath.killerKind and LifeEnd.killerKind.</summary>
    public enum KillerKind : byte
    {
        None = 0, Tank = 1, Shape = 2, Base = 3, Mine = 4
    }

    /// <summary>Welcome.mode (§3.5).</summary>
    public enum GameMode : byte
    {
        Ffa = 1, Teams2 = 2, Teams4 = 3, Tag = 4, Maze = 5, Domination = 6, GuildWar = 7, GuildClash = 8
    }

    /// <summary>ModeState.phase.</summary>
    public enum ModePhase : byte
    {
        Waiting = 0, Running = 1, Intermission = 2, Warmup = 3, Overtime = 4
    }

    /// <summary>A team (§3.5): None in modes without teams.</summary>
    public enum Team : byte
    {
        None = 0, Blue = 1, Red = 2, Green = 3, Purple = 4
    }

    /// <summary>Reads and writes whole packets (§3.1).</summary>
    public static class GamePacket
    {
        static readonly Func<byte, ServerMessage> NewServer = NewServerMessage;
        static readonly Func<byte, ClientMessage> NewClient = NewClientMessage;

        /// <summary>
        /// Reads a packet of the server into its messages, in order, and adds them to <paramref name="into"/>. Unknown types are
        /// skipped. A broken packet throws <see cref="GameProtocolException"/> and adds nothing.
        /// </summary>
        public static void ReadFromServer(byte[] data, int offset, int count, List<ServerMessage> into)
        {
            Read(data, offset, count, into, NewServer);
        }

        /// <summary>Reads a packet of the client, for tests and tools.</summary>
        public static void ReadFromClient(byte[] data, int offset, int count, List<ClientMessage> into)
        {
            Read(data, offset, count, into, NewClient);
        }

        static void Read<T>(byte[] data, int offset, int count, List<T> into, Func<byte, T> create) where T : GameMessage
        {
            if (into == null) throw new ArgumentNullException("into");
            var r = new PacketReader(data, offset, count);
            int before = into.Count;
            byte type = 0;
            try
            {
                while (r.HasMessage)
                {
                    int bodyEnd = r.BeginMessage(out type);
                    T message = create(type);
                    if (message != null)
                    {
                        message.Read(r);
                        into.Add(message);
                    }
                    r.EndMessage(bodyEnd);
                }
            }
            catch (GameProtocolException e)
            {
                into.RemoveRange(before, into.Count - before);
                throw new GameProtocolException("message 0x" + type.ToString("X2") + ": " + e.Message);
            }
        }

        /// <summary>A new, empty server message of this type, or null for a type this version doesn't know.</summary>
        public static ServerMessage NewServerMessage(byte type)
        {
            switch (type)
            {
                case GameMessageType.Welcome: return new Welcome();
                case GameMessageType.Refused: return new Refused();
                case GameMessageType.Kick: return new Kick();
                case GameMessageType.Tick: return new Tick();
                case GameMessageType.Pong: return new Pong();
                case GameMessageType.Notice: return new Notice();
                case GameMessageType.ViewReset: return new ViewReset();
                case GameMessageType.Walls: return new Walls();
                case GameMessageType.RosterAdd: return new RosterAdd();
                case GameMessageType.RosterRemove: return new RosterRemove();
                case GameMessageType.Leaderboard: return new Leaderboard();
                case GameMessageType.TankDeath: return new TankDeath();
                case GameMessageType.SelfMotion: return new SelfMotion();
                case GameMessageType.SelfState: return new SelfState();
                case GameMessageType.LifeStart: return new LifeStart();
                case GameMessageType.LifeEnd: return new LifeEnd();
                case GameMessageType.SelfVolley: return new SelfVolley();
                case GameMessageType.TankEnter: return new TankEnter();
                case GameMessageType.TankUpdate: return new TankUpdate();
                case GameMessageType.TankLeave: return new TankLeave();
                case GameMessageType.Drones: return new Drones();
                case GameMessageType.Volley: return new Volley();
                case GameMessageType.BulletEnd: return new BulletEnd();
                case GameMessageType.ShapeEnter: return new ShapeEnter();
                case GameMessageType.ShapeHealth: return new ShapeHealth();
                case GameMessageType.ShapeLeave: return new ShapeLeave();
                case GameMessageType.GemEnter: return new GemEnter();
                case GameMessageType.GemLeave: return new GemLeave();
                case GameMessageType.MineEnter: return new MineEnter();
                case GameMessageType.MineLeave: return new MineLeave();
                case GameMessageType.MineBlast: return new MineBlast();
                case GameMessageType.ModeState: return new ModeState();
                case GameMessageType.Chat: return new Chat();
                case GameMessageType.TankEmote: return new TankEmote();
                case GameMessageType.GuildOrder: return new GuildOrder();
                case GameMessageType.TeamChange: return new TeamChange();
                default: return null;
            }
        }

        /// <summary>A new, empty client message of this type, or null.</summary>
        public static ClientMessage NewClientMessage(byte type)
        {
            switch (type)
            {
                case GameMessageType.Hello: return new ClientHello();
                case GameMessageType.Input: return new ClientInput();
                case GameMessageType.AddStat: return new ClientAddStat();
                case GameMessageType.ChooseClass: return new ClientChooseClass();
                case GameMessageType.ChooseBuff: return new ClientChooseBuff();
                case GameMessageType.Respawn: return new ClientRespawn();
                case GameMessageType.Leave: return new ClientLeave();
                case GameMessageType.Ping: return new ClientPing();
                case GameMessageType.Resync: return new ClientResync();
                case GameMessageType.UseItem: return new ClientUseItem();
                case GameMessageType.QuickChat: return new ClientQuickChat();
                case GameMessageType.Emote: return new ClientEmote();
                case GameMessageType.GuildCommand: return new ClientGuildCommand();
                default: return null;
            }
        }
    }
}
