using System;
using System.Runtime.InteropServices;
using System.Text;

namespace Tanio.Client.Game
{
    /// <summary>
    /// A packet or a message that breaks the rules of game-protocol.md §3.1: a body shorter than its fields, a broken varint, a
    /// count larger than the message. The connection ends with the reason ProtocolError.
    /// </summary>
    public sealed class GameProtocolException : Exception
    {
        public GameProtocolException(string message) : base(message)
        {
        }
    }

    /// <summary>The bits of a float, for f32 without an allocation (BitConverter.SingleToInt32Bits isn't in .NET Standard 2.0).</summary>
    [StructLayout(LayoutKind.Explicit)]
    internal struct FloatBits
    {
        [FieldOffset(0)] public float Float;
        [FieldOffset(0)] public uint Bits;
    }

    /// <summary>
    /// Reads the types of game-protocol.md §3.2 from one packet, little-endian. A read past the end of the current body (or list
    /// item) throws <see cref="GameProtocolException"/>, as the Java PacketReader of the server does.
    /// </summary>
    internal sealed class PacketReader
    {
        readonly byte[] data;
        readonly int end;
        int position;
        int limit;

        internal PacketReader(byte[] data, int offset, int count)
        {
            if (data == null) throw new ArgumentNullException("data");
            if (offset < 0 || count < 0 || offset > data.Length || count > data.Length - offset) throw new ArgumentOutOfRangeException("count");
            this.data = data;
            position = offset;
            end = offset + count;
            limit = end;
        }

        /// <summary>Whether the packet has another message.</summary>
        internal bool HasMessage { get { return position < end; } }

        /// <summary>Bytes left in the current body or item.</summary>
        internal int Remaining { get { return limit - position; } }

        /// <summary>Reads the type and the length of the next message and limits the reads to its body; returns its end.</summary>
        internal int BeginMessage(out byte type)
        {
            limit = end;
            type = U8();
            int length = Count("the length of a message");
            int bodyEnd = position + length;
            limit = bodyEnd;
            return bodyEnd;
        }

        /// <summary>Goes to the next message: the rest of a longer body is ignored (§3.1).</summary>
        internal void EndMessage(int bodyEnd)
        {
            position = bodyEnd;
            limit = end;
        }

        /// <summary>Starts a list item with its size in front (RosterAdd, TankEnter); returns the value for EndItem.</summary>
        internal int BeginItem()
        {
            int size = Count("a list item");
            int outer = limit;
            limit = position + size;
            return outer;
        }

        /// <summary>Skips the fields of the item that this version doesn't know.</summary>
        internal void EndItem(int outer)
        {
            position = limit;
            limit = outer;
        }

        internal void Skip(int bytes)
        {
            Need(bytes);
            position += bytes;
        }

        internal byte U8()
        {
            Need(1);
            return data[position++];
        }

        internal sbyte I8()
        {
            return unchecked((sbyte)U8());
        }

        internal ushort U16()
        {
            Need(2);
            int value = data[position] | data[position + 1] << 8;
            position += 2;
            return unchecked((ushort)value);
        }

        internal short I16()
        {
            return unchecked((short)U16());
        }

        internal uint U32()
        {
            Need(4);
            uint value = unchecked((uint)(data[position] | data[position + 1] << 8 | data[position + 2] << 16 | data[position + 3] << 24));
            position += 4;
            return value;
        }

        internal float F32()
        {
            var bits = new FloatBits { Bits = U32() };
            return bits.Float;
        }

        /// <summary>An unsigned LEB128 varint: at most 5 bytes and at most 2^32 − 1.</summary>
        internal uint Vu()
        {
            ulong value = 0;
            for (int i = 0; i < 5; i++)
            {
                if (position >= limit) throw new GameProtocolException("a broken varint");
                byte b = data[position++];
                value |= (ulong)(b & 0x7F) << (7 * i);
                if ((b & 0x80) == 0)
                {
                    if (value > uint.MaxValue) throw new GameProtocolException("a varint above 2^32 - 1");
                    return (uint)value;
                }
            }
            throw new GameProtocolException("a varint longer than 5 bytes");
        }

        /// <summary>A vu count of a list: never more than the bytes left, because every item has at least one byte.</summary>
        internal int Count()
        {
            return Count("a list");
        }

        int Count(string what)
        {
            uint value = Vu();
            if (value > (uint)Remaining) throw new GameProtocolException(what + " of " + value + " is larger than the message");
            return (int)value;
        }

        /// <summary>vu byte length, then UTF-8. Broken UTF-8 becomes U+FFFD: a strange nickname mustn't end the game.</summary>
        internal string Str()
        {
            int length = Count("a string");
            string value = length == 0 ? "" : Encoding.UTF8.GetString(data, position, length);
            position += length;
            return value;
        }

        internal byte[] Bytes(int count)
        {
            Need(count);
            var value = new byte[count];
            Buffer.BlockCopy(data, position, value, 0, count);
            position += count;
            return value;
        }

        void Need(int bytes)
        {
            if (bytes < 0 || bytes > limit - position) throw new GameProtocolException("a message is shorter than its fields");
        }
    }
}
