package io.tanio.ranking.config;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Settings;
import io.tanio.common.security.PublicPaths;
import io.tanio.ranking.boards.application.Periods;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RankingConfig {

    /** Every board needs a login: the rank of the caller is part of the answer. */
    @Bean
    PublicPaths publicPaths() {
        return new PublicPaths();
    }

    @Bean
    Periods periods(GameDay gameDay, Settings settings) {
        return new Periods(gameDay, settings.text(Periods.SEASON_FIRST_DAY));
    }
}
