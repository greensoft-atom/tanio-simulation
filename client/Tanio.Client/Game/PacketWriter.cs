using System;
using System.Text;

namespace Tanio.Client.Game
{
    /// <summary>
    /// Writes messages into one packet (game-protocol.md §3.1): type, vu length, body. Reuse one writer: <see cref="Clear"/> keeps
    /// its buffer, so sending allocates nothing.
    /// </summary>
    public sealed class PacketWriter
    {
        byte[] buffer = new byte[256];
        int length;

        /// <summary>The bytes written so far.</summary>
        public int Length { get { return length; } }

        /// <summary>The packet, without a copy. Valid until the next change of the writer.</summary>
        public ArraySegment<byte> Segment { get { return new ArraySegment<byte>(buffer, 0, length); } }

        public void Clear()
        {
            length = 0;
        }

        public byte[] ToArray()
        {
            var copy = new byte[length];
            Buffer.BlockCopy(buffer, 0, copy, 0, length);
            return copy;
        }

        /// <summary>Adds one message to the packet.</summary>
        public void Add(GameMessage message)
        {
            if (message == null) throw new ArgumentNullException("message");
            int mark = length;
            try
            {
                U8(message.Type);
                int start = length;
                message.Write(this);
                PrefixLength(start);
            }
            catch
            {
                length = mark; // a message that can't be written leaves nothing behind
                throw;
            }
        }

        /// <summary>Starts a list item that has its size in front (RosterAdd, TankEnter).</summary>
        internal int BeginItem()
        {
            return length;
        }

        internal void EndItem(int start)
        {
            PrefixLength(start);
        }

        internal void U8(byte value)
        {
            Ensure(1);
            buffer[length++] = value;
        }

        internal void I8(sbyte value)
        {
            U8(unchecked((byte)value));
        }

        // The casts drop the high bits on purpose: unchecked, also where a project checks arithmetic (-checked)

        internal void U16(ushort value)
        {
            Ensure(2);
            buffer[length] = unchecked((byte)value);
            buffer[length + 1] = unchecked((byte)(value >> 8));
            length += 2;
        }

        internal void I16(short value)
        {
            U16(unchecked((ushort)value));
        }

        internal void U32(uint value)
        {
            Ensure(4);
            buffer[length] = unchecked((byte)value);
            buffer[length + 1] = unchecked((byte)(value >> 8));
            buffer[length + 2] = unchecked((byte)(value >> 16));
            buffer[length + 3] = unchecked((byte)(value >> 24));
            length += 4;
        }

        internal void F32(float value)
        {
            U32(new FloatBits { Float = value }.Bits);
        }

        internal void Vu(uint value)
        {
            Ensure(5);
            while (value >= 0x80)
            {
                buffer[length++] = unchecked((byte)(value | 0x80));
                value >>= 7;
            }
            buffer[length++] = unchecked((byte)value);
        }

        /// <summary>The count of a list with <c>u8 n</c>.</summary>
        internal void Count8(int count, string what)
        {
            if (count > 255) throw new ArgumentException(what + ": at most 255 items, not " + count);
            U8((byte)count);
        }

        /// <summary>vu byte length, then UTF-8. Null is written as the empty string.</summary>
        internal void Str(string value)
        {
            Str(value, int.MaxValue, null);
        }

        internal void Str(string value, int maxBytes, string what)
        {
            value = value ?? "";
            int bytes = Encoding.UTF8.GetByteCount(value);
            if (bytes > maxBytes) throw new ArgumentException(what + ": at most " + maxBytes + " bytes of UTF-8, not " + bytes);
            Vu((uint)bytes);
            Ensure(bytes);
            length += Encoding.UTF8.GetBytes(value, 0, value.Length, buffer, length);
        }

        internal void Bytes(byte[] value)
        {
            Ensure(value.Length);
            Buffer.BlockCopy(value, 0, buffer, length, value.Length);
            length += value.Length;
        }

        /// <summary>Puts the vu length of the bytes from start to the end in front of them.</summary>
        void PrefixLength(int start)
        {
            uint size = (uint)(length - start);
            int prefix = 1;
            for (uint rest = size >> 7; rest != 0; rest >>= 7) prefix++;
            Ensure(prefix);
            Array.Copy(buffer, start, buffer, start + prefix, (int)size);
            int end = length + prefix;
            length = start;
            Vu(size);
            length = end;
        }

        void Ensure(int more)
        {
            if (length + more <= buffer.Length) return;
            int size = buffer.Length * 2;
            while (size < length + more) size *= 2;
            Array.Resize(ref buffer, size);
        }
    }
}
