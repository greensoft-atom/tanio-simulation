package io.tanio.common.events;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** The settings "tanio.events": to whom this service sends events. */
@Getter
@Setter
@ConfigurationProperties("tanio.events")
public class EventSettings {

    /** Receiver → its addresses. If the first one doesn't answer, the next one is tried. */
    private Map<String, List<String>> receivers = new TreeMap<>();
    /** How often the relay looks for new events. */
    private Duration every;
}
