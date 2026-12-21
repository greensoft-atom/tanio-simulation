package io.tanio.identity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Plays player-service for the tests: a small web server that takes events and can refuse them. */
final class TestReceiver {

    static final TestReceiver INSTANCE = new TestReceiver();

    /** Everything that arrived, also refused ones: "type:account". */
    final List<String> arrived = new ArrayList<>();
    /** Accounts whose events are refused. */
    final Set<Long> refuse = new HashSet<>();
    /** Another status than 200 = the receiver is broken. */
    volatile int httpStatus = 200;
    volatile String lastToken;
    private final HttpServer server;

    private TestReceiver() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        ObjectMapper json = new ObjectMapper();
        server.createContext("/internal/events", exchange -> {
            lastToken = exchange.getRequestHeaders().getFirst("X-Internal-Token");
            byte[] answer = httpStatus == 200 ? answer(json.readTree(exchange.getRequestBody())).getBytes() : new byte[] {'x'};
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(httpStatus, answer.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(answer);
            }
        });
        server.start();
    }

    String address() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    void reset() {
        arrived.clear();
        refuse.clear();
        httpStatus = 200;
    }

    private synchronized String answer(JsonNode request) {
        List<String> done = new ArrayList<>();
        List<String> refused = new ArrayList<>();
        Set<Long> stopped = new HashSet<>();
        for (JsonNode event : request.get("events")) {
            long account = event.get("aggregateId").asLong();
            String id = event.get("eventId").toString();
            if (stopped.contains(account)) {
                continue;
            }
            arrived.add(event.get("type").asText() + ":" + account);
            if (refuse.contains(account)) {
                refused.add("{\"eventId\": " + id + ", \"reason\": \"not today\"}");
                stopped.add(account);
            } else {
                done.add(id);
            }
        }
        return "{\"done\": " + done.stream().collect(Collectors.joining(",", "[", "]"))
                + ", \"refused\": " + refused.stream().collect(Collectors.joining(",", "[", "]")) + "}";
    }
}
