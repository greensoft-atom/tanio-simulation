package io.tanio.test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * An own database for the automatic tests, made new from schema.sql and seed.sql at every start. The dev database
 * isn't touched. MySQL is found with backend/local/tanio.properties; if it isn't running, these tests are skipped.
 * Tests always run in the folder of their service, for example backend/player-service.
 */
public final class TestDatabase {

    private TestDatabase() {
    }

    /** For {@link NeedsMySql}. */
    public static boolean isAvailable() {
        try (Connection ignored = connect()) {
            return true;
        } catch (Exception e) {
            System.out.println("SKIPPED: the tests with a database need MySQL and backend/local/tanio.properties: " + e.getMessage());
            return false;
        }
    }

    /** @return the name, for example tanio_test_player */
    public static String create() throws SQLException {
        return create("");
    }

    /**
     * @param suffix for a test class with its own Spring context (a real port, for example): its own database, so it doesn't drop
     *        the one of the other tests, whose context stays open
     * @return the name, for example tanio_test_lobby_socket
     */
    public static String create(String suffix) throws SQLException {
        String service = Paths.get("").toAbsolutePath().getFileName().toString().replace("-service", "");
        String name = "tanio_test_" + service + suffix;
        try (Connection db = connect(); Statement sql = db.createStatement()) {
            sql.execute("DROP DATABASE IF EXISTS " + name);
            sql.execute("CREATE DATABASE " + name + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
            db.setCatalog(name);
            for (String file : new String[] {"db/schema.sql", "db/seed.sql"}) {
                ScriptUtils.executeSqlScript(db, new EncodedResource(new FileSystemResource(file), StandardCharsets.UTF_8));
            }
        }
        return name;
    }

    private static Connection connect() throws SQLException {
        Properties settings = settings();
        return DriverManager.getConnection("jdbc:mysql://" + settings.getProperty("tanio.db.host")
                + "/?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true",
                settings.getProperty("tanio.db.user"), settings.getProperty("tanio.db.password"));
    }

    private static Properties settings() {
        String folder = System.getenv("TANIO_CONFIG_DIR");
        Path file = Paths.get(folder == null ? "../local" : folder, "tanio.properties");
        Properties result = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            result.load(in);
        } catch (IOException e) {
            throw new IllegalStateException(file.toAbsolutePath().normalize() + " can't be read. Run setup first");
        }
        return result;
    }
}
