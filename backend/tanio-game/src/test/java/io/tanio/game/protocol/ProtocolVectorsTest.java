package io.tanio.game.protocol;

import static io.tanio.game.protocol.ProtocolVectors.JSON;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.game.protocol.ClientMessage.Input;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

class ProtocolVectorsTest {

    @Test
    void theFileIsWhatTheCodeWrites() throws IOException {
        if (Boolean.getBoolean("tanio.vectors.write")) {
            ProtocolVectors.write();
        }
        JsonNode file = JSON.readTree(ProtocolVectors.FILE.toFile());
        JsonNode code = JSON.readTree(ProtocolVectors.text(ProtocolVectors.build()));
        assertThat(file).as("docs/backend/protocol-vectors.json is old. If the change is right, write it again (ProtocolVectors)")
                .isEqualTo(code);
    }

    @Test
    void theExampleOfTheProtocolDocument() {
        Input input = new Input(258, 1000, 127, 0, 16384, Input.FIRE);

        assertThat(ProtocolVectors.hex(ProtocolVectors.bytes(input))).isEqualTo("03 09 02 01 E8 03 7F 00 00 40 01");
    }

    @Test
    void everyMessageTypeHasASample() throws IllegalAccessException {
        Set<Integer> types = new TreeSet<>();
        for (Field field : MessageType.class.getFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType() == int.class) {
                types.add(field.getInt(null));
            }
        }
        Set<Integer> sampled = new TreeSet<>();
        ProtocolSamples.client().values().forEach(m -> sampled.add(m.type()));
        ProtocolSamples.server().values().forEach(m -> sampled.add(m.type()));

        assertThat(sampled).isEqualTo(types);
    }

    @Test
    void thePacketsReadBackMessageByMessage() {
        ProtocolVectors.PACKETS.forEach((name, names) -> {
            PacketWriter w = new PacketWriter();
            List<ServerMessage> written = new ArrayList<>();
            names.forEach(sample -> {
                ServerMessage message = ProtocolSamples.server().get(sample);
                message.write(w);
                written.add(message);
            });

            PacketReader r = new PacketReader(w.toByteArray());
            List<ServerMessage> read = new ArrayList<>();
            while (r.hasMessage()) {
                read.add(ServerMessage.read(r.nextMessage(), r));
            }
            assertThat(read).as(name).isEqualTo(written);
        });
    }

    @Test
    void theHexOfTheFileReadsBackToItsSamples() throws IOException {
        JsonNode file = JSON.readTree(ProtocolVectors.FILE.toFile());
        for (JsonNode vector : file.get("clientToServer")) {
            PacketReader r = new PacketReader(ProtocolVectors.unhex(vector.get("hex").asText()));
            ClientMessage message = ClientMessage.read(r.nextMessage(), r);
            assertThat(message).as(vector.get("name").asText()).isEqualTo(ProtocolSamples.client().get(vector.get("name").asText()));
        }
        for (JsonNode vector : file.get("serverToClient")) {
            PacketReader r = new PacketReader(ProtocolVectors.unhex(vector.get("hex").asText()));
            ServerMessage message = ServerMessage.read(r.nextMessage(), r);
            assertThat(message).as(vector.get("name").asText()).isEqualTo(ProtocolSamples.server().get(vector.get("name").asText()));
        }
    }
}
