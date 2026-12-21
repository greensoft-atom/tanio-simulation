package io.tanio.identity;

import io.tanio.common.config.TanioData;
import io.tanio.common.config.TanioSettings;
import io.tanio.common.config.TanioWeb;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@ConfigurationPropertiesScan
@Import({TanioWeb.class, TanioData.class, TanioSettings.class})
public class IdentityServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(IdentityServiceApplication.class, args);
    }
}
