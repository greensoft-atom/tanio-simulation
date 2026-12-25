using System;
using System.Collections.Generic;

namespace Tanio.Client.Game
{
    // What you see (game-protocol.md §5.3). Your own tank is never in TankEnter, TankUpdate or TankLeave.

    /// <summary>0x58: tanks that came into your view or spawned there.</summary>
    public sealed class TankEnter : ServerMessage
    {
        public List<TankEntry> Tanks = new List<TankEntry>();

        public override byte Type { get { return GameMessageType.TankEnter; } }

        internal override void Read(PacketReader r)
        {
            int n = r.Count();
            Tanks.Clear();
            Tanks.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++)
            {
                int outer = r.BeginItem();
                Tanks.Add(new TankEntry
                {
                    Id = r.U8(),
                    X = r.I16(),
                    Z = r.I16(),
                    Aim = r.U8(),
                    ClassId = r.U8(),
                    Level = r.U8(),
                    Health = r.U8(),
                    Flags = r.U8(),
                });
                r.EndItem(outer);
            }
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Tanks.Count);
            foreach (TankEntry t in Tanks)
            {
                int item = w.BeginItem();
                w.U8(t.Id);
                w.I16(t.X);
                w.I16(t.Z);
                w.U8(t.Aim);
                w.U8(t.ClassId);
                w.U8(t.Level);
                w.U8(t.Health);
                w.U8(t.Flags);
                w.EndItem(item);
            }
        }
    }

    public struct TankEntry
    {
        public byte Id;
        /// <summary>pos.</summary>
        public short X;
        public short Z;
        /// <summary>ang8, the turret (only for drawing).</summary>
        public byte Aim;
        public byte ClassId;
        public byte Level;
        /// <summary>frac8.</summary>
        public byte Health;
        /// <summary>GameProtocol.TankProtected, TankFiring, TankCamouflaged.</summary>
        public byte Flags;
    }

    /// <summary>The bits of TankChange.mask (§6.1). The fields come in bit order.</summary>
    public static class TankChangeBits
    {
        /// <summary>i8 dx, dz against the last position sent for this tank.</summary>
        public const byte SmallMove = 1 << 0;
        /// <summary>pos, absolute.</summary>
        public const byte Move = 1 << 1;
        public const byte Aim = 1 << 2;
        public const byte Health = 1 << 3;
        public const byte Level = 1 << 4;
        public const byte Class = 1 << 5;
        public const byte Flags = 1 << 6;
        /// <summary>vu size, then fields of later versions: skipped.</summary>
        public const byte Extension = 1 << 7;
    }

    /// <summary>0x59, every tick: only the tanks that changed, only the fields in their masks.</summary>
    public sealed class TankUpdate : ServerMessage
    {
        public List<TankChange> Tanks = new List<TankChange>();

        public override byte Type { get { return GameMessageType.TankUpdate; } }

        internal override void Read(PacketReader r)
        {
            int n = r.Count();
            Tanks.Clear();
            Tanks.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++)
            {
                var t = new TankChange { Id = r.U8(), Mask = r.U8() };
                if (t.Has(TankChangeBits.SmallMove))
                {
                    t.Dx = r.I8();
                    t.Dz = r.I8();
                }
                if (t.Has(TankChangeBits.Move))
                {
                    t.X = r.I16();
                    t.Z = r.I16();
                }
                if (t.Has(TankChangeBits.Aim)) t.Aim = r.U8();
                if (t.Has(TankChangeBits.Health)) t.Health = r.U8();
                if (t.Has(TankChangeBits.Level)) t.Level = r.U8();
                if (t.Has(TankChangeBits.Class)) t.ClassId = r.U8();
                if (t.Has(TankChangeBits.Flags)) t.Flags = r.U8();
                if (t.Has(TankChangeBits.Extension)) r.Skip(r.Count());
                Tanks.Add(t);
            }
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Tanks.Count);
            foreach (TankChange t in Tanks)
            {
                if (t.Has(TankChangeBits.SmallMove) && t.Has(TankChangeBits.Move))
                {
                    throw new ArgumentException("TankChange: SmallMove and Move are never set together (§6.1)");
                }
                w.U8(t.Id);
                w.U8(t.Mask);
                if (t.Has(TankChangeBits.SmallMove))
                {
                    w.I8(t.Dx);
                    w.I8(t.Dz);
                }
                if (t.Has(TankChangeBits.Move))
                {
                    w.I16(t.X);
                    w.I16(t.Z);
                }
                if (t.Has(TankChangeBits.Aim)) w.U8(t.Aim);
                if (t.Has(TankChangeBits.Health)) w.U8(t.Health);
                if (t.Has(TankChangeBits.Level)) w.U8(t.Level);
                if (t.Has(TankChangeBits.Class)) w.U8(t.ClassId);
                if (t.Has(TankChangeBits.Flags)) w.U8(t.Flags);
                if (t.Has(TankChangeBits.Extension)) w.Vu(0);
            }
        }
    }

    /// <summary>
    /// One tank of a TankUpdate: only the fields in <see cref="Mask"/> (<see cref="TankChangeBits"/>) were sent. From
    /// GameConnection a small move comes as Move with the absolute X and Z (Dx and Dz keep the step).
    /// </summary>
    public struct TankChange
    {
        public byte Id;
        public byte Mask;
        /// <summary>SmallMove: the move against the last position sent, in 1/64 u.</summary>
        public sbyte Dx;
        public sbyte Dz;
        /// <summary>Move: the absolute position, pos.</summary>
        public short X;
        public short Z;
        public byte Aim;
        public byte Health;
        public byte Level;
        public byte ClassId;
        public byte Flags;

        public bool Has(byte bit)
        {
            return (Mask & bit) != 0;
        }
    }

    /// <summary>0x5A: tanks out of view, dead, or gone from the room.</summary>
    public sealed class TankLeave : ServerMessage
    {
        public List<byte> Ids = new List<byte>();

        public override byte Type { get { return GameMessageType.TankLeave; } }

        internal override void Read(PacketReader r)
        {
            Lists.ReadU8s(r, r.Count(), Ids);
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Ids.Count);
            foreach (byte id in Ids) w.U8(id);
        }
    }

    /// <summary>
    /// 0x5B, drone tanks (your own too): on enter with the places of the living drones, in bit order; on a change of alive or
    /// speed without places.
    /// </summary>
    public sealed class Drones : ServerMessage
    {
        public byte TankId;
        /// <summary>Bit i = place i on the ring.</summary>
        public ushort Alive;
        /// <summary>speed16.</summary>
        public ushort Speed;
        public List<DronePlace> Places = new List<DronePlace>();

        public override byte Type { get { return GameMessageType.Drones; } }

        internal override void Read(PacketReader r)
        {
            TankId = r.U8();
            Alive = r.U16();
            Speed = r.U16();
            int n = r.U8();
            Places.Clear();
            Places.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++) Places.Add(new DronePlace { Dx = r.I8(), Dz = r.I8() });
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(TankId);
            w.U16(Alive);
            w.U16(Speed);
            w.Count8(Places.Count, "Drones.places");
            foreach (DronePlace p in Places)
            {
                w.I8(p.Dx);
                w.I8(p.Dz);
            }
        }
    }

    /// <summary>A drone relative to its tank, in 1/4 u (<see cref="GameUnits.DroneOffsetToUnits"/>).</summary>
    public struct DronePlace
    {
        public sbyte Dx;
        public sbyte Dz;
    }

    /// <summary>0x60: a tank fired, one bullet per barrel, ids firstBulletId + barrel. It starts at the tick of the packet.</summary>
    public sealed class Volley : ServerMessage
    {
        public byte TankId;
        public byte ClassId;
        public byte Level;
        public ushort FirstBulletId;
        /// <summary>The origin, pos.</summary>
        public short X;
        public short Z;
        /// <summary>ang16.</summary>
        public ushort Aim;
        /// <summary>speed16.</summary>
        public ushort Speed;

        public override byte Type { get { return GameMessageType.Volley; } }

        internal override void Read(PacketReader r)
        {
            TankId = r.U8();
            ClassId = r.U8();
            Level = r.U8();
            FirstBulletId = r.U16();
            X = r.I16();
            Z = r.I16();
            Aim = r.U16();
            Speed = r.U16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(TankId);
            w.U8(ClassId);
            w.U8(Level);
            w.U16(FirstBulletId);
            w.I16(X);
            w.I16(Z);
            w.U16(Aim);
            w.U16(Speed);
        }
    }

    /// <summary>0x61: bullets that ended by a hit (or at a base border). Unknown ids are ignored.</summary>
    public sealed class BulletEnd : ServerMessage
    {
        public List<ushort> BulletIds = new List<ushort>();

        public override byte Type { get { return GameMessageType.BulletEnd; } }

        internal override void Read(PacketReader r)
        {
            Lists.ReadU16s(r, r.Count(), BulletIds);
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)BulletIds.Count);
            foreach (ushort id in BulletIds) w.U16(id);
        }
    }

    /// <summary>0x68: shapes that came into view or appeared.</summary>
    public sealed class ShapeEnter : ServerMessage
    {
        public List<ShapeEntry> Shapes = new List<ShapeEntry>();

        public override byte Type { get { return GameMessageType.ShapeEnter; } }

        internal override void Read(PacketReader r)
        {
            int n = r.Count();
            Shapes.Clear();
            Shapes.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++)
            {
                Shapes.Add(new ShapeEntry { Id = r.U16(), ShapeType = r.U8(), X = r.I16(), Z = r.I16(), Health = r.U8() });
            }
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Shapes.Count);
            foreach (ShapeEntry s in Shapes)
            {
                w.U16(s.Id);
                w.U8(s.ShapeType);
                w.I16(s.X);
                w.I16(s.Z);
                w.U8(s.Health);
            }
        }
    }

    public struct ShapeEntry
    {
        public ushort Id;
        /// <summary>The field "type": 0 cube, 1 pyramid, 2 icosphere.</summary>
        public byte ShapeType;
        public short X;
        public short Z;
        /// <summary>frac8.</summary>
        public byte Health;
    }

    /// <summary>0x69: shapes in view that were hit.</summary>
    public sealed class ShapeHealth : ServerMessage
    {
        public List<ShapeHealthEntry> Shapes = new List<ShapeHealthEntry>();

        public override byte Type { get { return GameMessageType.ShapeHealth; } }

        internal override void Read(PacketReader r)
        {
            int n = r.Count();
            Shapes.Clear();
            Shapes.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++) Shapes.Add(new ShapeHealthEntry { Id = r.U16(), Health = r.U8() });
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Shapes.Count);
            foreach (ShapeHealthEntry s in Shapes)
            {
                w.U16(s.Id);
                w.U8(s.Health);
            }
        }
    }

    public struct ShapeHealthEntry
    {
        public ushort Id;
        public byte Health;
    }

    /// <summary>0x6A: shapes out of view (destroyedBy 0) or destroyed by that tank.</summary>
    public sealed class ShapeLeave : ServerMessage
    {
        public List<ShapeGone> Shapes = new List<ShapeGone>();

        public override byte Type { get { return GameMessageType.ShapeLeave; } }

        internal override void Read(PacketReader r)
        {
            int n = r.Count();
            Shapes.Clear();
            Shapes.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++) Shapes.Add(new ShapeGone { Id = r.U16(), DestroyedBy = r.U8() });
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Shapes.Count);
            foreach (ShapeGone s in Shapes)
            {
                w.U16(s.Id);
                w.U8(s.DestroyedBy);
            }
        }
    }

    public struct ShapeGone
    {
        public ushort Id;
        public byte DestroyedBy;
    }

    /// <summary>0x6B: gems that came into view or appeared.</summary>
    public sealed class GemEnter : ServerMessage
    {
        public List<GemEntry> Gems = new List<GemEntry>();

        public override byte Type { get { return GameMessageType.GemEnter; } }

        internal override void Read(PacketReader r)
        {
            int n = r.Count();
            Gems.Clear();
            Gems.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++) Gems.Add(new GemEntry { Id = r.U8(), X = r.I16(), Z = r.I16() });
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Gems.Count);
            foreach (GemEntry g in Gems)
            {
                w.U8(g.Id);
                w.I16(g.X);
                w.I16(g.Z);
            }
        }
    }

    public struct GemEntry
    {
        public byte Id;
        public short X;
        public short Z;
    }

    /// <summary>0x6C: gems out of view (takenBy 0) or taken by that tank.</summary>
    public sealed class GemLeave : ServerMessage
    {
        public List<GemGone> Gems = new List<GemGone>();

        public override byte Type { get { return GameMessageType.GemLeave; } }

        internal override void Read(PacketReader r)
        {
            int n = r.Count();
            Gems.Clear();
            Gems.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++) Gems.Add(new GemGone { Id = r.U8(), TakenBy = r.U8() });
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Gems.Count);
            foreach (GemGone g in Gems)
            {
                w.U8(g.Id);
                w.U8(g.TakenBy);
            }
        }
    }

    public struct GemGone
    {
        public byte Id;
        public byte TakenBy;
    }

    /// <summary>0x70: mines in view: your own, a teammate's, or an enemy's within the range of your Detection Scope.</summary>
    public sealed class MineEnter : ServerMessage
    {
        public List<MineEntry> Mines = new List<MineEntry>();

        public override byte Type { get { return GameMessageType.MineEnter; } }

        internal override void Read(PacketReader r)
        {
            int n = r.Count();
            Mines.Clear();
            Mines.Capacity = Lists.Capacity(n);
            for (int i = 0; i < n; i++)
            {
                Mines.Add(new MineEntry { Id = r.U16(), OwnerTankId = r.U8(), X = r.I16(), Z = r.I16(), ArmIn = r.U8() });
            }
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Mines.Count);
            foreach (MineEntry m in Mines)
            {
                w.U16(m.Id);
                w.U8(m.OwnerTankId);
                w.I16(m.X);
                w.I16(m.Z);
                w.U8(m.ArmIn);
            }
        }
    }

    public struct MineEntry
    {
        public ushort Id;
        public byte OwnerTankId;
        public short X;
        public short Z;
        /// <summary>Ticks until armed, 0 = armed.</summary>
        public byte ArmIn;
    }

    /// <summary>0x71: mines out of view, run out, exploded, or no longer seen.</summary>
    public sealed class MineLeave : ServerMessage
    {
        public List<ushort> Ids = new List<ushort>();

        public override byte Type { get { return GameMessageType.MineLeave; } }

        internal override void Read(PacketReader r)
        {
            Lists.ReadU16s(r, r.Count(), Ids);
        }

        internal override void Write(PacketWriter w)
        {
            w.Vu((uint)Ids.Count);
            foreach (ushort id in Ids) w.U16(id);
        }
    }

    /// <summary>0x72: a mine exploded there, also one you never saw. The damage comes in TankUpdate and SelfState.</summary>
    public sealed class MineBlast : ServerMessage
    {
        public byte OwnerTankId;
        public short X;
        public short Z;

        public override byte Type { get { return GameMessageType.MineBlast; } }

        internal override void Read(PacketReader r)
        {
            OwnerTankId = r.U8();
            X = r.I16();
            Z = r.I16();
        }

        internal override void Write(PacketWriter w)
        {
            w.U8(OwnerTankId);
            w.I16(X);
            w.I16(Z);
        }
    }
}
