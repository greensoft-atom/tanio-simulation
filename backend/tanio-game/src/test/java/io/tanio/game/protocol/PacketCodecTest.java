package io.tanio.game.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** PacketWriter and PacketReader: the encoding of game-protocol.md §3. */
class PacketCodecTest {

    @Test
    void varintsAtTheBordersOfTheirSize() {
        long[] values = {0, 1, 127, 128, 16_383, 16_384, 2_097_151, 2_097_152, 268_435_455, 268_435_456, 0xFFFF_FFFFL};
        int[] sizes = {1, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5};
        for (int i = 0; i < values.length; i++) {
            PacketWriter w = new PacketWriter();
            w.begin(1).vu(values[i]).end();
            PacketReader r = new PacketReader(w.toByteArray());
            r.nextMessage();

            assertThat(w.size()).as("size of %d", values[i]).isEqualTo(2 + sizes[i]);
            assertThat(r.vu()).isEqualTo(values[i]);
        }
        assertThat(ProtocolVectors.hex(written(w -> w.vu(300)))).isEqualTo("01 02 AC 02");
    }

    @Test
    void aLongBodyMovesBackForItsLength() {
        PacketWriter w = new PacketWriter(8);
        w.begin(0x40);
        for (int i = 0; i < 200; i++) {
            w.u8(i);
        }
        w.end();
        w.begin(0x43).u8(7).end();

        byte[] bytes = w.toByteArray();
        assertThat(bytes).hasSize(1 + 2 + 200 + 3);
        assertThat(bytes[1] & 0xFF).isEqualTo(0xC8);
        assertThat(bytes[2] & 0xFF).isEqualTo(0x01);

        PacketReader r = new PacketReader(bytes);
        assertThat(r.nextMessage()).isEqualTo(0x40);
        assertThat(r.remaining()).isEqualTo(200);
        for (int i = 0; i < 200; i++) {
            assertThat(r.u8()).isEqualTo(i);
        }
        assertThat(r.nextMessage()).isEqualTo(0x43);
        assertThat(r.u8()).isEqualTo(7);
    }

    @Test
    void aLongListInsideALongMessage() {
        PacketWriter w = new PacketWriter();
        w.begin(0x5A).beginList();
        for (int i = 0; i < 300; i++) {
            w.u8(i & 0xFF);
        }
        w.endList(300);
        w.end();

        PacketReader r = new PacketReader(w.toByteArray());
        r.nextMessage();
        assertThat(r.remaining()).isEqualTo(2 + 300);
        assertThat(r.count()).isEqualTo(300);
        r.skip(300);
        assertThat(r.remaining()).isZero();
    }

    @Test
    void cancelRemovesOnlyTheOpenMessage() {
        PacketWriter w = new PacketWriter();
        w.begin(0x43).u32(9).u16(1).end();
        int size = w.size();
        w.begin(0x5A).beginList();
        w.u8(3);

        w.cancel();

        assertThat(w.size()).isEqualTo(size);
        w.begin(0x44).u32(5).end();
        PacketReader r = new PacketReader(w.toByteArray());
        assertThat(r.nextMessage()).isEqualTo(0x43);
        assertThat(r.nextMessage()).isEqualTo(0x44);
        assertThat(r.u32()).isEqualTo(5);
    }

    @Test
    void theWriterIsReusedAfterReset() {
        PacketWriter w = new PacketWriter();
        w.begin(0x43).u32(1).u16(2).end();
        byte[] first = w.toByteArray();

        w.reset();
        w.begin(0x43).u32(1).u16(2).end();

        assertThat(w.toByteArray()).isEqualTo(first);
    }

    @Test
    void numbersAreLittleEndianAndKeepTheirSign() {
        PacketReader r = new PacketReader(written(w -> w.u16(0xABCD).i16(-2).u32(0xFFFF_FFFEL).i8(-128).f32(-3.25)));
        r.nextMessage();

        assertThat(r.u16()).isEqualTo(0xABCD);
        assertThat(r.i16()).isEqualTo(-2);
        assertThat(r.u32()).isEqualTo(0xFFFF_FFFEL);
        assertThat(r.i8()).isEqualTo(-128);
        assertThat(r.f32()).isEqualTo(-3.25f);
        assertThat(ProtocolVectors.hex(written(w -> w.u16(0x0102)))).isEqualTo("01 02 02 01");
    }

    @Test
    void textsAreUtf8() {
        PacketReader r = new PacketReader(written(w -> w.str("탱크Hero").str(null).str("")));
        r.nextMessage();

        assertThat(r.str(16)).isEqualTo("탱크Hero");
        assertThat(r.str(16)).isEmpty();
        assertThat(r.str(16)).isEmpty();
    }

    @Test
    void numbersThatDontFitAreRefusedByTheWriter() {
        PacketWriter w = new PacketWriter();
        w.begin(1);

        assertThatThrownBy(() -> w.u8(256)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> w.u8(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> w.i8(128)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> w.u16(65_536)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> w.i16(-32_769)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> w.u32(1L << 32)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> w.vu(-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aMessageThatIsNotEndedCantBeSent() {
        PacketWriter w = new PacketWriter();
        w.begin(1).u8(1);

        assertThatThrownBy(w::toByteArray).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> w.endList(1)).as("no list is open").isInstanceOf(IllegalStateException.class);
    }

    @Test
    void readingPastTheBodyIsAnErrorEvenWithMoreMessagesBehind() {
        PacketWriter w = new PacketWriter();
        w.begin(0x44).u16(1).end();
        w.begin(0x43).u32(9).u16(1).end();
        PacketReader r = new PacketReader(w.toByteArray());
        r.nextMessage();

        assertThatThrownBy(r::u32).isInstanceOf(ProtocolException.class);
    }

    @Test
    void brokenPacketsAreProtocolErrors() {
        // the length is longer than the packet
        assertThatThrownBy(() -> new PacketReader(bytes(0x43, 0x09, 0x01)).nextMessage()).isInstanceOf(ProtocolException.class);
        // a varint of 6 bytes
        assertThatThrownBy(() -> body(0x80, 0x80, 0x80, 0x80, 0x80, 0x01).vu()).isInstanceOf(ProtocolException.class);
        // a varint of 5 bytes above 2³² − 1
        assertThatThrownBy(() -> body(0xFF, 0xFF, 0xFF, 0xFF, 0x1F).vu()).isInstanceOf(ProtocolException.class);
        // a count larger than what is left
        assertThatThrownBy(() -> body(0x05, 0x01).count()).isInstanceOf(ProtocolException.class);
        // a list item larger than its message
        assertThatThrownBy(() -> body(0x05, 0x01).beginItem()).isInstanceOf(ProtocolException.class);
        // a text longer than allowed, and broken UTF-8
        assertThatThrownBy(() -> body(0x03, 'a', 'b', 'c').str(2)).isInstanceOf(ProtocolException.class);
        assertThatThrownBy(() -> body(0x02, 0xC3, 0x28).str(16)).isInstanceOf(ProtocolException.class);
        // a body that ends in the middle of a field
        assertThatThrownBy(() -> body(0x01).u16()).isInstanceOf(ProtocolException.class);
    }

    @Test
    void bytesOfABodyThatWereNotReadAreSkipped() {
        PacketWriter w = new PacketWriter();
        w.begin(0x44).u32(7).u32(8).end();
        w.begin(0x43).u32(9).u16(1).end();
        PacketReader r = new PacketReader(w.toByteArray());

        r.nextMessage();
        assertThat(r.u32()).isEqualTo(7);
        assertThat(r.nextMessage()).isEqualTo(0x43);
        assertThat(r.u32()).isEqualTo(9);
    }

    @Test
    void anItemSkipsTheFieldsThatWereNotRead() {
        PacketWriter w = new PacketWriter();
        w.begin(0x48).beginList();
        w.beginItem();
        w.u8(1).u8(2).u8(3);
        w.endItem();
        w.beginItem();
        w.u8(4);
        w.endItem();
        w.endList(2);
        w.end();
        PacketReader r = new PacketReader(w.toByteArray());
        r.nextMessage();

        assertThat(r.count()).isEqualTo(2);
        int outer = r.beginItem();
        assertThat(r.u8()).isEqualTo(1);
        r.endItem(outer);
        outer = r.beginItem();
        assertThat(r.u8()).isEqualTo(4);
        assertThatThrownBy(r::u8).as("the item ends here").isInstanceOf(ProtocolException.class);
        r.endItem(outer);
        assertThat(r.remaining()).isZero();
    }

    private static byte[] written(Consumer<PacketWriter> body) {
        PacketWriter w = new PacketWriter();
        w.begin(1);
        body.accept(w);
        w.end();
        return w.toByteArray();
    }

    /** A reader inside a message of type 1 with this body. */
    private static PacketReader body(int... body) {
        byte[] message = new byte[body.length + 2];
        message[0] = 1;
        message[1] = (byte) body.length;
        for (int i = 0; i < body.length; i++) {
            message[i + 2] = (byte) body[i];
        }
        PacketReader r = new PacketReader(message);
        r.nextMessage();
        return r;
    }

    private static byte[] bytes(int... values) {
        byte[] result = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = (byte) values[i];
        }
        return result;
    }
}
