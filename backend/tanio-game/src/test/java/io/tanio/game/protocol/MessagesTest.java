package io.tanio.game.protocol;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

import io.tanio.game.protocol.RoomMessages.RosterAdd;
import io.tanio.game.protocol.RoomMessages.RosterEntry;
import io.tanio.game.protocol.RoomMessages.Tick;
import io.tanio.game.protocol.RoomMessages.Welcome;
import io.tanio.game.protocol.SelfMessages.SelfMotion;
import io.tanio.game.protocol.ViewMessages.TankChange;
import io.tanio.game.protocol.ViewMessages.TankEnter;
import io.tanio.game.protocol.ViewMessages.TankEntry;
import io.tanio.game.protocol.ViewMessages.TankLeave;
import io.tanio.game.protocol.ViewMessages.TankUpdate;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

class MessagesTest {

    @TestFactory
    Stream<DynamicTest> everyClientMessageIsReadAsWritten() {
        return ProtocolSamples.client().entrySet().stream().map(sample -> dynamicTest(sample.getKey(), () -> {
            PacketReader r = new PacketReader(ProtocolVectors.bytes(sample.getValue()));
            int type = r.nextMessage();

            assertThat(type).isEqualTo(sample.getValue().type());
            assertThat(MessageType.isFromClient(type)).isTrue();
            assertThat(ClientMessage.read(type, r)).isEqualTo(sample.getValue());
            assertThat(r.remaining()).as("the whole body is read").isZero();
            assertThat(r.hasMessage()).isFalse();
        }));
    }

    @TestFactory
    Stream<DynamicTest> everyServerMessageIsReadAsWritten() {
        return ProtocolSamples.server().entrySet().stream().map(sample -> dynamicTest(sample.getKey(), () -> {
            PacketReader r = new PacketReader(ProtocolVectors.bytes(sample.getValue()));
            int type = r.nextMessage();

            assertThat(type).isEqualTo(sample.getValue().type());
            assertThat(MessageType.isFromClient(type)).isFalse();
            assertThat(ServerMessage.read(type, r)).isEqualTo(sample.getValue());
            assertThat(r.remaining()).as("the whole body is read").isZero();
            assertThat(r.hasMessage()).isFalse();
        }));
    }

    @Test
    void theStaticWritersWriteTheSameBytesAsTheMessages() {
        Map<String, ServerMessage> samples = ProtocolSamples.server();

        assertSameBytes(samples.get("Tick"), w -> Tick.write(w, 1_000_001, 258));
        assertSameBytes(samples.get("Pong"), w -> RoomMessages.Pong.write(w, 123456789L));
        assertSameBytes(samples.get("TankDeath"), w -> RoomMessages.TankDeath.write(w, 9, Codes.KILLER_TANK, 7));
        assertSameBytes(samples.get("SelfMotion"), w -> SelfMotion.write(w, 12.5, -3.25, 4, 0.5, 120));
        assertSameBytes(samples.get("SelfVolley"), w -> SelfMessages.SelfVolley.write(w, 258, 500, Values.pos(12.5),
                Values.pos(-3.25), 16384, Values.speed16(23)));
        assertSameBytes(samples.get("Drones change"), w -> ViewMessages.Drones.writeChange(w, 12, 0b100, Values.speed16(10)));
        assertSameBytes(samples.get("Volley"), w -> ViewMessages.Volley.write(w, 9, 9, 15, 501, Values.pos(20.5), Values.pos(-7),
                49152, Values.speed16(22.5)));
        assertSameBytes(samples.get("TankUpdate"), w -> {
            TankUpdate.begin(w);
            TankUpdate.item(w, 9, TankUpdate.SMALL_MOVE | TankUpdate.AIM | TankUpdate.LEVEL, 12, -5, 0, 0, 66, 0, 16, 0, 0);
            TankUpdate.item(w, 12, TankUpdate.MOVE | TankUpdate.HEALTH | TankUpdate.FLAGS, 0, 0, Values.pos(-150),
                    Values.pos(190.25), 0, 128, 0, 0, 0);
            TankUpdate.end(w, 2);
        });
    }

    @Test
    void aListMessageWithoutItemsIsNotWritten() {
        PacketWriter w = new PacketWriter();
        Tick.write(w, 1, 2);
        int size = w.size();

        new TankLeave(emptyList()).write(w);
        TankEnter.begin(w);
        TankEnter.end(w, 0);

        assertThat(w.size()).isEqualTo(size);
        assertThat(w.toByteArray()).hasSize(size);
    }

    @Test
    void aTankUpdateHasEitherASmallOrALargeMoveAndNoExtension() {
        PacketWriter w = new PacketWriter();
        TankUpdate.begin(w);

        assertThatThrownBy(() -> TankUpdate.item(w, 1, TankUpdate.SMALL_MOVE | TankUpdate.MOVE, 1, 1, 1, 1, 0, 0, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TankUpdate.item(w, 1, TankUpdate.EXTENSION, 0, 0, 0, 0, 0, 0, 0, 0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void fieldsOfANewerVersionAreSkipped() {
        // Welcome with 3 more bytes at the end of the body, a roster item with 2 more bytes, a TankUpdate with an extension
        PacketWriter w = new PacketWriter();
        Welcome welcome = (Welcome) ProtocolSamples.server().get("Welcome");
        w.begin(MessageType.WELCOME).u16(welcome.getProtocolVersion()).u8(welcome.getTickRate()).u32(welcome.getTick())
                .u8(welcome.getMode()).u16(welcome.getMapHalfSize()).str(welcome.getRoomId()).u8(welcome.getYourTankId())
                .u8(welcome.getGraceSeconds()).u32(welcome.getGameDataVersion()).u32(welcome.getUnlockedClasses())
                .u8(welcome.getTeam()).u8(0).u8(1).u8(2).u8(3).end();
        w.begin(MessageType.ROSTER_ADD).beginList();
        w.beginItem();
        w.u8(9).u32(0).str("SwiftFox").u16(3310).u8(RosterEntry.FLAG_BOT).u8(0).u8(0).str("").str("").str("").str("").u8(0xAA).u8(0xBB);
        w.endItem();
        w.beginItem(); // from a game-server older than step 3e: no guild tag
        w.u8(10).u32(42).str("Hero").u16(1234).u8(0).u8(0).u8(1).str("").str("").str("SKIN_Tiger");
        w.endItem();
        w.endList(2);
        w.end();
        w.begin(MessageType.TANK_UPDATE).beginList();
        w.u8(9).u8(TankUpdate.AIM | TankUpdate.EXTENSION).u8(66).vu(2).u8(0xAA).u8(0xBB);
        w.u8(12).u8(TankUpdate.HEALTH).u8(128);
        w.endList(2);
        w.end();

        PacketReader r = new PacketReader(w.toByteArray());

        assertThat(ServerMessage.read(r.nextMessage(), r)).isEqualTo(welcome);
        assertThat(ServerMessage.read(r.nextMessage(), r)).isEqualTo(new RosterAdd(
                asList(new RosterEntry(9, 0, "SwiftFox", 3310, RosterEntry.FLAG_BOT, 0, 0, "", "", "", ""),
                        new RosterEntry(10, 42, "Hero", 1234, 0, 0, 1, "", "", "SKIN_Tiger", ""))));
        assertThat(ServerMessage.read(r.nextMessage(), r)).isEqualTo(new TankUpdate(asList(
                new TankChange(9, null, null, null, null, 66, null, null, null, null),
                new TankChange(12, null, null, null, null, null, 128, null, null, null))));
        assertThat(r.hasMessage()).isFalse();
    }

    @Test
    void unknownTypesAreSkipped() {
        PacketWriter w = new PacketWriter();
        w.begin(0x7E).u32(12345).str("from a newer server").end();
        Tick.write(w, 5, 6);
        w.begin(0x1F).u8(1).end();

        PacketReader r = new PacketReader(w.toByteArray());

        assertThat(ServerMessage.read(r.nextMessage(), r)).isEqualTo(new ServerMessage.Unknown(0x7E));
        assertThat(ServerMessage.read(r.nextMessage(), r)).isEqualTo(new Tick(5, 6));
        assertThat(ClientMessage.read(r.nextMessage(), r)).isNull();
        assertThat(r.hasMessage()).isFalse();
    }

    @Test
    void aTankEntryReadsBackFromTheStaticWriter() {
        PacketWriter w = new PacketWriter();
        TankEnter.begin(w);
        TankEnter.item(w, 9, Values.pos(20), Values.pos(-10), 64, 9, 15, 255, ViewMessages.TANK_FLAG_PROTECTED);
        TankEnter.end(w, 1);

        PacketReader r = new PacketReader(w.toByteArray());

        assertThat(ServerMessage.read(r.nextMessage(), r)).isEqualTo(new TankEnter(Arrays.asList(
                new TankEntry(9, Values.pos(20), Values.pos(-10), 64, 9, 15, 255, ViewMessages.TANK_FLAG_PROTECTED))));
    }

    @Test
    void namesForTheLog() {
        assertThat(MessageType.name(MessageType.TANK_UPDATE)).isEqualTo("TANK_UPDATE");
        assertThat(MessageType.name(0x7E)).isEqualTo("0x7E");
    }

    private static void assertSameBytes(ServerMessage message, Consumer<PacketWriter> staticWriter) {
        PacketWriter w = new PacketWriter();
        staticWriter.accept(w);

        assertThat(w.toByteArray()).as(message.getClass().getSimpleName()).isEqualTo(ProtocolVectors.bytes(message));
    }
}
