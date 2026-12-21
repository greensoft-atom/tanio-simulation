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

    @Getter
    @Setter
    public static class Rule {
        private String table;
        /** The column with the time. It needs an index, otherwise every step reads the whole table. */
        private String time;
        private int days;
        /** A second condition, or empty. */
        private String only;
    }
}
