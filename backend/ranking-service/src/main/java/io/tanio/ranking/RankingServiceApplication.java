package io.tanio.ranking;

import io.tanio.common.config.TanioData;
import io.tanio.common.config.TanioSettings;
import io.tanio.common.config.TanioWeb;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import({TanioWeb.class, TanioData.class, TanioSettings.class})
public class RankingServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(RankingServiceApplication.class, args);
    }
}
