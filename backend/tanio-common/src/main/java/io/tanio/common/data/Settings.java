package io.tanio.common.data;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;
import org.springframework.jdbc.core.JdbcTemplate;

/** Reads the table "setting". A change in the table is seen after at most 60 seconds. */
public class Settings {

    /** The names that the code asked for. They're checked every time the table is read. */
    private final Set<String> numbers = ConcurrentHashMap.newKeySet();
    private final Cached<Map<String, String>> values;

    public Settings(JdbcTemplate jdbc, Clock clock) {
        values = new Cached<>("setting", clock, () -> {
            Map<String, String> rows = readAll(jdbc);
            numbers.forEach(name -> number(rows, name));
            return rows;
        });
    }

    /**
     * A whole number of the table. Ask for it in the constructor of your service: if the row is missing, the service
     * doesn't start. So we notice the mistake and not a player.
     *
     * @return gives the value of this moment, because an admin can change it
     */
    public IntSupplier number(String name) {
        number(values.get(), name);
        numbers.add(name);
        return () -> number(values.get(), name);
    }

    /** After a change by this instance. The other instances see it after at most 60 seconds. */
    public void readAgain() {
        values.readAgain();
    }

    private static int number(Map<String, String> rows, String name) {
        String value = rows.get(name);
        if (value == null) {
            throw new IllegalStateException("Table setting has no row '" + name + "'. Was seed.sql loaded?");
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Table setting: '" + name + "' must be a whole number, not " + value);
        }
    }

    private static Map<String, String> readAll(JdbcTemplate jdbc) {
        Map<String, String> result = new HashMap<>();
        jdbc.query("SELECT name, value FROM setting", rs -> {
            result.put(rs.getString(1), rs.getString(2));
        });
        return result;
    }
}
