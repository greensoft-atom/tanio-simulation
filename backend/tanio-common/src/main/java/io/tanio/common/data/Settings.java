package io.tanio.common.data;

import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;

/** Reads the table "setting". A change in the table is seen after at most 60 seconds. */
@RequiredArgsConstructor
public class Settings {

    private static final long CACHE_MILLIS = 60_000;

    private final JdbcTemplate jdbc;
    private volatile Map<String, String> values;
    private volatile long readAt;

    /** The setting as a number. A missing row is an error in the start data, so there's no silent default. */
    public int getInt(String name) {
        String value = all().get(name);
        if (value == null) {
            throw new IllegalStateException("Table setting has no row '" + name + "'");
        }
        return Integer.parseInt(value);
    }

    private Map<String, String> all() {
        Map<String, String> result = values;
        if (result == null || System.currentTimeMillis() - readAt > CACHE_MILLIS) {
            Map<String, String> fresh = new HashMap<>();
            jdbc.query("SELECT name, value FROM setting", rs -> {
                fresh.put(rs.getString(1), rs.getString(2));
            });
            result = fresh;
            values = fresh;
            readAt = System.currentTimeMillis();
        }
        return result;
    }
}
