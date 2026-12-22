package io.tanio.lobby.live.application;

import java.time.Duration;
import javax.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/** tanio.lobby in application.yml: the lobby socket and presence (lobby.md §2, §7). */
@Getter
@Setter
@Validated
@Component
@ConfigurationProperties("tanio.lobby")
public class LiveSettings {

    /** No message for this long: closed with 4408. The client pings every 15 s. */
    private Duration silenceLimit = Duration.ofSeconds(45);
    /** A socket whose newest access token expired this long ago is closed with 4401. */
    private Duration tokenGrace = Duration.ofSeconds(60);
    /** After the socket closed, the player stays ONLINE or AWAY this long; then OFFLINE. */
    private Duration offlineAfter = Duration.ofSeconds(10);
    /** Presence is worked out and pushed, and the sockets are checked, this often. */
    private Duration presenceEvery = Duration.ofSeconds(1);
    /** A presence change of one account is pushed at most this often; the newest status wins. */
    private Duration pushEvery = Duration.ofSeconds(1);
    /** More messages from one socket within a second: closed with 4429. */
    @Min(1)
    private int messagesPerSecond = 20;
    /** A bigger text frame: closed with 4400. */
    @Min(256)
    private int maxMessageBytes = 4096;
}
