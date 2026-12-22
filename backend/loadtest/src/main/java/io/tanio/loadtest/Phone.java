package io.tanio.loadtest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpClientCodec;
import io.netty.handler.codec.http.HttpObjectAggregator;
import io.netty.handler.codec.http.websocketx.WebSocketClientHandshakerFactory;
import io.netty.handler.codec.http.websocketx.WebSocketClientProtocolHandler;
import io.netty.handler.codec.http.websocketx.WebSocketVersion;
import java.net.URI;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * One test player (load-test.md §3.2): logs in once, calls /play, plays one {@link Session} on the WebSocket, rests, and plays
 * again until the test stops. The HTTP part runs on the HTTP threads of the {@link Crowd}, the session on a Netty thread.
 */
final class Phone {

    static final String CLIENT_VERSION = "1.0.0";
    private static final long TOKEN_AGE_NANOS = TimeUnit.MINUTES.toNanos(25);
    private static final long RETRY_MS = 5_000;

    final Crowd crowd;
    final String username;
    /** Lives that surely started, all sessions together: each one must have one result (load-test.md §3.4). */
    final AtomicInteger lifeStarts = new AtomicInteger();
    /** LifeStarts in a Welcome that may continue the life of the last connection (a takeover): at most one result each. */
    final AtomicInteger maybeLives = new AtomicInteger();
    private volatile long accountId;
    private String accessToken;
    private String refreshToken;
    private long tokensAt;
    private boolean finished;
    /** The room and tank of the last connection, when its life was still open at the close; null: none. */
    private String openLifeRoom;
    private int openLifeTank;

    Phone(Crowd crowd, String username) {
        this.crowd = crowd;
        this.username = username;
    }

    long accountId() {
        return accountId;
    }

    void start() {
        crowd.later(this::join, 0);
    }

    /** On an HTTP thread: tokens, /play, then the WebSocket. Every failure tries again after 5 s. */
    private void join() {
        if (crowd.stopping()) {
            finish();
            return;
        }
        try {
            logIn();
            ObjectNode body = Http.object().put("mode", "FFA").put("gameDataVersion", crowd.gameDataVersion);
            JsonNode play = Http.post(crowd.options.lobby + "/api/v1/play", bearer(), body);
            crowd.meter.plays.increment();
            connect(play.path("wsPath").asText(), play.path("ticket").asText());
        } catch (RuntimeException e) { // a bad answer: counted, and the player goes on
            crowd.meter.error("join: " + e.getClass().getSimpleName() + " " + e.getMessage());
            crowd.later(this::join, RETRY_MS);
        } catch (Http.Failure f) {
            if (f.status == 401) {
                accessToken = null; // log in again
            }
            if (f.status == 503 && "PLAY_NO_ROOM".equals(f.code)) {
                crowd.meter.event("/play " + f.kind());
            } else {
                crowd.meter.error("/play or login " + f.kind());
            }
            crowd.later(this::join, RETRY_MS);
        }
    }

    private void logIn() throws Http.Failure {
        if (accessToken != null && System.nanoTime() - tokensAt < TOKEN_AGE_NANOS) {
            return;
        }
        JsonNode tokens;
        if (refreshToken != null) {
            try {
                tokens = Http.post(crowd.options.identity + "/api/v1/auth/refresh", Collections.emptyMap(),
                        Http.object().put("refreshToken", refreshToken).put("clientVersion", CLIENT_VERSION));
            } catch (Http.Failure f) {
                if (f.status == 401) {
                    refreshToken = null; // used or ended: the next try logs in with the password
                }
                throw f;
            }
        } else {
            ObjectNode login = Http.object().put("username", username).put("password", TestAccounts.PASSWORD)
                    .put("clientVersion", CLIENT_VERSION).put("deviceInfo", "loadtest");
            tokens = Http.post(crowd.options.identity + "/api/v1/auth/login", Collections.emptyMap(), login);
            crowd.meter.logins.increment();
        }
        accessToken = tokens.path("accessToken").asText();
        refreshToken = tokens.path("refreshToken").asText();
        accountId = tokens.path("accountId").asLong();
        tokensAt = System.nanoTime();
    }

    private Map<String, String> bearer() {
        return Collections.singletonMap("Authorization", "Bearer " + accessToken);
    }

    private void connect(String wsPath, String ticket) {
        int node = Integer.parseInt(wsPath.substring(wsPath.lastIndexOf('/') + 1));
        URI uri = URI.create(webSocketBase(node) + wsPath);
        Session session = new Session(this, ticket, node);
        new Bootstrap().group(crowd.group).channel(crowd.channel).handler(new ChannelInitializer<SocketChannel>() {
            @Override
            protected void initChannel(SocketChannel ch) {
                if (crowd.tls != null) {
                    ch.pipeline().addLast(crowd.tls.newHandler(ch.alloc(), uri.getHost(), uri.getPort()));
                }
                ch.pipeline().addLast(new HttpClientCodec(), new HttpObjectAggregator(65536),
                        new WebSocketClientProtocolHandler(WebSocketClientHandshakerFactory.newHandshaker(uri, WebSocketVersion.V13, null,
                                false, new DefaultHttpHeaders(), 65536), false),
                        session);
            }
        }).connect(uri.getHost(), uri.getPort()).addListener(done -> {
            if (!done.isSuccess()) {
                crowd.meter.error("WebSocket connect " + done.cause().getClass().getSimpleName());
                crowd.later(this::join, RETRY_MS);
            }
        });
    }

    /** ws://127.0.0.1:9102 for /ws/game/2, or nginx's address: ws://…:8080 or wss://…:8443. */
    private String webSocketBase(int node) {
        if (crowd.options.throughNginx) {
            return crowd.options.nginx.replaceFirst("^http", "ws");
        }
        return "ws://127.0.0.1:" + Options.portOf(node);
    }

    /** At the close of a connection: its room and tank when the life was still open (room null: it wasn't). */
    synchronized void lastOpenLife(String room, int tank) {
        openLifeRoom = room;
        openLifeTank = tank;
    }

    /** At a Welcome: whether it is the room and tank of the last open life; forgets that life either way. */
    synchronized boolean takeLastOpenLife(String room, int tank) {
        boolean same = room.equals(openLifeRoom) && tank == openLifeTank;
        openLifeRoom = null;
        return same;
    }

    /** The session ended after Leave: offline for 5–30 s, like a player in the menu. */
    void sessionLeft() {
        crowd.later(this::join, ThreadLocalRandom.current().nextLong(5_000, 30_000));
    }

    /** The session ended otherwise (refused, kicked, lost): /play again after 5 s. */
    void sessionLost() {
        crowd.later(this::join, RETRY_MS);
    }

    private synchronized void finish() {
        if (!finished) {
            finished = true;
            crowd.finished.countDown();
        }
    }
}
