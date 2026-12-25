package io.tanio.gameserver.config;

import io.tanio.game.ticket.TicketCodec;
import java.time.Duration;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** tanio.game in application.yml (realtime-and-rooms.md §11); the ticket secret is in tanio.properties. */
@Getter
@Setter
@ConfigurationProperties("tanio.game")
public class GameServerProperties {

    /** Part of the WebSocket path /ws/game/(node) and of the room ids. */
    private int node = 1;
    /** WebSocket and /internal/**. */
    /** Only this host: nginx passes the players' sockets, the lobby calls /internal/** (D191). */
    private String bindAddress = "127.0.0.1";
    private int port = 9101;
    private int ioThreads = 2;
    /** Netty's epoll on Linux; false: Java's NIO, as on Windows (load-test.md §5). */
    private boolean nativeTransport = true;
    private int workers = 2;
    private int maxRooms = 72;
    /** The longest a drain waits for the rooms to empty. */
    private int drainMinutes = 15;
    private Protocol protocol = new Protocol();
    private String spoolDir = "../local/spool/game-server-1";
    /** A tick of one room that takes longer is logged as WARN. */
    private Duration slowTickWarn = Duration.ofMillis(25);
    /** Signs the join tickets; the same in lobby-service and every game-server. */
    private String ticketSecret = "";

    @Getter
    @Setter
    public static class Protocol {
        /** The oldest protocol version that is accepted (game-protocol.md §3.6). */
        private int minVersion = 1;
    }

    /** @throws IllegalStateException with what to fix, so a wrong setting stops the start */
    void check(String internalToken) {
        require(node >= 1 && node <= 255, "tanio.game.node must be 1 to 255");
        require(port >= 0 && port <= 65535, "tanio.game.port must be 0 to 65535");
        require(ioThreads >= 1 && workers >= 1, "tanio.game.io-threads and tanio.game.workers must be 1 or more");
        require(maxRooms >= 1, "tanio.game.max-rooms must be 1 or more");
        require(drainMinutes >= 0, "tanio.game.drain-minutes can't be negative");
        require(protocol.minVersion >= 1 && protocol.minVersion <= io.tanio.game.protocol.Protocol.VERSION,
                "tanio.game.protocol.min-version must be 1 to " + io.tanio.game.protocol.Protocol.VERSION);
        require(!spoolDir.isEmpty(), "tanio.game.spool-dir is empty");
        require(ticketSecret.length() >= TicketCodec.MIN_SECRET_BYTES, "tanio.game.ticket-secret is missing or shorter than "
                + TicketCodec.MIN_SECRET_BYTES + " characters in tanio.properties. Run \"1 setup\" in Eclipse or env/db.sh setup");
        require(internalToken.length() >= 32,
                "tanio.internal-token is missing or shorter than 32 characters in tanio.properties. Run \"1 setup\" in Eclipse or env/db.sh setup");
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new IllegalStateException(message);
        }
    }
}
