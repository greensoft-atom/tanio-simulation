package io.tanio.common.config;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminEvents;
import io.tanio.common.admin.AdminEventsController;
import io.tanio.common.data.JobRunner;
import io.tanio.common.data.Json;
import io.tanio.common.data.Transactions;
import io.tanio.common.events.EventController;
import io.tanio.common.events.EventHandler;
import io.tanio.common.events.EventInbox;
import io.tanio.common.events.EventSettings;
import io.tanio.common.events.Outbox;
import io.tanio.common.events.OutboxRelay;
import io.tanio.common.security.ApiSecurityConfig;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.IntervalTask;
import org.springframework.web.client.RestTemplate;

/** Events between services: docs/backend/database.md, section 6. Part of {@link TanioData}. */
@Configuration
@EnableConfigurationProperties(EventSettings.class)
@Import({EventController.class, AdminEventsController.class})
public class TanioEvents {

    @Bean
    Outbox outbox(EventSettings settings, JdbcTemplate jdbc, Json json, Clock clock) {
        return new Outbox(settings, jdbc, json, clock);
    }

    /** One relay for each receiver in tanio.events.receivers. */
    @Bean
    List<OutboxRelay> outboxRelays(EventSettings settings, Outbox outbox, JobRunner jobs, Clock clock,
            RestTemplateBuilder builder, @Value("${tanio.internal-token:}") String token) {
        RestTemplate http = ApiSecurityConfig.withInternalToken(builder, token)
                .setConnectTimeout(Duration.ofSeconds(2))
                .setReadTimeout(Duration.ofSeconds(10))
                .build();
        return settings.getReceivers().entrySet().stream()
                .map(r -> new OutboxRelay(r.getKey(), r.getValue(), outbox, http, jobs, clock))
                .collect(Collectors.toList());
    }

    @Bean
    SchedulingConfigurer outboxSchedule(List<OutboxRelay> outboxRelays, EventSettings settings) {
        long every = settings.getEvery().toMillis();
        return tasks -> outboxRelays.forEach(relay -> tasks.addFixedDelayTask(new IntervalTask(relay::run, every, every)));
    }

    /** A service that receives no events has no handlers, and then it refuses every event. */
    @Bean
    EventInbox eventInbox(ObjectProvider<EventHandler<?>> handlers, JdbcTemplate jdbc, Json json, Transactions transactions, Clock clock) {
        return new EventInbox(handlers.stream().collect(Collectors.toList()), jdbc, json, transactions, clock);
    }

    @Bean
    AdminEvents adminEvents(Outbox outbox, AdminAudit audit, Transactions transactions) {
        return new AdminEvents(outbox, audit, transactions);
    }
}
