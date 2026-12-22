package io.tanio.game.protocol;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/**
 * Reads one packet, message by message (game-protocol.md §3.1):
 *
 * <pre>
 * while (reader.hasMessage()) {
 *     int type = reader.nextMessage();   // the reader now stays inside this message's body
 *     ... read the fields of the type, or nothing for an unknown type
 * }
 * </pre>
 *
 * Reading past the end of a body is a {@link ProtocolException}. Bytes of a body that weren't read (fields of a newer
 * version) are skipped by the next {@link #nextMessage()}.
 */
public final class PacketReader {

    private final byte[] data;
    private final int end;
    private int position;
    /** End of the current message body, or of the current list item. */
    private int limit;
    private int bodyEnd;

    public PacketReader(byte[] data) {
        this(data, 0, data.length);
    }

    public PacketReader(byte[] data, int offset, int length) {
        this.data = data;
        this.position = offset;
        this.end = offset + length;
        this.limit = position;
        this.bodyEnd = position;
    }

    public boolean hasMessage() {
        return bodyEnd < end;
    }

    /** Skips what is left of the last body and starts the next message. @return its type */
    public int nextMessage() {
        position = bodyEnd;
        limit = end;
        int type = u8();
        long length = vu();
        if (length > end - position) {
            throw new ProtocolException("message " + type + " is longer than the packet");
        }
        bodyEnd = position + (int) length;
        limit = bodyEnd;
        return type;
    }

    /** Bytes left in the current body or item. */
    public int remaining() {
        return limit - position;
    }

    /** Starts a list item with its size in front (RosterAdd, TankEnter). @return the value for {@link #endItem(int)} */
    public int beginItem() {
        long size = vu();
        if (size > remaining()) {
            throw new ProtocolException("a list item is longer than its message");
        }
        int outer = limit;
        limit = position + (int) size;
        return outer;
    }

    /** Skips the rest of the item (fields of a newer version). */
    public void endItem(int outer) {
        position = limit;
        limit = outer;
    }

    /** Skips bytes of the current body, for example a TankUpdate extension of a newer version. */
    public void skip(int bytes) {
        need(bytes);
        position += bytes;
    }

    public int u8() {
        need(1);
        return data[position++] & 0xFF;
    }

    public int i8() {
        need(1);
        return data[position++];
    }

    public int u16() {
        need(2);
        int value = data[position] & 0xFF | (data[position + 1] & 0xFF) << 8;
        position += 2;
        return value;
    }

    public int i16() {
        return (short) u16();
    }

    public long u32() {
        return raw32() & 0xFFFFFFFFL;
    }

    public float f32() {
        return Float.intBitsToFloat(raw32());
    }

    /** Unsigned varint (LEB128) of at most 5 bytes and at most 2³² − 1. */
    public long vu() {
        long value = 0;
        for (int i = 0; i < 5; i++) {
            int b = u8();
            value |= (long) (b & 0x7F) << (7 * i);
            if ((b & 0x80) == 0) {
                if (value > 0xFFFFFFFFL) {
                    throw new ProtocolException("varint too large");
                }
                return value;
            }
        }
        throw new ProtocolException("varint longer than 5 bytes");
    }

    /** A count or size that must fit into what is left. */
    public int count() {
        long value = vu();
        if (value > remaining()) {
            throw new ProtocolException("count " + value + " is larger than the message");
        }
        return (int) value;
    }

    /** A UTF-8 string of at most maxBytes. Broken UTF-8 is a protocol error. */
    public String str(int maxBytes) {
        long length = vu();
        if (length > maxBytes) {
            throw new ProtocolException("string longer than " + maxBytes + " bytes");
        }
        need((int) length);
        try {
            String value = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data, position, (int) length))
                    .toString();
            position += (int) length;
            return value;
        } catch (CharacterCodingException e) {
            throw new ProtocolException("string isn't UTF-8");
        }
    }

    public byte[] bytes(int length) {
        need(length);
        byte[] value = new byte[length];
        System.arraycopy(data, position, value, 0, length);
        position += length;
        return value;
    }

    private int raw32() {
        need(4);
        int value = data[position] & 0xFF | (data[position + 1] & 0xFF) << 8 | (data[position + 2] & 0xFF) << 16
                | (data[position + 3] & 0xFF) << 24;
        position += 4;
        return value;
    }

    private void need(int bytes) {
        if (bytes < 0 || position + bytes > limit) {
            throw new ProtocolException("message too short");
        }
    }
}
