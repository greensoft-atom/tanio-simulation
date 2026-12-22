package io.tanio.lobby.game.application;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import javax.validation.Valid;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** tanio.game in application.yml; in production the list of nodes is in tanio.properties (lobby.md §4.3). */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties("tanio.game")
public class GameNodeSettings {

    @Valid
    @NotEmpty
    private List<Node> nodes = new ArrayList<>();
    /** GET /internal/status and /internal/sessions of every node. */
    private Duration pollEvery = Duration.ofSeconds(1);
    private Duration pollTimeout = Duration.ofMillis(500);
    /** Failed polls in a row; then nobody is placed there, and its players count as gone. */
    @Min(1)
    private int downAfter = 3;
    /** A node answers a reservation within a tick, or after 3 s with ROOM_BUSY. */
    private Duration reserveTimeout = Duration.ofSeconds(4);

    @Getter
    @Setter
    public static class Node {
        /** The number in /ws/game/(id) and in the room ids; the same as tanio.game.node of that game-server. */
        @Min(1)
        @Max(99)
        private int id;
        /** For /internal/**, for example http://10.0.0.21:9101. */
        @NotBlank
        private String url;
    }
}
