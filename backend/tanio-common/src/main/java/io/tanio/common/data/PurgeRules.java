package io.tanio.common.data;

import java.util.Map;
import java.util.TreeMap;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Which old rows are deleted: "tanio.purge.rules" in tanio-common.yml and in the application.yml of each service. */
@Getter
@Setter
@ConfigurationProperties("tanio.purge")
public class PurgeRules {

    private Map<String, Rule> rules = new TreeMap<>();

    /** After so many days the first rows of this table may be gone. 0 = no rule, nothing is deleted. */
    public int shortestDays(String table) {
        return rules.values().stream().filter(rule -> rule.getTable().equals(table)).mapToInt(Rule::getDays).min().orElse(0);
    }

    @Getter
    @Setter
    public static class Rule {
        private String table;
        /** The column with the time. It needs an index, otherwise every step reads the whole table. */
        private String time;
        private int days;
        /** A second condition, or empty. */
        private String only;
        /**
         * The time column holds a day as text, 2027-01-04 (player_quest.period_key): it is compared with the day in UTC, and only
         * values that begin with a digit can be deleted, so other marks ("-" for overall quests) stay.
         */
        private boolean dayText;
        /** Rows per statement, each with its own commit; fewer where a row takes others with it (ON DELETE CASCADE). */
        private int rows = 1_000;
    }
}
