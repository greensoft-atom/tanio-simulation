package io.tanio.game.protocol;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The test vectors of game-protocol.md §12: every sample of {@link ProtocolSamples} as fields and as bytes, and two whole
 * packets. The client's encoder and decoder must give the same bytes.
 *
 * <p>The file is written on purpose only, because it's a contract with the client: run {@link #main} in the IDE, or
 * {@code mvn test -pl tanio-game -Dtest=ProtocolVectorsTest -Dtanio.vectors.write=true}. {@link ProtocolVectorsTest} fails while
 * the file differs from what the code writes.
 */
public final class ProtocolVectors {

    /** From the folder of the project tanio-game, as Maven and Eclipse run the tests. */
    static final Path FILE = Paths.get("../../docs/backend/protocol-vectors.json");

    static final ObjectMapper JSON = new ObjectMapper().disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);

    private static final String ABOUT = "Test vectors of game-protocol.md §12, written by ProtocolVectors in tanio-game. "
            + "hex = whole messages: type, length (vu), body. fields = the values on the wire: positions in 1/64 u, angles in "
            + "steps of a turn, health as frac8, speeds in 1/256 u/s. A field that is left out is not sent (masks, §6).";

    /** The Welcome packet and one busy tick packet, in the order of game-protocol.md §7. */
    static final Map<String, List<String>> PACKETS = new LinkedHashMap<>();

    static {
        PACKETS.put("Welcome packet", Arrays.asList("Welcome", "ViewReset", "RosterAdd", "TankEnter", "Drones", "ShapeEnter",
                "GemEnter", "SelfState", "SelfMotion", "LifeStart"));
        PACKETS.put("Tick packet", Arrays.asList("Tick", "Pong", "ShapeLeave", "TankUpdate", "ShapeHealth", "Drones change",
                "Volley", "BulletEnd", "TankDeath", "SelfMotion", "SelfState health only", "Leaderboard", "RosterRemove"));
    }

    private ProtocolVectors() {
    }

    public static void main(String[] args) throws IOException {
        write();
        System.out.println("written: " + FILE.toAbsolutePath().normalize());
    }

    static void write() throws IOException {
        Files.write(FILE, text(build()).getBytes(StandardCharsets.UTF_8));
    }

    static ObjectNode build() {
        ObjectNode root = JSON.createObjectNode();
        root.put("about", ABOUT);
        root.put("protocolVersion", Protocol.VERSION);

        ArrayNode client = root.putArray("clientToServer");
        ProtocolSamples.client().forEach((name, message) -> client.add(vector(name, message.type(), message, bytes(message))));
        ArrayNode server = root.putArray("serverToClient");
        ProtocolSamples.server().forEach((name, message) -> server.add(vector(name, message.type(), message, bytes(message))));

        ArrayNode packets = root.putArray("packets");
        Map<String, ServerMessage> samples = ProtocolSamples.server();
        PACKETS.forEach((name, messages) -> {
            PacketWriter w = new PacketWriter();
            messages.forEach(sample -> samples.get(sample).write(w));
            ObjectNode packet = packets.addObject();
            packet.put("name", name);
            messages.forEach(packet.putArray("messages")::add);
            packet.put("hex", hex(w.toByteArray()));
        });
        return root;
    }

    static byte[] bytes(ClientMessage message) {
        PacketWriter w = new PacketWriter();
        message.write(w);
        return w.toByteArray();
    }

    static byte[] bytes(ServerMessage message) {
        PacketWriter w = new PacketWriter();
        message.write(w);
        return w.toByteArray();
    }

    private static ObjectNode vector(String name, int type, Object message, byte[] bytes) {
        ObjectNode vector = JSON.createObjectNode();
        vector.put("name", name);
        vector.put("type", String.format("0x%02X", type));
        vector.set("fields", JSON.valueToTree(message));
        vector.put("hex", hex(bytes));
        return vector;
    }

    static String hex(byte[] bytes) {
        StringBuilder text = new StringBuilder();
        for (byte b : bytes) {
            if (text.length() > 0) {
                text.append(' ');
            }
            text.append(String.format("%02X", b & 0xFF));
        }
        return text.toString();
    }

    static byte[] unhex(String hex) {
        String[] parts = hex.isEmpty() ? new String[0] : hex.split(" ");
        byte[] bytes = new byte[parts.length];
        for (int i = 0; i < parts.length; i++) {
            bytes[i] = (byte) Integer.parseInt(parts[i], 16);
        }
        return bytes;
    }

    /** Pretty at the top, one line per vector, so that a change shows as a changed line. */
    static String text(ObjectNode root) throws IOException {
        StringBuilder text = new StringBuilder("{\n");
        Iterator<Map.Entry<String, JsonNode>> fields = root.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            text.append("  ").append(JSON.writeValueAsString(field.getKey())).append(": ");
            if (field.getValue().isArray()) {
                text.append("[\n");
                for (int i = 0; i < field.getValue().size(); i++) {
                    text.append("    ").append(JSON.writeValueAsString(field.getValue().get(i)));
                    text.append(i + 1 < field.getValue().size() ? ",\n" : "\n");
                }
                text.append("  ]");
            } else {
                text.append(JSON.writeValueAsString(field.getValue()));
            }
            text.append(fields.hasNext() ? ",\n" : "\n");
        }
        return text.append("}\n").toString();
    }
}
