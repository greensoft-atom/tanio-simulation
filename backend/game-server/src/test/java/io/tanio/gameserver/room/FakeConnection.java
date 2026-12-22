package io.tanio.gameserver.room;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.game.protocol.MessageType;
import io.tanio.game.protocol.PacketReader;
import io.tanio.game.protocol.ServerMessage;
import java.util.ArrayList;
import java.util.List;

/**
 * A connection that reads every packet back with the library, strictly: each message must use its whole body. A {@link ClientModel}
 * checks that the view deltas fit together.
 */
public final class FakeConnection implements Connection {

    public final List<List<ServerMessage>> packets = new ArrayList<>();
    public final ClientModel model = new ClientModel();
    public int closeStatus = -1;
    public boolean writable = true;
    private final String name;

    public FakeConnection(String name) {
        this.name = name;
    }

    @Override
    public void send(byte[] packet, int length) {
        assertThat(closeStatus).as("%s: a packet after the close", name).isEqualTo(-1);
        List<ServerMessage> messages = decode(packet, length);
        packets.add(messages);
        model.apply(messages);
    }

    public static List<ServerMessage> decode(byte[] packet, int length) {
        PacketReader reader = new PacketReader(packet, 0, length);
        List<ServerMessage> messages = new ArrayList<>();
        while (reader.hasMessage()) {
            int type = reader.nextMessage();
            ServerMessage message = ServerMessage.read(type, reader);
            assertThat(reader.remaining()).as("bytes left after %s", MessageType.name(type)).isZero();
            messages.add(message);
        }
        return messages;
    }

    @Override
    public void close(int status, String reason) {
        if (closeStatus == -1) {
            closeStatus = status;
        }
    }

    @Override
    public boolean isWritable() {
        return writable;
    }

    @Override
    public String describe() {
        return name;
    }

    public List<ServerMessage> last() {
        return packets.get(packets.size() - 1);
    }

    /** Every message of the type that arrived, in order. */
    public <T extends ServerMessage> List<T> all(Class<T> type) {
        List<T> found = new ArrayList<>();
        for (List<ServerMessage> packet : packets) {
            for (ServerMessage m : packet) {
                if (type.isInstance(m)) {
                    found.add(type.cast(m));
                }
            }
        }
        return found;
    }

    public static List<Integer> types(List<ServerMessage> packet) {
        List<Integer> types = new ArrayList<>();
        for (ServerMessage m : packet) {
            types.add(m.type());
        }
        return types;
    }
}
