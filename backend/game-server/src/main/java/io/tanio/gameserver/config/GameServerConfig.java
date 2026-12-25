package io.tanio.gameserver.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.game.data.GameData;
import io.tanio.game.ticket.TicketCodec;
import io.tanio.gameserver.api.InternalApi;
import io.tanio.gameserver.net.IoDelay;
import io.tanio.gameserver.net.NettyServer;
import io.tanio.gameserver.result.HttpResultSender;
import io.tanio.gameserver.result.ResultSpool;
import io.tanio.gameserver.room.NodeSettings;
import io.tanio.gameserver.room.RoomManager;
import java.nio.file.Paths;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Connects the parts at the start. Nothing of Spring runs in a tick (realtime-and-rooms.md §5.1). */
@Configuration
@EnableConfigurationProperties(GameServerProperties.class)
public class GameServerConfig {

    private final GameServerProperties properties;
    private final String internalToken;

    GameServerConfig(GameServerProperties properties, @Value("${tanio.internal-token:}") String internalToken) {
        properties.check(internalToken);
        this.properties = properties;
        this.internalToken = internalToken;
    }

    @Bean
    ObjectMapper gameJson() {
        return GameJson.create();
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    GameData gameData() {
        return GameData.load();
    }

    @Bean
    ResultSpool resultSpool(ObjectMapper gameJson, Clock clock, @Value("${tanio.ranking.url}") String rankingUrls) {
        return new ResultSpool(Paths.get(properties.getSpoolDir()), new HttpResultSender(urls(rankingUrls), internalToken, gameJson),
                gameJson, clock);
    }

    @Bean
    RoomManager roomManager(GameData gameData, Clock clock, ResultSpool resultSpool) {
        NodeSettings settings = NodeSettings.builder()
                .node(properties.getNode())
                .workers(properties.getWorkers())
                .maxRooms(properties.getMaxRooms())
                .drainMinutes(properties.getDrainMinutes())
                .protocolMinVersion(properties.getProtocol().getMinVersion())
                .slowTickNanos(properties.getSlowTickWarn().toNanos())
                .build();
        return new RoomManager(settings, gameData, new TicketCodec(properties.getTicketSecret()), clock, resultSpool::add);
    }

    @Bean
    NodeTimers nodeTimers() {
        return new NodeTimers();
    }

    @Bean
    IoDelay ioDelay() {
        return new IoDelay();
    }

    @Bean
    InternalApi internalApi(RoomManager roomManager, ResultSpool resultSpool, ObjectMapper gameJson, NodeTimers nodeTimers,
            IoDelay ioDelay) {
        return new InternalApi(roomManager, resultSpool, gameJson, nodeTimers.node(), ioDelay::millis, properties.getDrainMinutes());
    }

    @Bean
    NettyServer nettyServer(RoomManager roomManager, InternalApi internalApi, IoDelay ioDelay) {
        return new NettyServer(properties.getBindAddress(), properties.getPort(), properties.getIoThreads(), properties.isNativeTransport(),
                roomManager, internalApi, ioDelay, internalToken);
    }

    @Bean
    GameServerLifecycle gameServerLifecycle(RoomManager roomManager, ResultSpool resultSpool, NettyServer nettyServer,
            NodeTimers nodeTimers) {
        return new GameServerLifecycle(roomManager, resultSpool, nettyServer, nodeTimers);
    }

    /** "http://a:8130, http://b:8130" → both, without a / at the end. */
    static List<String> urls(String text) {
        List<String> urls = new ArrayList<>();
        for (String part : text.split(",")) {
            String url = part.trim();
            while (url.endsWith("/")) {
                url = url.substring(0, url.length() - 1);
            }
            if (!url.isEmpty()) {
                urls.add(url);
            }
        }
        return urls;
    }
}
