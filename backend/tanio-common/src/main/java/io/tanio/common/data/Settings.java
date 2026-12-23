package io.tanio.common.data;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;

/** Reads the table "setting". A change in the table is seen after at most 60 seconds. */
public class Settings {

    private static final ObjectMapper JSON = new ObjectMapper();

    /** The names that the code asked for. They're checked every time the table is read. */
    private final Set<String> numbers = ConcurrentHashMap.newKeySet();
    private final Set<String> texts = ConcurrentHashMap.newKeySet();
    private final Set<String> lists = ConcurrentHashMap.newKeySet();
    private final Cached<Map<String, String>> values;

    public Settings(JdbcTemplate jdbc, Clock clock) {
        values = new Cached<>("setting", clock, () -> {
            Map<String, String> rows = readAll(jdbc);
            numbers.forEach(name -> number(rows, name));
            texts.forEach(name -> text(rows, name));
            lists.forEach(name -> list(rows, name));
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

    /** A text of the table, in the table as a JSON string: "1.0.0". Ask for it in the constructor, like a number. */
    public Supplier<String> text(String name) {
        text(values.get(), name);
        texts.add(name);
        return () -> text(values.get(), name);
    }

    /** A JSON list of texts of the table: ["18:00-23:00"]; [] is empty. Ask for it in the constructor, like a number. */
    public Supplier<List<String>> list(String name) {
        list(values.get(), name);
        lists.add(name);
        return () -> list(values.get(), name);
    }

    /** After a change by this instance. The other instances see it after at most 60 seconds. */
    public void readAgain() {
        values.readAgain();
    }

    private static int number(Map<String, String> rows, String name) {
        String value = value(rows, name);
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalStateException("Table setting: '" + name + "' must be a whole number, not " + value);
        }
    }

    private static String text(Map<String, String> rows, String name) {
        String value = value(rows, name);
        try {
            if (value.startsWith("\"")) {
                return JSON.readValue(value, String.class);
            }
        } catch (JsonProcessingException e) {
            // the message below says what is wrong
        }
        throw new IllegalStateException("Table setting: '" + name + "' must be a text in quotes, like \"1.0.0\", not " + value);
    }

    private static List<String> list(Map<String, String> rows, String name) {
        String value = value(rows, name);
        try {
            if (value.startsWith("[")) {
                return Collections.unmodifiableList(JSON.readValue(value, new TypeReference<List<String>>() { }));
            }
        } catch (JsonProcessingException e) {
            // the message below says what is wrong
        }
        throw new IllegalStateException("Table setting: '" + name + "' must be a list of texts, like [\"18:00-23:00\"], not " + value);
    }

    private static String value(Map<String, String> rows, String name) {
        String value = rows.get(name);
        if (value == null) {
            throw new IllegalStateException("Table setting has no row '" + name + "'. Was seed.sql loaded?");
        }
        return value;
    }

    private static Map<String, String> readAll(JdbcTemplate jdbc) {
        Map<String, String> result = new HashMap<>();
        jdbc.query("SELECT name, value FROM setting", rs -> {
            result.put(rs.getString(1), rs.getString(2));
        });
        return result;
    }
}
