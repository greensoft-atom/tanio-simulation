package io.tanio.common.dev;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Helper for the developer, the same on Windows and Linux. It lies in src/test, so it's never part of a release.
 *
 * <pre>
 *   setup                     creates backend/local with the settings of this computer and the login keys
 *   db-reset &lt;service|all&gt;    deletes the dev database and creates it again from schema.sql and seed.sql
 *   db-apply &lt;service&gt; &lt;file&gt; runs one file of backend/&lt;service&gt;-service/db/changes and keeps the data
 * </pre>
 */
public final class DevTool {

    private static final Map<String, String> SCHEMAS = new LinkedHashMap<>();

    static {
        SCHEMAS.put("identity", "tanio_identity");
        SCHEMAS.put("player", "tanio_player");
        SCHEMAS.put("ranking", "tanio_ranking");
        SCHEMAS.put("lobby", "tanio_social");
    }

    private final Path backend = findBackend();
    private final Path local = backend.resolve("local");
    private final Path settingsFile = local.resolve("tanio.properties");

    public static void main(String[] args) {
        try {
            new DevTool().run(args);
        } catch (Problem e) {
            System.err.println("\nPROBLEM: " + e.getMessage());
            System.exit(1);
        } catch (Exception e) {
            e.printStackTrace();
            System.exit(1);
        }
    }

    private void run(String[] args) throws Exception {
        String command = args.length == 0 ? "" : args[0];
        if (command.equals("setup")) {
            setup();
        } else if (command.equals("db-reset") && args.length == 2) {
            if (args[1].equals("all")) {
                for (String service : SCHEMAS.keySet()) {
                    reset(service);
                }
            } else {
                reset(args[1]);
            }
        } else if (command.equals("db-apply") && args.length == 3) {
            apply(args[1], Paths.get(args[2]));
        } else {
            throw new Problem("Use one of: setup | db-reset <identity|player|ranking|lobby|all> | db-apply <service> <file>");
        }
    }

    // ---------------------------------------------------------------- setup

    private void setup() throws IOException, GeneralSecurityException {
        Files.createDirectories(local);
        if (!Files.exists(settingsFile)) {
            Files.write(settingsFile, ("# Settings of this computer. This folder is never in Git.\n"
                    + "# The MySQL user must be allowed to create databases (root is fine on your own PC).\n"
                    + "tanio.db.host=127.0.0.1:3306\n"
                    + "tanio.db.user=root\n"
                    + "tanio.db.password=\n"
                    + "\n"
                    + "# Swagger page of every service, for example http://localhost:8110/swagger-ui.html\n"
                    + "tanio.swagger=true\n").getBytes(StandardCharsets.UTF_8));
            onlyForMe(settingsFile);
            System.out.println("Created " + settingsFile);
        }
        Path privateKey = local.resolve("jwt-private.pem");
        Path publicKey = local.resolve("jwt-public.pem");
        if (!Files.exists(privateKey) || !Files.exists(publicKey)) {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair keys = generator.generateKeyPair();
            writePem(privateKey, "PRIVATE KEY", keys.getPrivate().getEncoded());
            onlyForMe(privateKey);
            writePem(publicKey, "PUBLIC KEY", keys.getPublic().getEncoded());
            System.out.println("Created the login keys in " + local);
        }
        try (Connection db = connect("")) {
            System.out.println("MySQL " + db.getMetaData().getDatabaseProductVersion() + " answers. Next step: db-reset all");
        } catch (SQLException e) {
            throw new Problem("MySQL doesn't accept the login: " + e.getMessage()
                    + "\nOpen " + settingsFile + ", enter user and password, save it and run setup again.");
        }
    }

    private static void writePem(Path file, String type, byte[] key) throws IOException {
        String text = Base64.getMimeEncoder(64, new byte[] {'\n'}).encodeToString(key);
        Files.write(file, ("-----BEGIN " + type + "-----\n" + text + "\n-----END " + type + "-----\n")
                .getBytes(StandardCharsets.US_ASCII));
    }

    private static void onlyForMe(Path file) throws IOException {
        if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        }
    }

    // ---------------------------------------------------------------- database

    private void reset(String service) throws IOException, SQLException {
        String schema = schemaOf(service);
        String host = settings().getProperty("tanio.db.host", "");
        if (!host.matches("(127\\.0\\.0\\.1|localhost)(:\\d+)?")) {
            throw new Problem("db-reset deletes all data, so it works only for MySQL on this computer, not for " + host);
        }
        Path folder = backend.resolve(service + "-service").resolve("db");
        try (Connection db = connect("")) {
            execute(db, "DROP DATABASE IF EXISTS " + schema);
            execute(db, "CREATE DATABASE " + schema + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
            db.setCatalog(schema);
            runFile(db, folder.resolve("schema.sql"));
            runFile(db, folder.resolve("seed.sql"));
            System.out.println(schema + ": created with " + countTables(db, schema) + " tables");
        }
    }

    private void apply(String service, Path file) throws IOException, SQLException {
        String schema = schemaOf(service);
        String name = file.getFileName().toString();
        Path path = Files.exists(file) ? file : backend.resolve(service + "-service").resolve("db/changes").resolve(name);
        try (Connection db = connect(schema)) {
            try (PreparedStatement done = db.prepareStatement("SELECT applied_at FROM schema_change WHERE file_name = ?")) {
                done.setString(1, name);
                try (ResultSet rs = done.executeQuery()) {
                    if (rs.next()) {
                        throw new Problem(name + " was already applied to " + schema + " at " + rs.getString(1));
                    }
                }
            }
            runFile(db, path);
            try (PreparedStatement note = db.prepareStatement("INSERT INTO schema_change (file_name) VALUES (?)")) {
                note.setString(1, name);
                note.executeUpdate();
            }
            System.out.println(schema + ": applied " + name);
        }
    }

    private void runFile(Connection db, Path file) throws IOException {
        for (SqlScript.Statement statement : SqlScript.split(readUtf8(file))) {
            try {
                execute(db, statement.getSql());
            } catch (SQLException e) {
                throw new Problem(backend.relativize(file.toAbsolutePath().normalize()) + ", line "
                        + lineOf(e, statement) + ": " + e.getMessage());
            }
        }
    }

    /** MySQL counts lines inside the statement ("... at line 6"). This is the line in the file. */
    private static int lineOf(SQLException e, SqlScript.Statement statement) {
        Matcher inside = Pattern.compile("at line (\\d+)$").matcher(String.valueOf(e.getMessage()));
        return inside.find() ? statement.getLine() + Integer.parseInt(inside.group(1)) - 1 : statement.getLine();
    }

    private static void execute(Connection db, String sql) throws SQLException {
        try (java.sql.Statement statement = db.createStatement()) {
            statement.execute(sql);
        }
    }

    private static int countTables(Connection db, String schema) throws SQLException {
        try (PreparedStatement query = db.prepareStatement(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = ?")) {
            query.setString(1, schema);
            try (ResultSet rs = query.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private Connection connect(String schema) throws IOException, SQLException {
        Properties settings = settings();
        return DriverManager.getConnection(
                "jdbc:mysql://" + settings.getProperty("tanio.db.host") + "/" + schema
                        + "?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true",
                settings.getProperty("tanio.db.user"), settings.getProperty("tanio.db.password"));
    }

    // ---------------------------------------------------------------- small helpers

    private static String schemaOf(String service) {
        String schema = SCHEMAS.get(service);
        if (schema == null) {
            throw new Problem("Unknown service '" + service + "'. Use one of " + SCHEMAS.keySet());
        }
        return schema;
    }

    private Properties settings() throws IOException {
        if (!Files.exists(settingsFile)) {
            throw new Problem(settingsFile + " is missing. Run setup first.");
        }
        Properties result = new Properties();
        try (InputStream in = Files.newInputStream(settingsFile)) {
            result.load(in);
        }
        return result;
    }

    /** Refuses a file that was saved with a Windows encoding, because it would put broken text into the database. */
    private static String readUtf8(Path file) throws IOException {
        if (!Files.exists(file)) {
            throw new Problem("File not found: " + file);
        }
        try {
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(Files.readAllBytes(file))).toString();
        } catch (CharacterCodingException e) {
            throw new Problem(file + " isn't saved as UTF-8. In Eclipse: File > Properties > Text file encoding > UTF-8");
        }
    }

    private static Path findBackend() {
        for (Path p = Paths.get("").toAbsolutePath(); p != null; p = p.getParent()) {
            if (Files.isDirectory(p.resolve("tanio-common"))) {
                return p;
            }
            if (Files.isDirectory(p.resolve("backend").resolve("tanio-common"))) {
                return p.resolve("backend");
            }
        }
        throw new Problem("Start this tool inside the folder backend");
    }

    /** A problem that the developer can solve. Shown without a stack trace. */
    private static final class Problem extends RuntimeException {
        Problem(String message) {
            super(message);
        }
    }
}
