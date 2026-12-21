package io.tanio.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.tanio.common.data.Json;
import io.tanio.common.error.ApiErrorController;
import io.tanio.common.error.ApiExceptionHandler;
import io.tanio.common.security.ApiSecurityConfig;
import io.tanio.common.web.RequestIdFilter;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

/** Everything a service with an HTTP API needs. Every service imports it in its main class. */
@Configuration
@Import({ApiSecurityConfig.class, ApiExceptionHandler.class, ApiErrorController.class, RequestIdFilter.class})
public class TanioWeb {

    /** Use this clock instead of Instant.now(), so that tests can set the time. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    Json json(ObjectMapper mapper) {
        return new Json(mapper);
    }

    /** Swagger page (only on dev, tanio.swagger=true) with an "Authorize" button for the access token. */
    @Bean
    OpenAPI openApi(@Value("${spring.application.name}") String service) {
        return new OpenAPI()
                .info(new Info().title(service).version("v1"))
                .components(new Components().addSecuritySchemes("accessToken",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("accessToken"));
    }
}
