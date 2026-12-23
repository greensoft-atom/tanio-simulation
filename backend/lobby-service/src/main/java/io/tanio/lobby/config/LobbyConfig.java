package io.tanio.lobby.config;

import io.tanio.common.data.Seasons;
import io.tanio.common.data.Settings;
import io.tanio.common.security.PublicPaths;
import io.tanio.game.data.GameData;
import io.tanio.game.ticket.TicketCodec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class LobbyConfig {

    /**
     * Every path needs a login; /internal/** needs the internal token. The lobby socket checks its token itself at the handshake,
     * because it comes in the query string (lobby.md §2).
     */
    @Bean
    PublicPaths publicPaths() {
        return new PublicPaths("/ws/lobby");
    }

    /** The rules of the modes (seats, soft cap) and the class ids for the tickets. */
    @Bean
    GameData gameData() {
        return GameData.load();
    }

    /** The seasons of the guild data (D182): the lobby's own season.first-day, set to ranking's value with it. */
    @Bean
    Seasons seasons(Settings settings) {
        return new Seasons(settings.text(Seasons.FIRST_DAY));
    }

    /** Signs join tickets with the secret that every game-server has too (lobby.md §4.2). */
    @Bean
    TicketCodec ticketCodec(@Value("${tanio.game.ticket-secret:}") String secret) {
        if (secret.isEmpty()) {
            throw new IllegalStateException("tanio.game.ticket-secret is missing in tanio.properties. Run \"1 setup\" in Eclipse or env/db.sh setup");
        }
        return new TicketCodec(secret);
    }
}
