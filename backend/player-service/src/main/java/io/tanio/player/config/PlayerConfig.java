package io.tanio.player.config;

import io.tanio.common.security.PublicPaths;
import io.tanio.game.data.TankClasses;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PlayerConfig {

    /** Paths without login. The payment callback is protected by its signature. Later also the news. */
    @Bean
    PublicPaths publicPaths() {
        return new PublicPaths("/api/v1/payments/callback");
    }

    @Bean
    TankClasses tankClasses() {
        return TankClasses.load();
    }
}
