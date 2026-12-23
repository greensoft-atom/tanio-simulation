package io.tanio.lobby.game.infra;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.security.ApiSecurityConfig;
import io.tanio.lobby.game.application.GameNode;
import io.tanio.lobby.game.application.GameNodeSettings;
import io.tanio.lobby.game.application.NodeApi;
import io.tanio.lobby.game.application.NodeCallException;
import io.tanio.lobby.game.application.NodeStatus;
import io.tanio.lobby.game.application.Session;
import io.tanio.lobby.game.application.Switches;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResponseErrorHandler;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/** The internal API of the game-servers over HTTP, with X-Internal-Token (realtime-and-rooms.md §10). */
@Component
class HttpNodeApi implements NodeApi {

    /** Every answer is read here, also an error: its code says why a reservation was refused. */
    private static final ResponseErrorHandler READ_ALL = new ResponseErrorHandler() {
        @Override
        public boolean hasError(ClientHttpResponse response) {
            return false;
        }

        @Override
        public void handleError(ClientHttpResponse response) {
            // never called
        }
    };

    /** Status, sessions, switches, kick: they must be quick. */
    private final RestTemplate quick;
    /** A reservation waits for the room's tick, and the node gives up after 3 s itself. */
    private final RestTemplate reservations;
    private final ObjectMapper json;

    HttpNodeApi(RestTemplateBuilder builder, GameNodeSettings settings, ObjectMapper json, @Value("${tanio.internal-token:}") String token) {
        RestTemplateBuilder internal = ApiSecurityConfig.withInternalToken(builder, token).errorHandler(READ_ALL);
        this.quick = internal.setConnectTimeout(settings.getPollTimeout()).setReadTimeout(settings.getPollTimeout()).build();
        this.reservations = internal.setConnectTimeout(settings.getPollTimeout()).setReadTimeout(settings.getReserveTimeout()).build();
        this.json = json;
    }

    @Override
    public StatusReply status(GameNode node) {
        JsonNode raw = ok(call(quick, node, HttpMethod.GET, "/internal/status", null), node, "status");
        return new StatusReply(read(raw, NodeStatus.class, node), raw);
    }

    @Override
    public List<Session> sessions(GameNode node) {
        JsonNode answer = ok(call(quick, node, HttpMethod.GET, "/internal/sessions", null), node, "sessions");
        List<Session> result = new ArrayList<>();
        for (JsonNode row : answer.path("sessions")) {
            result.add(read(row, Session.class, node));
        }
        return result;
    }

    @Override
    public Reservation reserve(GameNode node, String mode, String roomId, List<Long> accountIds, Long withAccount) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("mode", mode);
        body.put("roomId", roomId);
        body.put("accountIds", accountIds);
        if (withAccount != null) {
            body.put("withAccount", withAccount);
        }
        return reservation(node, body);
    }

    @Override
    public Reservation reserve(GameNode node, String mode, Lineup lineup) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("mode", mode);
        body.put("lineup", lineup);
        return reservation(node, body);
    }

    private Reservation reservation(GameNode node, Map<String, Object> body) {
        ResponseEntity<String> answer = call(reservations, node, HttpMethod.POST, "/internal/reservations", body);
        int status = answer.getStatusCodeValue();
        if (status == 409 || status == 503) {
            String code = tree(answer, node).path("error").path("code").asText("");
            if (!code.isEmpty()) {
                return Reservation.refused(code);
            }
        }
        JsonNode held = ok(answer, node, "reservations");
        String room = held.path("roomId").asText("");
        if (room.isEmpty()) {
            throw new NodeCallException("reservations: no roomId in " + shorten(answer.getBody()));
        }
        try {
            return Reservation.held(room, Instant.parse(held.path("expiresAt").asText()));
        } catch (DateTimeParseException e) {
            throw new NodeCallException("reservations: no expiresAt in " + shorten(answer.getBody()), e);
        }
    }

    @Override
    public void sendSwitches(GameNode node, Switches switches) {
        ok(call(quick, node, HttpMethod.PUT, "/internal/switches", switches), node, "switches");
    }

    @Override
    public boolean kick(GameNode node, long accountId, String reason) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("accountId", accountId);
        body.put("reason", reason);
        return ok(call(quick, node, HttpMethod.POST, "/internal/kick", body), node, "kick").path("found").asBoolean();
    }

    // ---------------------------------------------------------------- HTTP and JSON

    private ResponseEntity<String> call(RestTemplate http, GameNode node, HttpMethod method, String path, Object body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            return http.exchange(node.getUrl() + path, method, new HttpEntity<>(body, headers), String.class);
        } catch (RestClientException e) {
            throw new NodeCallException(path + ": " + e.getMessage(), e);
        }
    }

    private JsonNode ok(ResponseEntity<String> answer, GameNode node, String what) {
        if (answer.getStatusCodeValue() != 200) {
            throw new NodeCallException(what + ": HTTP " + answer.getStatusCodeValue() + " " + shorten(answer.getBody()));
        }
        return tree(answer, node);
    }

    private JsonNode tree(ResponseEntity<String> answer, GameNode node) {
        String body = answer.getBody();
        try {
            return body == null ? json.createObjectNode() : json.readTree(body);
        } catch (JsonProcessingException e) {
            throw new NodeCallException("node " + node.getId() + " sent no JSON: " + shorten(body), e);
        }
    }

    private <T> T read(JsonNode tree, Class<T> type, GameNode node) {
        try {
            return json.treeToValue(tree, type);
        } catch (JsonProcessingException e) {
            throw new NodeCallException("node " + node.getId() + ": " + type.getSimpleName() + " can't be read: " + e.getOriginalMessage(), e);
        }
    }

    private static String shorten(String text) {
        return text == null ? "" : text.length() <= 200 ? text : text.substring(0, 200);
    }
}
