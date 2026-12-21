package io.tanio.player.config;

import io.tanio.common.gamedata.TankClasses;
import io.tanio.common.security.PublicPaths;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PlayerConfig {

    /** Nothing is open yet. News and the payment callback will be added here. */
    @Bean
    PublicPaths publicPaths() {
        return new PublicPaths();
    }

    @Bean
    TankClasses tankClasses() {
        return TankClasses.load();
    }
}
