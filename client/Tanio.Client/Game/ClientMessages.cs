namespace Tanio.Client.Game
{
    // The messages of the client (game-protocol.md §4). Their names start with "Client" so that Input and Ping don't clash
    // with UnityEngine.Input and UnityEngine.Ping.

    /// <summary>0x01, the first message of every connection.</summary>
    public sealed class ClientHello : ClientMessage
    {
        public ushort ProtocolVersion = GameProtocol.Version;
        /// <summary>The ticket of POST /api/v1/play (at most 2,048 bytes).</summary>
        public string Ticket = "";
        /// <summary>The version of the app (at most 16 bytes).</summary>
        public string ClientVersion = "";

        public override byte Type { get { return GameMessageType.Hello; } }

        internal override void Read(PacketReader r)
        {
            ProtocolVersion = r.U16();
            Ticket = r.Str();
            ClientVersion = r.Str();
        }

        internal override void Write(PacketWriter w)
        {
            w.U16(ProtocolVersion);
            w.Str(Ticket, GameProtocol.MaxTicket, "Hello.ticket");
            w.Str(ClientVersion, GameProtocol.MaxClientVersion, "Hello.clientVersion");
        }
    }

    /// <summary>0x03, one per client step (§8).</summary>
    public sealed class ClientInput : ClientMessage
    {
        /// <summary>0 on every connection, + 1 per step, wraps.</summary>
        public ushort Seq;
        /// <summary>The low 16 bits of the newest Tick.tick received.</summary>
        public ushort LastTick;
        /// <summary>Move = (moveX, moveZ) / 127: direction × strength (<see cref="GameUnits.MoveAxis"/>).</summary>
        public sbyte MoveX;
        public sbyte MoveZ;
        /// <summary>ang16.</summary>
        public ushort Aim;
        /// <summary>Bit 0 fires (<see cref="GameProtocol.ButtonFire"/>).</summary>
        public byte Buttons;

        public override byte Type { get { return GameMessageType.Input; } }

        internal override void Read(PacketReader r)
        {
            Seq = r.U16();
            LastTick = r.U16();
            MoveX = r.I8();
            MoveZ = r.I8();
            Aim = r.U16();
            Buttons = r.U8();
        }

        internal override void Write(PacketWriter w)
        {
            w.U16(Seq);
            w.U16(LastTick);
            w.I8(MoveX);
            w.I8(MoveZ);
            w.U16(Aim);
            w.U8(Buttons);
        }
    }

    /// <summary>0x04: spend up to count skill points (1–60) on one stat (0–7).</summary>
    public sealed class ClientAddStat : ClientMessage
    {
        public byte Stat;
        public byte Count;

        public override byte Type { get { return GameMessageType.AddStat; } }

        internal override void Read(PacketReader r)
        {
            Stat = r.U8();
            Count = r.U8();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(Stat);
            w.U8(Count);
        }
    }

    /// <summary>0x05: only a class of SelfState.classChoice.</summary>
    public sealed class ClientChooseClass : ClientMessage
    {
        public byte ClassId;

        public override byte Type { get { return GameMessageType.ChooseClass; } }

        internal override void Read(PacketReader r)
        {
            ClassId = r.U8();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(ClassId);
        }
    }

    /// <summary>0x06: only when SelfState.canChooseBuff = 1.</summary>
    public sealed class ClientChooseBuff : ClientMessage
    {
        public byte BuffId;

        public override byte Type { get { return GameMessageType.ChooseBuff; } }

        internal override void Read(PacketReader r)
        {
            BuffId = r.U8();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(BuffId);
        }
    }

    /// <summary>A message without a body.</summary>
    public abstract class EmptyClientMessage : ClientMessage
    {
        internal override void Read(PacketReader r)
        {
        }

        internal override void Write(PacketWriter w)
        {
        }
    }

    /// <summary>0x07: a new life, only while dead.</summary>
    public sealed class ClientRespawn : EmptyClientMessage
    {
        public override byte Type { get { return GameMessageType.Respawn; } }
    }

    /// <summary>0x08: ends the life (LEFT); then the server closes with 1000.</summary>
    public sealed class ClientLeave : EmptyClientMessage
    {
        public override byte Type { get { return GameMessageType.Leave; } }
    }

    /// <summary>0x0A: the client found an id it doesn't know; the server sends ViewReset and the full view. At most 1 per 5 s.</summary>
    public sealed class ClientResync : EmptyClientMessage
    {
        public override byte Type { get { return GameMessageType.Resync; } }
    }

    /// <summary>0x09: any client clock in ms; at most 2 per second. The answer is Pong.</summary>
    public sealed class ClientPing : ClientMessage
    {
        public uint ClientTime;

        public override byte Type { get { return GameMessageType.Ping; } }

        internal override void Read(PacketReader r)
        {
            ClientTime = r.U32();
        }

        internal override void Write(PacketWriter w)
        {
            w.U32(ClientTime);
        }
    }

    /// <summary>0x10: one use of a piece of equipment (<see cref="GameProtocol.ItemLevelUp"/> …).</summary>
    public sealed class ClientUseItem : ClientMessage
    {
        public byte Item;

        public override byte Type { get { return GameMessageType.UseItem; } }

        internal override void Read(PacketReader r)
        {
            Item = r.U8();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(Item);
        }
    }

    /// <summary>0x11: a phrase of the lobby's catalog to the room (channel 0) or the own team (1).</summary>
    public sealed class ClientQuickChat : ClientMessage
    {
        public byte Channel;
        public ushort PhraseId;

        public override byte Type { get { return GameMessageType.QuickChat; } }

        internal override void Read(PacketReader r)
        {
            Channel = r.U8();
            PhraseId = r.U16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(Channel);
            w.U16(PhraseId);
        }
    }

    /// <summary>0x12: an emote of the catalog over the own tank.</summary>
    public sealed class ClientEmote : ClientMessage
    {
        public ushort EmoteId;

        public override byte Type { get { return GameMessageType.Emote; } }

        internal override void Read(PacketReader r)
        {
            EmoteId = r.U16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U16(EmoteId);
        }
    }

    /// <summary>0x13: a battle command to the own guild on the own team; only a leader or vice in a team mode.</summary>
    public sealed class ClientGuildCommand : ClientMessage
    {
        public byte CommandId;
        /// <summary>Bit 0: with a point (<see cref="GameProtocol.CommandWithPoint"/>).</summary>
        public byte Flags;
        /// <summary>The point, pos (0, 0 without one).</summary>
        public short X;
        public short Z;

        public override byte Type { get { return GameMessageType.GuildCommand; } }

        internal override void Read(PacketReader r)
        {
            CommandId = r.U8();
            Flags = r.U8();
            X = r.I16();
            Z = r.I16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(CommandId);
            w.U8(Flags);
            w.I16(X);
            w.I16(Z);
        }
    }
}
