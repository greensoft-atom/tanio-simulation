package io.tanio.common.config;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminSettings;
import io.tanio.common.admin.AdminSettingsController;
import io.tanio.common.admin.SettingCheck;
import io.tanio.common.data.Json;
import io.tanio.common.data.Settings;
import io.tanio.common.data.Transactions;
import java.time.Clock;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Every service with a table "setting" imports this, together with {@link TanioData}: identity, player, lobby, ranking. */
@Configuration
@Import(AdminSettingsController.class)
public class TanioSettings {

    @Bean
    Settings settings(JdbcTemplate jdbc, Clock clock) {
        return new Settings(jdbc, clock);
    }

    @Bean
    AdminSettings adminSettings(JdbcTemplate jdbc, Json json, Settings settings, AdminAudit audit, Transactions transactions, Clock clock,
            ObjectProvider<SettingCheck> checks) {
        return new AdminSettings(jdbc, json, settings, audit, transactions, clock, checks.orderedStream().collect(Collectors.toList()));
    }
}
