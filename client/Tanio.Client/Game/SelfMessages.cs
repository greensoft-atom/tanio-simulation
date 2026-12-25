using System;
using System.Collections.Generic;

namespace Tanio.Client.Game
{
    // The messages about your own tank (game-protocol.md §5.2).

    /// <summary>0x50, every tick while alive: the state after the input ackSeq (§8), in u and u/s.</summary>
    public sealed class SelfMotion : ServerMessage
    {
        public float X;
        public float Z;
        public float Vx;
        public float Vz;
        /// <summary>Ms collected toward the next volley (or drone), rounded down.</summary>
        public ushort FireClock;

        public override byte Type { get { return GameMessageType.SelfMotion; } }

        internal override void Read(PacketReader r)
        {
            X = r.F32();
            Z = r.F32();
            Vx = r.F32();
            Vz = r.F32();
            FireClock = r.U16();
        }

        internal override void Write(PacketWriter w)
        {
            w.F32(X);
            w.F32(Z);
            w.F32(Vx);
            w.F32(Vz);
            w.U16(FireClock);
        }
    }

    /// <summary>The bits of SelfState.mask (§6.2). The fields come in bit order.</summary>
    public static class SelfStateBits
    {
        public const ushort Health = 1 << 0;
        public const ushort Exp = 1 << 1;
        public const ushort SkillPoints = 1 << 2;
        public const ushort Class = 1 << 3;
        public const ushort Buff = 1 << 4;
        public const ushort ClassChoice = 1 << 5;
        public const ushort Stats = 1 << 6;
        public const ushort Flags = 1 << 7;
        public const ushort Items = 1 << 8;
        /// <summary>Every bit of this version: the SelfState after Welcome has them (bit 8 only with equipment).</summary>
        public const ushort All = 0x01FF;
    }

    /// <summary>
    /// 0x51, on every change: only the parts in <see cref="Mask"/> (<see cref="SelfStateBits"/>) were sent. From GameConnection
    /// the other fields have the values of the SelfState before, so every field is the state of now and Mask says what changed;
    /// read with GamePacket alone they keep their defaults. The fields of later bits (9–15) of a newer server are skipped.
    /// </summary>
    public sealed class SelfState : ServerMessage
    {
        public ushort Mask;

        /// <summary>Bit 0: health rounded up, and the maximum.</summary>
        public ushort Health;
        public ushort MaxHealth;
        /// <summary>Bit 1: battle exp (whole) and level.</summary>
        public uint Exp;
        public byte Level;
        /// <summary>Bit 2: free skill points, and the points of each of the 8 stats.</summary>
        public byte Unspent;
        public byte[] Points = new byte[8];
        /// <summary>Bit 3.</summary>
        public byte ClassId;
        /// <summary>Bit 4: <see cref="GameProtocol.NoBuff"/> without a buff; whether a buff may be chosen now.</summary>
        public byte BuffId = GameProtocol.NoBuff;
        public byte CanChooseBuff;
        /// <summary>Bit 5: the classes that may be chosen now.</summary>
        public List<byte> ClassChoice = new List<byte>();
        /// <summary>Bit 6: the final values of the 8 stats, the speed limit and the scale.</summary>
        public float[] Stats = new float[8];
        public float SpeedLimit;
        public float Scale;
        /// <summary>Bit 7: <see cref="GameProtocol.SelfProtected"/>, <see cref="GameProtocol.SelfIdle"/>.</summary>
        public byte Flags;
        /// <summary>Bit 8: the equipment of the ticket, in item order.</summary>
        public List<ItemState> Items = new List<ItemState>();

        public override byte Type { get { return GameMessageType.SelfState; } }

        public bool Has(ushort bit)
        {
            return (Mask & bit) != 0;
        }

        /// <summary>Takes the parts that this message didn't send from the state before (GameConnection does it).</summary>
        internal void FillFrom(SelfState before)
        {
            if (!Has(SelfStateBits.Health))
            {
                Health = before.Health;
                MaxHealth = before.MaxHealth;
            }
            if (!Has(SelfStateBits.Exp))
            {
                Exp = before.Exp;
                Level = before.Level;
            }
            if (!Has(SelfStateBits.SkillPoints))
            {
                Unspent = before.Unspent;
                Array.Copy(before.Points, Points, Points.Length);
            }
            if (!Has(SelfStateBits.Class)) ClassId = before.ClassId;
            if (!Has(SelfStateBits.Buff))
            {
                BuffId = before.BuffId;
                CanChooseBuff = before.CanChooseBuff;
            }
            if (!Has(SelfStateBits.ClassChoice)) ClassChoice = new List<byte>(before.ClassChoice);
            if (!Has(SelfStateBits.Stats))
            {
                Array.Copy(before.Stats, Stats, Stats.Length);
                SpeedLimit = before.SpeedLimit;
                Scale = before.Scale;
            }
            if (!Has(SelfStateBits.Flags)) Flags = before.Flags;
            if (!Has(SelfStateBits.Items)) Items = new List<ItemState>(before.Items);
        }

        /// <summary>A copy that shares no array or list with this one.</summary>
        internal SelfState Copy()
        {
            var copy = new SelfState { Mask = 0 }; // no part was "sent": FillFrom takes all of them
            copy.FillFrom(this);
            copy.Mask = Mask;
            return copy;
        }

        internal override void Read(PacketReader r)
        {
            Mask = r.U16();
            if (Has(SelfStateBits.Health))
            {
                Health = r.U16();
                MaxHealth = r.U16();
            }
            if (Has(SelfStateBits.Exp))
            {
                Exp = r.Vu();
                Level = r.U8();
            }
            if (Has(SelfStateBits.SkillPoints))
            {
                Unspent = r.U8();
                for (int i = 0; i < 8; i++) Points[i] = r.U8();
            }
            if (Has(SelfStateBits.Class)) ClassId = r.U8();
            if (Has(SelfStateBits.Buff))
            {
                BuffId = r.U8();
                CanChooseBuff = r.U8();
            }
            if (Has(SelfStateBits.ClassChoice)) Lists.ReadU8s(r, r.U8(), ClassChoice);
            if (Has(SelfStateBits.Stats))
            {
                for (int i = 0; i < 8; i++) Stats[i] = r.F32();
                SpeedLimit = r.F32();
                Scale = r.F32();
            }
            if (Has(SelfStateBits.Flags)) Flags = r.U8();
            if (Has(SelfStateBits.Items))
            {
                int n = r.U8();
                Items.Clear();
            Items.Capacity = Lists.Capacity(n);
                for (int i = 0; i < n; i++)
                {
                    Items.Add(new ItemState { Item = r.U8(), Left = r.U8(), Flags = r.U8(), ReadyIn = r.U16(), ActiveFor = r.U16() });
                }
            }
        }

        internal override void Write(PacketWriter w)
        {
            if ((Mask & ~SelfStateBits.All) != 0) throw new ArgumentException("SelfState.mask has bits that this version can't write");
            w.U16(Mask);
            if (Has(SelfStateBits.Health))
            {
                w.U16(Health);
                w.U16(MaxHealth);
            }
            if (Has(SelfStateBits.Exp))
            {
                w.Vu(Exp);
                w.U8(Level);
            }
            if (Has(SelfStateBits.SkillPoints))
            {
                Need(Points, 8, "SelfState.points");
                w.U8(Unspent);
                foreach (byte p in Points) w.U8(p);
            }
            if (Has(SelfStateBits.Class)) w.U8(ClassId);
            if (Has(SelfStateBits.Buff))
            {
                w.U8(BuffId);
                w.U8(CanChooseBuff);
            }
            if (Has(SelfStateBits.ClassChoice))
            {
                w.Count8(ClassChoice.Count, "SelfState.classChoice");
                foreach (byte c in ClassChoice) w.U8(c);
            }
            if (Has(SelfStateBits.Stats))
            {
                Need(Stats, 8, "SelfState.stats");
                foreach (float s in Stats) w.F32(s);
                w.F32(SpeedLimit);
                w.F32(Scale);
            }
            if (Has(SelfStateBits.Flags)) w.U8(Flags);
            if (Has(SelfStateBits.Items))
            {
                w.Count8(Items.Count, "SelfState.items");
                foreach (ItemState item in Items)
                {
                    w.U8(item.Item);
                    w.U8(item.Left);
                    w.U8(item.Flags);
                    w.U16(item.ReadyIn);
                    w.U16(item.ActiveFor);
                }
            }
        }

        static void Need<T>(T[] values, int length, string what)
        {
            if (values == null || values.Length != length) throw new ArgumentException(what + " must have " + length + " values");
        }
    }

    /// <summary>One piece of equipment: uses left in this visit, ticks of the cooldown and of the effect.</summary>
    public struct ItemState
    {
        public byte Item;
        public byte Left;
        /// <summary>Bit 0 = blocked (<see cref="GameProtocol.ItemBlocked"/>).</summary>
        public byte Flags;
        public ushort ReadyIn;
        public ushort ActiveFor;
    }

    /// <summary>0x52: your tank is alive.</summary>
    public sealed class LifeStart : ServerMessage
    {
        public byte StartLevel;

        public override byte Type { get { return GameMessageType.LifeStart; } }

        internal override void Read(PacketReader r)
        {
            StartLevel = r.U8();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(StartLevel);
        }
    }

    /// <summary>0x53: your life ended, with the numbers of its result.</summary>
    public sealed class LifeEnd : ServerMessage
    {
        public LifeEndReason Reason;
        public KillerKind KillerKind;
        public byte KillerTankId;
        /// <summary>Battle exp at the end of the life.</summary>
        public uint Score;
        /// <summary>Exp gained in this life.</summary>
        public uint Earned;
        public ushort Kills;
        public ushort BotKills;
        public ushort Shapes;
        public ushort Gems;
        public uint ActiveSeconds;
        public byte MaxLevel;
        public byte RespawnLevel;
        /// <summary>After so many seconds Respawn starts the next life.</summary>
        public byte RespawnSeconds;

        public override byte Type { get { return GameMessageType.LifeEnd; } }

        internal override void Read(PacketReader r)
        {
            Reason = (LifeEndReason)r.U8();
            KillerKind = (KillerKind)r.U8();
            KillerTankId = r.U8();
            Score = r.Vu();
            Earned = r.Vu();
            Kills = r.U16();
            BotKills = r.U16();
            Shapes = r.U16();
            Gems = r.U16();
            ActiveSeconds = r.U32();
            MaxLevel = r.U8();
            RespawnLevel = r.U8();
            RespawnSeconds = r.U8();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8((byte)Reason);
            w.U8((byte)KillerKind);
            w.U8(KillerTankId);
            w.Vu(Score);
            w.Vu(Earned);
            w.U16(Kills);
            w.U16(BotKills);
            w.U16(Shapes);
            w.U16(Gems);
            w.U32(ActiveSeconds);
            w.U8(MaxLevel);
            w.U8(RespawnLevel);
            w.U8(RespawnSeconds);
        }
    }

    /// <summary>0x54: your tank fired in the step of input seq; bullet ids firstBulletId + barrel.</summary>
    public sealed class SelfVolley : ServerMessage
    {
        public ushort Seq;
        public ushort FirstBulletId;
        /// <summary>The origin, pos.</summary>
        public short X;
        public short Z;
        /// <summary>ang16.</summary>
        public ushort Aim;
        /// <summary>speed16.</summary>
        public ushort Speed;

        public override byte Type { get { return GameMessageType.SelfVolley; } }

        internal override void Read(PacketReader r)
        {
            Seq = r.U16();
            FirstBulletId = r.U16();
            X = r.I16();
            Z = r.I16();
            Aim = r.U16();
            Speed = r.U16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U16(Seq);
            w.U16(FirstBulletId);
            w.I16(X);
            w.I16(Z);
            w.U16(Aim);
            w.U16(Speed);
        }
    }
}
