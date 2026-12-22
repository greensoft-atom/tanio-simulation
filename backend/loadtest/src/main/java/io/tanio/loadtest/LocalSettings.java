package io.tanio.loadtest;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/** What the test needs of tanio.properties: the dev database and the token of /internal/**. Never printed. */
final class LocalSettings {

    /** The same as tanio.db.params of the services (tanio-common.yml). */
    private static final String DB_PARAMS = "sslMode=PREFERRED&connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true";

    private final String dbHost;
    private final String dbUser;
    private final String dbPassword;
    private final String internalToken;

    private LocalSettings(Properties p) {
        dbHost = required(p, "tanio.db.host");
        dbUser = required(p, "tanio.db.user");
        dbPassword = required(p, "tanio.db.password");
        internalToken = required(p, "tanio.internal-token");
    }

    static LocalSettings read(Path file) throws IOException {
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
        }
        return new LocalSettings(p);
    }

    Connection connect(String schema) throws SQLException {
        return DriverManager.getConnection("jdbc:mysql://" + dbHost + "/" + schema + "?" + DB_PARAMS, dbUser, dbPassword);
    }

    String internalToken() {
        return internalToken;
    }

    private static String required(Properties p, String name) {
        String value = p.getProperty(name);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException(name + " is missing in tanio.properties. Run env/db.sh setup");
        }
        return value.trim();
    }
}
