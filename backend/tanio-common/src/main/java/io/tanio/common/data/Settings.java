package io.tanio.common.data;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;

/** Reads the table "setting". A change in the table is seen after at most 60 seconds. */
public class Settings {

    private final Cached<Map<String, String>> values;

    public Settings(JdbcTemplate jdbc, Clock clock) {
        values = new Cached<>("setting", clock, () -> readAll(jdbc));
    }

    /** The setting as a number. A missing row is an error in the start data, so there's no silent default. */
    public int getInt(String name) {
        String value = values.get().get(name);
        if (value == null) {
            throw new IllegalStateException("Table setting has no row '" + name + "'");
        }
        return Integer.parseInt(value);
    }

    /** After a change by this instance. The other instances see it after at most 60 seconds. */
    public void readAgain() {
        values.readAgain();
    }

    private static Map<String, String> readAll(JdbcTemplate jdbc) {
        Map<String, String> result = new HashMap<>();
        jdbc.query("SELECT name, value FROM setting", rs -> {
            result.put(rs.getString(1), rs.getString(2));
        });
        return result;
    }
}
