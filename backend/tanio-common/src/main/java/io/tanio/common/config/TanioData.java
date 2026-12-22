package io.tanio.common.config;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminController;
import io.tanio.common.admin.AdminStatus;
import io.tanio.common.data.GameDay;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.data.JobRunner;
import io.tanio.common.data.Json;
import io.tanio.common.data.NightlyCheck;
import io.tanio.common.data.NightlyChecks;
import io.tanio.common.data.PurgeJob;
import io.tanio.common.data.PurgeRules;
import io.tanio.common.data.Transactions;
import io.tanio.common.events.Outbox;
import io.tanio.common.events.OutboxCheck;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.TimeZone;
import javax.persistence.EntityManagerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.task.TaskSchedulerBuilder;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.util.ClassUtils;

/** Every service with a database imports this: transactions, timed jobs, events, the admin history and the status page. */
@Configuration
@EnableScheduling
@Import({TanioEvents.class, AdminController.class})
@EnableConfigurationProperties(PurgeRules.class)
public class TanioData {

    static {
        // Java reads and writes a DATE in the time zone of the computer. On a PC in Seoul "21 December" would be stored as the 20th.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @Bean
    Transactions transactions(PlatformTransactionManager manager) {
        return new Transactions(manager);
    }

    /** Used by services with the table "idempotent_request": player, lobby. */
    @Bean
    IdempotentRequests idempotentRequests(JdbcTemplate jdbc, Json json, Transactions transactions, Clock clock) {
        return new IdempotentRequests(jdbc, json, transactions, clock);
    }

    /**
     * The threads of all timed jobs (settings: spring.task.scheduling in tanio-common.yml). It needs the database on
     * purpose: so Spring closes the database only after the running jobs are finished.
     */
    @Bean
    ThreadPoolTaskScheduler taskScheduler(TaskSchedulerBuilder settings, EntityManagerFactory closedAfterTheJobs) {
        return settings.build();
    }

    @Bean
    GameDay gameDay(@Value("${tanio.game-day.zone}") ZoneId zone, Clock clock) {
        return new GameDay(zone, clock);
    }

    @Bean
    JobRunner jobRunner(JdbcTemplate jdbc, Clock clock) {
        return new JobRunner(jdbc, clock);
    }

    @Bean
    PurgeJob purgeJob(PurgeRules rules, JdbcTemplate jdbc, JobRunner jobs, Clock clock) {
        return new PurgeJob(rules, jdbc, jobs, clock);
    }

    /** Every bean of the type NightlyCheck is run, also those of the service. */
    @Bean
    NightlyChecks nightlyChecks(List<NightlyCheck> checks, JobRunner jobs) {
        return new NightlyChecks(checks, jobs);
    }

    @Bean
    OutboxCheck outboxCheck(Outbox outbox, Clock clock) {
        return new OutboxCheck(outbox, clock);
    }

    @Bean
    AdminAudit adminAudit(JdbcTemplate jdbc, Json json, Clock clock) {
        return new AdminAudit(jdbc, json, clock);
    }

    @Bean
    AdminStatus adminStatus(@Value("${tanio.service}") String service, ApplicationContext context, JdbcTemplate jdbc,
            Outbox outbox, Clock clock) {
        Object application = context.getBeansWithAnnotation(SpringBootApplication.class).values().iterator().next();
        String version = ClassUtils.getUserClass(application).getPackage().getImplementationVersion();
        return new AdminStatus(service, version == null ? "started in the IDE" : version, jdbc, outbox, clock);
    }
}
