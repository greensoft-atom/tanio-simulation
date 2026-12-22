package io.tanio.lobby;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import lombok.Value;

/** A small web server for the tests of the HTTP clients: fixed answers per "METHOD /path", and every request it got. */
public final class StubHttp implements AutoCloseable {

    /** One request as it arrived. */
    @Value
    public static class Call {
        String method;
        String path;
        String token;
        String requestId;
        String body;
    }

    @Value
    private static class Reply {
        int status;
        String body;
        long delayMs;
    }

    public final List<Call> calls = new CopyOnWriteArrayList<>();
    private final Map<String, Reply> replies = new ConcurrentHashMap<>();
    private final HttpServer server;
    private final ExecutorService threads = Executors.newCachedThreadPool();

    public StubHttp() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::handle);
        server.setExecutor(threads);
        server.start();
    }

    /** An address where nobody listens: a connection is refused at once. */
    public static String nobodyListens() throws IOException {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return "http://127.0.0.1:" + socket.getLocalPort();
        }
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public StubHttp answer(String method, String path, int status, String body) {
        return answer(method, path, status, body, 0);
    }

    /** The answer comes after this many milliseconds. */
    public StubHttp answer(String method, String path, int status, String body, long delayMs) {
        replies.put(method + " " + path, new Reply(status, body.replace('\'', '"'), delayMs));
        return this;
    }

    private void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        calls.add(new Call(method, path, exchange.getRequestHeaders().getFirst("X-Internal-Token"),
                exchange.getRequestHeaders().getFirst("X-Request-Id"), read(exchange.getRequestBody())));
        Reply reply = replies.getOrDefault(method + " " + path, new Reply(404, "{\"error\": {\"code\": \"NOT_FOUND\"}}", 0));
        try {
            Thread.sleep(reply.getDelayMs());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return;
        }
        byte[] body = reply.getBody().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        try {
            exchange.sendResponseHeaders(reply.getStatus(), body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        } catch (IOException e) {
            // the client gave up already (a timeout test)
        }
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        for (int n; (n = in.read(buffer)) > 0; ) {
            bytes.write(buffer, 0, n);
        }
        return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        server.stop(0);
        threads.shutdownNow();
    }
}
