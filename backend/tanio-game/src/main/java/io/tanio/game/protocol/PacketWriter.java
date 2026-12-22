package io.tanio.game.protocol;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Writes one packet: messages of type, length and body (game-protocol.md §3). Little-endian. Made to be reused: after
 * {@link #reset()} it writes the next packet into the same array, so the game-server makes no garbage per packet.
 *
 * <p>A length, a count or the size of a list item comes before its content, but is known only after it. So {@link #begin},
 * {@link #beginList} and {@link #beginItem} keep one byte free, and the matching end method writes the number there. A number
 * of 128 or more needs more bytes; then the content moves back, which is rare.
 */
public final class PacketWriter {

    private static final int MESSAGE = 0;
    private static final int LIST = 1;
    private static final int ITEM = 2;

    private byte[] buffer;
    private int size;
    /** Open messages, lists and items: the place of the free byte, and the kind. */
    private final int[] openAt = new int[8];
    private final int[] openKind = new int[8];
    private int open;

    public PacketWriter() {
        this(512);
    }

    public PacketWriter(int capacity) {
        buffer = new byte[capacity];
    }

    public void reset() {
        size = 0;
        open = 0;
    }

    public int size() {
        return size;
    }

    /** The internal array; the packet is the first {@link #size()} bytes. Valid until the next write. */
    public byte[] array() {
        return buffer;
    }

    public byte[] toByteArray() {
        checkClosed();
        return Arrays.copyOf(buffer, size);
    }

    // ---- messages, lists and items

    public PacketWriter begin(int type) {
        u8(type);
        push(MESSAGE);
        return this;
    }

    public void end() {
        int at = pop(MESSAGE);
        fill(at, size - at - 1);
    }

    /** Removes the open message, for example a list that stayed empty. */
    public void cancel() {
        while (open > 0 && openKind[open - 1] != MESSAGE) {
            open--;
        }
        size = pop(MESSAGE) - 1;
    }

    /** A list with a count (vu) in front. */
    public void beginList() {
        push(LIST);
    }

    public void endList(int count) {
        fill(pop(LIST), count);
    }

    /** A list item with its size (vu) in front, so that fields can be added later (RosterAdd, TankEnter). */
    public void beginItem() {
        push(ITEM);
    }

    public void endItem() {
        int at = pop(ITEM);
        fill(at, size - at - 1);
    }

    // ---- values

    public PacketWriter u8(int value) {
        check(value >= 0 && value <= 0xFF, "u8", value);
        ensure(1);
        buffer[size++] = (byte) value;
        return this;
    }

    public PacketWriter i8(int value) {
        check(value >= -128 && value <= 127, "i8", value);
        ensure(1);
        buffer[size++] = (byte) value;
        return this;
    }

    public PacketWriter u16(int value) {
        check(value >= 0 && value <= 0xFFFF, "u16", value);
        return raw16(value);
    }

    public PacketWriter i16(int value) {
        check(value >= Short.MIN_VALUE && value <= Short.MAX_VALUE, "i16", value);
        return raw16(value);
    }

    public PacketWriter u32(long value) {
        check(value >= 0 && value <= 0xFFFFFFFFL, "u32", value);
        return raw32((int) value);
    }

    public PacketWriter f32(double value) {
        return raw32(Float.floatToIntBits((float) value));
    }

    /** Unsigned varint (LEB128), 0 to 2³² − 1. */
    public PacketWriter vu(long value) {
        check(value >= 0 && value <= 0xFFFFFFFFL, "vu", value);
        ensure(5);
        long rest = value;
        while (rest >= 0x80) {
            buffer[size++] = (byte) (rest & 0x7F | 0x80);
            rest >>>= 7;
        }
        buffer[size++] = (byte) rest;
        return this;
    }

    /** vu byte length, then UTF-8. Null is written as an empty string. */
    public PacketWriter str(String value) {
        byte[] bytes = value == null ? new byte[0] : value.getBytes(StandardCharsets.UTF_8);
        vu(bytes.length);
        return bytes(bytes);
    }

    public PacketWriter bytes(byte[] value) {
        ensure(value.length);
        System.arraycopy(value, 0, buffer, size, value.length);
        size += value.length;
        return this;
    }

    private PacketWriter raw16(int value) {
        ensure(2);
        buffer[size++] = (byte) value;
        buffer[size++] = (byte) (value >>> 8);
        return this;
    }

    private PacketWriter raw32(int value) {
        ensure(4);
        buffer[size++] = (byte) value;
        buffer[size++] = (byte) (value >>> 8);
        buffer[size++] = (byte) (value >>> 16);
        buffer[size++] = (byte) (value >>> 24);
        return this;
    }

    // ---- the free bytes

    private void push(int kind) {
        if (open == openAt.length) {
            throw new IllegalStateException("too many open parts");
        }
        ensure(1);
        openAt[open] = size;
        openKind[open++] = kind;
        size++;
    }

    private int pop(int kind) {
        if (open == 0 || openKind[open - 1] != kind) {
            throw new IllegalStateException("end without the matching begin");
        }
        return openAt[--open];
    }

    /** Writes the varint into the free byte at `at`; moves what follows if it needs more bytes. */
    private void fill(int at, long value) {
        int extra = varintSize(value) - 1;
        if (extra > 0) {
            ensure(extra);
            System.arraycopy(buffer, at + 1, buffer, at + 1 + extra, size - at - 1);
            size += extra;
        }
        int end = size;
        size = at;
        vu(value);
        size = end;
    }

    private static int varintSize(long value) {
        int bytes = 1;
        for (long rest = value; rest >= 0x80; rest >>>= 7) {
            bytes++;
        }
        return bytes;
    }

    private void ensure(int more) {
        if (size + more > buffer.length) {
            buffer = Arrays.copyOf(buffer, Math.max(buffer.length * 2, size + more));
        }
    }

    private void checkClosed() {
        if (open != 0) {
            throw new IllegalStateException("a message, list or item isn't ended");
        }
    }

    private static void check(boolean inRange, String type, long value) {
        if (!inRange) {
            throw new IllegalArgumentException(value + " doesn't fit into " + type);
        }
    }
}
