package io.tanio.identity;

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
import org.springframework.test.context.DynamicPropertyRegistry;

/**
 * An own database for the automatic tests, made new from schema.sql and seed.sql at every start. The dev database
 * isn't touched. MySQL is found with backend/local/tanio.properties; if it isn't running, these tests are skipped.
 */
public final class TestDatabase {

    private static final String NAME = "tanio_test_identity";

    private TestDatabase() {
    }

    /** For @EnabledIf. */
    public static boolean isAvailable() {
        try (Connection ignored = connect()) {
            return true;
        } catch (Exception e) {
            System.out.println("SKIPPED: the tests with a database need MySQL and backend/local/tanio.properties: " + e.getMessage());
            return false;
        }
    }

    static void createFor(DynamicPropertyRegistry settings) throws Exception {
        try (Connection db = connect(); Statement sql = db.createStatement()) {
            sql.execute("DROP DATABASE IF EXISTS " + NAME);
            sql.execute("CREATE DATABASE " + NAME + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
            db.setCatalog(NAME);
            for (String file : new String[] {"db/schema.sql", "db/seed.sql"}) {
                ScriptUtils.executeSqlScript(db, new EncodedResource(new FileSystemResource(file), StandardCharsets.UTF_8));
            }
        }
        settings.add("spring.datasource.url", () -> "jdbc:mysql://" + settings().getProperty("tanio.db.host") + "/" + NAME
                + "?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true");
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
        } catch (java.io.IOException e) {
            throw new IllegalStateException(file.toAbsolutePath().normalize() + " can't be read. Run setup first");
        }
        return result;
    }
}
