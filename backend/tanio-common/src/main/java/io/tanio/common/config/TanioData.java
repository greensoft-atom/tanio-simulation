package io.tanio.common.config;

import io.tanio.common.data.Settings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

/** Shared database parts. Imported by every service that has a table "setting". */
@Configuration
public class TanioData {

    @Bean
    Settings settings(JdbcTemplate jdbc) {
        return new Settings(jdbc);
    }
}
