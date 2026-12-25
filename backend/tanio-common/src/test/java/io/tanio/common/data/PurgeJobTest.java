package io.tanio.common.data;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

/** The steps of the nightly purge (database.md §7, D192): a commit after every step of the rule's rows, 1,000 unless it says less. */
class PurgeJobTest {

    /** 120 old rows; each DELETE removes up to its LIMIT of them. */
    private final List<String> statements = new ArrayList<>();
    private int left = 120;

    private final JdbcTemplate jdbc = new JdbcTemplate() {
        @Override
        public int update(String sql, Object... args) {
            statements.add(sql);
            int limit = Integer.parseInt(sql.substring(sql.lastIndexOf(' ') + 1));
            int deleted = Math.min(limit, left);
            left -= deleted;
            return deleted;
        }
    };

    @Test
    void aRuleDeletesInStepsOfItsRows() {
        PurgeRules rules = new PurgeRules();
        rules.getRules().put("matches", rule(40));
        PurgeJob job = new PurgeJob(rules, jdbc, null, Clock.fixed(Instant.parse("2027-01-04T04:00:00Z"), ZoneOffset.UTC));

        assertThat(job.purgeAll()).isEqualTo("Deleted rows: matches 120");
        assertThat(statements).as("40, 40, 40, then 0").hasSize(4).allMatch(sql -> sql.endsWith(" LIMIT 40"));
        assertThat(statements.get(0)).startsWith("DELETE FROM match_result WHERE ended_at < ?");

        statements.clear();
        left = 1_500;
        rules.getRules().put("matches", rule(null));
        rules.getRules().put("zero", rule(0));
        assertThat(job.purgeAll()).as("a wrong rule fails alone").isEqualTo("FAILED: [zero]. Deleted rows: matches 1500");
        assertThat(statements).as("the default").hasSize(2).allMatch(sql -> sql.endsWith(" LIMIT 1000"));
    }

    /** @param rows null: the default */
    private static PurgeRules.Rule rule(Integer rows) {
        PurgeRules.Rule rule = new PurgeRules.Rule();
        rule.setTable("match_result");
        rule.setTime("ended_at");
        rule.setDays(35);
        if (rows != null) {
            rule.setRows(rows);
        }
        return rule;
    }
}
