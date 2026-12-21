package io.tanio.common.config;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminSettings;
import io.tanio.common.admin.AdminSettingsController;
import io.tanio.common.data.Json;
import io.tanio.common.data.Settings;
import io.tanio.common.data.Transactions;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Every service with a table "setting" imports this, together with {@link TanioData}: identity, player, lobby. */
@Configuration
@Import(AdminSettingsController.class)
public class TanioSettings {

    @Bean
    Settings settings(JdbcTemplate jdbc, Clock clock) {
        return new Settings(jdbc, clock);
    }

    @Bean
    AdminSettings adminSettings(JdbcTemplate jdbc, Json json, Settings settings, AdminAudit audit, Transactions transactions, Clock clock) {
        return new AdminSettings(jdbc, json, settings, audit, transactions, clock);
    }
}
