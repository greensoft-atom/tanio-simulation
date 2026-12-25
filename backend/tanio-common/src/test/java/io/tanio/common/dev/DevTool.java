package io.tanio.common.dev;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Helper for the developer, the same on Windows and Linux. It lies in src/test, so it's never part of a release.
 *
 * <pre>
 *   setup                     creates backend/local with the settings of this computer and the login keys
 *   db-reset &lt;service|all&gt;    deletes the dev database and creates it again from schema.sql and seed.sql
 *   db-apply &lt;service&gt; &lt;file&gt; runs one file of backend/&lt;service&gt;-service/db/changes and keeps the data
 *   db-check &lt;service|all&gt;    compares the dev database with schema.sql and lists change files that weren't applied
 *   db-check &lt;service&gt; &lt;dump&gt; the same for another database, for example production: docs/backend/database.md 3.2
 *   release &lt;version&gt;         makes backend/dist/tanio-&lt;version&gt;.tar.gz from the built JARs (docs/backend/operations.md 1)
 * </pre>
 */
public final class DevTool {

    /** Service → its database. */
    static final Map<String, String> SCHEMAS = new LinkedHashMap<>();

    static {
        SCHEMAS.put("identity", "tanio_identity");
        SCHEMAS.put("player", "tanio_player");
        SCHEMAS.put("ranking", "tanio_ranking");
        SCHEMAS.put("lobby", "tanio_social");
    }

    /** Exists only for a moment during db-check. */
    private static final String HELPER = "tanio_check";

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
            for (String service : servicesOf(args[1])) {
                reset(service);
            }
        } else if (command.equals("db-apply") && args.length == 3) {
            apply(args[1], Paths.get(args[2]));
        } else if (command.equals("db-check") && (args.length == 2 || args.length == 3)) {
            int problems = 0;
            for (String service : args.length == 3 ? Collections.singleton(args[1]) : servicesOf(args[1])) {
                problems += check(service, args.length == 3 ? Paths.get(args[2]) : null);
            }
            if (problems > 0) {
                throw new Problem(problems + (problems == 1 ? " difference" : " differences") + ", see above");
            }
        } else if (command.equals("release") && args.length == 2) {
            release(args[1]);
        } else {
            throw new Problem("Use one of: setup | db-reset <service|all> | db-apply <service> <file> | db-check <service|all> [dump file]"
                    + " | release <version>"
                    + "\nServices: " + SCHEMAS.keySet());
        }
    }

    private static Collection<String> servicesOf(String argument) {
        return argument.equals("all") ? SCHEMAS.keySet() : Collections.singleton(argument);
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
        addIfMissing("tanio.internal-token", randomSecret(), "The secret for calls between our own services. The same value for all of them.");
        addIfMissing("tanio.environment", "dev", "dev or production. Only dev allows test payments without money.");
        addIfMissing("tanio.payment.gateway", "stub", "Test payments: every order is paid at once, without money (economy-and-shop.md 3).");
        addIfMissing("tanio.payment.callback-secret", randomSecret(), "The secret that signs the messages of the payment API.");
        addIfMissing("tanio.game.ticket-secret", randomSecret(),
                "The secret that signs join tickets. The same value in lobby-service and every game-server.");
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

    /** New settings of a newer version are added to an older file. What is there already stays as it is. */
    private void addIfMissing(String name, String value, String comment) throws IOException {
        if (!settings().containsKey(name)) {
            Files.write(settingsFile, ("\n# " + comment + "\n" + name + "=" + value + "\n").getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.APPEND);
            System.out.println("Added " + name + " to " + settingsFile);
        }
    }

    private static String randomSecret() {
        return new BigInteger(256, new SecureRandom()).toString(36);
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

    // ---------------------------------------------------------------- release

    private void release(String version) throws IOException {
        ReleaseFile release = new ReleaseFile(backend, java.time.Instant.now().getEpochSecond());
        Path file;
        try {
            file = release.make(version);
        } catch (IllegalArgumentException e) {
            throw new Problem(e.getMessage());
        }
        System.out.println("Change files in it (deploy applies those that a database doesn't have yet):");
        release.changeFiles().forEach(name -> System.out.println("  " + name));
        System.out.println("Made " + file + " (" + Files.size(file) / 1_000_000 + " MB)");
        System.out.println("SHA-256 " + ReleaseFile.sha256(Files.readAllBytes(file)) + ": compare it on the server with sha256sum after the copy");
        System.out.println("On the server: sudo tanio deploy " + file.getFileName() + "   (docs/backend/operations.md)");
    }

    // ---------------------------------------------------------------- database

    private void reset(String service) throws IOException, SQLException {
        String schema = schemaOf(service);
        onlyOnThisComputer("db-reset deletes all data");
        try (Connection db = connect("")) {
            createEmpty(db, schema);
            runFile(db, dbFolder(service).resolve("schema.sql"));
            runFile(db, dbFolder(service).resolve("seed.sql"));
            for (String file : changeFiles(service)) {
                noteApplied(db, file); // schema.sql contains these changes already
            }
            System.out.println(schema + ": created with " + countTables(db, schema) + " tables");
        }
    }

    private void apply(String service, Path file) throws IOException, SQLException {
        String schema = schemaOf(service);
        String name = file.getFileName().toString();
        Path path = Files.exists(file) ? file : dbFolder(service).resolve("changes").resolve(name);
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
            noteApplied(db, name);
            System.out.println(schema + ": applied " + name);
        }
    }

    /**
     * Finds what the start of a service doesn't find: missing indexes, wrong lengths, NOT NULL, forgotten change files.
     * schema.sql is loaded into an empty helper database, and then both structures are compared.
     *
     * @param dump the structure of another database as a file, or null for the dev database
     * @return the number of differences
     */
    private int check(String service, Path dump) throws IOException, SQLException {
        String schema = schemaOf(service);
        onlyOnThisComputer("db-check creates a helper database");
        Map<String, String> wanted;
        Map<String, String> found;
        Set<String> applied;
        try (Connection db = connect("")) {
            try {
                createEmpty(db, HELPER);
                runFile(db, dbFolder(service).resolve("schema.sql"));
                wanted = SchemaCheck.read(db, HELPER);
                if (dump != null) {
                    createEmpty(db, HELPER);
                    loadDump(db, dump);
                    schema = HELPER;
                }
                found = SchemaCheck.read(db, schema);
                if (found.isEmpty()) {
                    throw new Problem(dump == null ? schema + " doesn't exist. Run db-reset " + service : dump + " contains no tables");
                }
                applied = found.containsKey("schema_change") ? appliedFiles(db, schema) : Collections.emptySet();
            } finally {
                execute(db, "DROP DATABASE IF EXISTS " + HELPER);
            }
        }
        List<String> result = SchemaCheck.differences(wanted, found);
        for (String file : changeFiles(service)) {
            if (!applied.contains(file)) {
                result.add("changes/" + file + ": not applied yet");
            }
        }
        String name = dump == null ? schemaOf(service) : dump.toString();
        System.out.println(name + (result.isEmpty() ? ": OK, the same as schema.sql" : ":"));
        for (String line : result) {
            System.out.println("  - " + line);
        }
        return result.size();
    }

    /** Runs only the lines that create tables and the list of applied files, so a dump can never touch another database. */
    private void loadDump(Connection db, Path dump) throws IOException, SQLException {
        execute(db, "SET FOREIGN_KEY_CHECKS = 0"); // a dump lists the tables in the order of the alphabet
        for (SqlScript.Statement statement : SqlScript.split(readUtf8(dump))) {
            if (statement.getSql().startsWith("CREATE TABLE `") || statement.getSql().startsWith("INSERT INTO `schema_change`")) {
                execute(db, statement.getSql());
            }
        }
    }

    private static void createEmpty(Connection db, String schema) throws SQLException {
        execute(db, "DROP DATABASE IF EXISTS " + schema);
        execute(db, "CREATE DATABASE " + schema + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        db.setCatalog(schema);
    }

    private static void noteApplied(Connection db, String file) throws SQLException {
        try (PreparedStatement note = db.prepareStatement("INSERT INTO schema_change (file_name) VALUES (?)")) {
            note.setString(1, file);
            note.executeUpdate();
        }
    }

    private static Set<String> appliedFiles(Connection db, String schema) throws SQLException {
        Set<String> result = new TreeSet<>();
        try (java.sql.Statement query = db.createStatement();
                ResultSet rs = query.executeQuery("SELECT file_name FROM " + schema + ".schema_change")) {
            while (rs.next()) {
                result.add(rs.getString(1));
            }
        }
        return result;
    }

    /** The names of all change files of a service, in the order of their order.txt. */
    private List<String> changeFiles(String service) throws IOException {
        return orderedChangeFiles(dbFolder(service).resolve("changes"));
    }

    /**
     * The change files of a folder in the order of its order.txt (database.md §3), as tanio deploy applies them: files of one day can't
     * rely on their names. Every .sql file is listed once, and every listed file is there. A line is empty, a comment that begins with #
     * (in its first column), or exactly one file name: the same rules as ordered_changes of deploy/bin/tanio.
     *
     * @throws IllegalStateException what is wrong
     */
    static List<String> orderedChangeFiles(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            return Collections.emptyList();
        }
        Path order = folder.resolve("order.txt");
        if (!Files.isRegularFile(order)) {
            throw new IllegalStateException(order + " is missing");
        }
        List<String> listed = new ArrayList<>();
        for (String name : Files.readAllLines(order, StandardCharsets.UTF_8)) {
            if (name.trim().isEmpty() || name.startsWith("#")) {
                continue;
            }
            if (!name.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}_[A-Za-z0-9_-]+\\.sql")) {
                throw new IllegalStateException("a line of " + order + " isn't one change file name: '" + name + "'");
            }
            if (!Files.isRegularFile(folder.resolve(name))) {
                throw new IllegalStateException(order + " names " + name + ", which isn't there");
            }
            if (listed.contains(name)) {
                throw new IllegalStateException(order + " lists " + name + " twice");
            }
            listed.add(name);
        }
        try (Stream<Path> files = Files.list(folder)) {
            for (String name : files.map(f -> f.getFileName().toString()).filter(f -> f.endsWith(".sql")).sorted()
                    .collect(Collectors.toList())) {
                if (!listed.contains(name)) {
                    throw new IllegalStateException("The change file " + name + " isn't in " + order + ": add it at the end");
                }
            }
        }
        return listed;
    }

    private Path dbFolder(String service) {
        return backend.resolve(service + "-service").resolve("db");
    }

    private void onlyOnThisComputer(String reason) throws IOException {
        String host = settings().getProperty("tanio.db.host", "");
        if (!host.matches("(127\\.0\\.0\\.1|localhost)(:\\d+)?")) {
            throw new Problem(reason + ", so it works only for MySQL on this computer, not for " + host);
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

    static Path findBackend() {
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
