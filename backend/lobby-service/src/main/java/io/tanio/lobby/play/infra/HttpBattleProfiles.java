package io.tanio.lobby.play.infra;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.error.ApiException;
import io.tanio.common.security.ApiSecurityConfig;
import io.tanio.lobby.play.application.BattleProfile;
import io.tanio.lobby.play.application.BattleProfiles;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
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
 * GET (player)/internal/players/{id}/battle-profile. tanio.player.url may name more instances, comma-separated: if one can't be
 * reached, the next one is asked.
 */
@Slf4j
@Component
class HttpBattleProfiles implements BattleProfiles {

    private static final Duration CONNECT_TIMEOUT = Duration.ofMillis(500);
    /** It may create the player: a few inserts. */
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(3);

    private final RestTemplate http;
    private final List<String> addresses = new ArrayList<>();
    private final ObjectMapper json;

    HttpBattleProfiles(RestTemplateBuilder builder, ObjectMapper json, @Value("${tanio.player.url}") String urls,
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
        if (addresses.isEmpty()) {
            throw new IllegalStateException("tanio.player.url is empty");
        }
        this.json = json;
    }

    @Override
    public BattleProfile get(long accountId) {
        RestClientException problem = null;
        for (String address : addresses) {
            ResponseEntity<String> answer;
            try {
                answer = http.getForEntity(address + "/internal/players/{id}/battle-profile", String.class, accountId);
            } catch (ResourceAccessException e) {
                problem = e; // this instance can't be reached: the next one
                continue;
            } catch (RestClientException e) {
                problem = e;
                break;
            }
            return read(answer, accountId);
        }
        log.warn("Play: no battle profile for account {}: {}", accountId, problem == null ? "?" : problem.getMessage());
        throw unavailable();
    }

    private BattleProfile read(ResponseEntity<String> answer, long accountId) {
        int status = answer.getStatusCodeValue();
        try {
            if (status == 200) {
                return json.readValue(answer.getBody(), BattleProfile.class);
            }
            if (status == 403 && "AUTH_BANNED".equals(json.readTree(answer.getBody()).path("error").path("code").asText())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "AUTH_BANNED", "This account is banned");
            }
        } catch (JsonProcessingException e) {
            log.warn("Play: the battle profile of account {} can't be read: {}", accountId, e.getOriginalMessage());
            throw unavailable();
        }
        log.warn("Play: player-service answered HTTP {} for the battle profile of account {}: {}", status, accountId, answer.getBody());
        throw unavailable();
    }

    private static ApiException unavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PLAY_UNAVAILABLE", "The game can't be started now. Try again in a few seconds");
    }
}
