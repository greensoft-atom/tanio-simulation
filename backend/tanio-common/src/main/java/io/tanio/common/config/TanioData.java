package io.tanio.common.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminController;
import io.tanio.common.admin.AdminStatus;
import io.tanio.common.data.JobRunner;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.util.ClassUtils;

/** Every service with a database imports this: timed jobs, the admin history and the status page. */
@Configuration
@EnableScheduling
@Import(AdminController.class)
public class TanioData {

    @Bean
    JobRunner jobRunner(JdbcTemplate jdbc, Clock clock) {
        return new JobRunner(jdbc, clock);
    }

    @Bean
    AdminAudit adminAudit(JdbcTemplate jdbc, ObjectMapper json, Clock clock) {
        return new AdminAudit(jdbc, json, clock);
    }

    @Bean
    AdminStatus adminStatus(@Value("${tanio.service}") String service, ApplicationContext context, JdbcTemplate jdbc, Clock clock) {
        Object application = context.getBeansWithAnnotation(SpringBootApplication.class).values().iterator().next();
        String version = ClassUtils.getUserClass(application).getPackage().getImplementationVersion();
        return new AdminStatus(service, version == null ? "started in the IDE" : version, jdbc, clock);
    }
}
