package io.tanio.player.config;

import io.tanio.common.security.PublicPaths;
import io.tanio.game.data.GameData;
import io.tanio.game.data.TankClasses;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PlayerConfig {

    /** Paths without login. The payment callback is protected by its signature; the news is for everybody (D159). */
    @Bean
    PublicPaths publicPaths() {
        return new PublicPaths("/api/v1/payments/callback", "/api/v1/news", "/api/v1/news/*");
    }

    /** All game data files, checked at the start; quests need the modes that the game-server has (D160). */
    @Bean
    GameData gameData() {
        return GameData.load();
    }

    @Bean
    TankClasses tankClasses(GameData gameData) {
        return gameData.getClasses();
    }
}
