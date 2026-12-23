package io.tanio.lobby.guild.infra;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.security.ApiSecurityConfig;
import io.tanio.lobby.guild.application.GuildFees;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.ResponseErrorHandler;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * POST (player)/internal/players/{id}/guild-fee. A 4xx answer of player-service is a refusal for the player (not enough gems, a
 * blocked word, banned); anything else, also 401 (a wrong internal token), is no answer: the guild stays CREATING and is asked
 * again. tanio.player.url may name more instances: if one can't be reached, the next one is asked.
 */
@Slf4j
@Component
class HttpGuildFees implements GuildFees {

    private static final Duration CONNECT_TIMEOUT = Duration.ofMillis(500);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(3);

    private final RestTemplate http;
    private final List<String> addresses = new ArrayList<>();
    private final ObjectMapper json;

    HttpGuildFees(RestTemplateBuilder builder, ObjectMapper json, @Value("${tanio.player.url}") String urls,
            @Value("${tanio.internal-token:}") String token) {
        this.http = ApiSecurityConfig.withInternalToken(builder, token)
                .setConnectTimeout(CONNECT_TIMEOUT)
                .setReadTimeout(READ_TIMEOUT)
                .errorHandler(new ResponseErrorHandler() {
                    @Override
                    public boolean hasError(ClientHttpResponse response) {
                        return false;
                    }

                    @Override
                    public void handleError(ClientHttpResponse response) {
                        // the status is read below
                    }
                })
                .build();
        for (String url : urls.split(",")) {
            String address = url.trim();
            if (!address.isEmpty()) {
                addresses.add(address.endsWith("/") ? address.substring(0, address.length() - 1) : address);
            }
        }
        this.json = json;
    }

    @Override
    public FeeAnswer pay(long accountId, long guildId, long blue, String name, String tag) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("guildId", guildId);
        body.put("blue", blue);
        body.put("name", name);
        body.put("tag", tag);
        for (String address : addresses) {
            try {
                return read(http.postForEntity(address + "/internal/players/{id}/guild-fee", body, String.class, accountId), guildId);
            } catch (ResourceAccessException e) {
                log.warn("Guild {}: player-service at {} can't be reached: {}", guildId, address, e.getMessage()); // the next one
            } catch (RestClientException e) {
                log.warn("Guild {}: the fee call failed: {}", guildId, e.getMessage());
                return FeeAnswer.UNKNOWN;
            }
        }
        return FeeAnswer.UNKNOWN;
    }

    private FeeAnswer read(ResponseEntity<String> answer, long guildId) {
        int status = answer.getStatusCodeValue();
        if (status == 200) {
            return FeeAnswer.PAID;
        }
        if (status >= 400 && status < 500 && status != 401) {
            try {
                JsonNode error = json.readTree(answer.getBody()).path("error");
                String code = error.path("code").asText("");
                if (!code.isEmpty()) {
                    return FeeAnswer.refused(HttpStatus.valueOf(status), code, error.path("message").asText(""));
                }
            } catch (IOException | RuntimeException e) {
                // no error object: not an answer of player-service
            }
        }
        log.warn("Guild {}: player-service answered HTTP {} for the fee: {}", guildId, status, answer.getBody());
        return FeeAnswer.UNKNOWN;
    }
}
