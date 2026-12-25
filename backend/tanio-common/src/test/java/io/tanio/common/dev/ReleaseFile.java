package io.tanio.common.dev;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

/**
 * Makes the release file of docs/backend/operations.md §1: {@code backend/dist/tanio-<version>.tar.gz} with one folder
 * {@code tanio-<version>/}: lib/ (the five JARs and the restore helper), bin/tanio, systemd/, nginx/, db/&lt;service&gt;/ (schema,
 * seed, change files), VERSION and SHA256SUMS. "tanio deploy" on the server checks every file against SHA256SUMS. Written in Java,
 * so Eclipse on Windows makes the same file as env/release.sh; text files get Linux line ends.
 */
final class ReleaseFile {

    static final Pattern VERSION = Pattern.compile("[0-9A-Za-z._-]{1,40}");
    static final List<String> JARS = Arrays.asList("identity-service.jar", "player-service.jar", "ranking-service.jar", "lobby-service.jar",
            "game-server.jar");
    private static final List<String> SERVICES = Arrays.asList("identity", "player", "ranking", "lobby");
    private static final int BLOCK = 512;

    private final Path repo;
    private final Path backend;
    private final long mtime;
    private final List<String> changeFiles = new ArrayList<>();

    ReleaseFile(Path backend, long mtimeSeconds) {
        this.backend = backend;
        this.repo = backend.getParent();
        this.mtime = mtimeSeconds;
    }

    /** @return the file made */
    Path make(String version) throws IOException {
        if (!VERSION.matcher(version).matches()) {
            throw new IllegalArgumentException("A version is 1 to 40 letters, digits, '.', '_' or '-', for example 1.0.3");
        }
        Path dist = backend.resolve("dist");
        String top = "tanio-" + version + "/";
        Map<String, Entry> files = new TreeMap<>();
        for (String jar : JARS) {
            Path file = dist.resolve(jar);
            if (!Files.isRegularFile(file)) {
                throw new IllegalArgumentException(file + " is missing: run \"release build\" in Eclipse or env/build-all.sh first");
            }
            files.put("lib/" + jar, new Entry(Files.readAllBytes(file), 0644));
        }
        files.put("lib/restore-split.py", text(repo.resolve("deploy/lib/restore-split.py"), 0755));
        files.put("bin/tanio", text(repo.resolve("deploy/bin/tanio"), 0755));
        addFolder(files, repo.resolve("deploy/systemd"), "systemd/");
        addFolder(files, repo.resolve("deploy/nginx"), "nginx/");
        addFolder(files, repo.resolve("deploy/admin"), "admin/"); // the web admin page, served by nginx from the current release
        for (String service : SERVICES) {
            Path db = backend.resolve(service + "-service").resolve("db");
            files.put("db/" + service + "/schema.sql", text(db.resolve("schema.sql"), 0644));
            files.put("db/" + service + "/seed.sql", text(db.resolve("seed.sql"), 0644));
            DevTool.orderedChangeFiles(db.resolve("changes")); // a change file missing in order.txt would stop tanio deploy
            addFolder(files, db.resolve("changes"), "db/" + service + "/changes/");
        }
        files.keySet().stream().filter(name -> name.contains("/changes/") && name.endsWith(".sql")).forEach(changeFiles::add);
        files.put("VERSION", new Entry((version + "\n").getBytes(StandardCharsets.US_ASCII), 0644));
        StringBuilder sums = new StringBuilder();
        for (Map.Entry<String, Entry> e : files.entrySet()) {
            sums.append(sha256(e.getValue().content)).append("  ").append(e.getKey()).append('\n');
        }
        files.put("SHA256SUMS", new Entry(sums.toString().getBytes(StandardCharsets.US_ASCII), 0644));

        Path out = dist.resolve("tanio-" + version + ".tar.gz");
        Path part = dist.resolve("tanio-" + version + ".tar.gz.part");
        try (OutputStream gz = new GZIPOutputStream(Files.newOutputStream(part), 1 << 16)) {
            List<String> folders = new ArrayList<>();
            for (String name : files.keySet()) {
                for (int i = name.indexOf('/'); i >= 0; i = name.indexOf('/', i + 1)) {
                    String folder = name.substring(0, i + 1);
                    if (!folders.contains(folder)) {
                        folders.add(folder);
                    }
                }
            }
            writeHeader(gz, top, 0755, 0, '5');
            for (String folder : folders) {
                writeHeader(gz, top + folder, 0755, 0, '5');
            }
            for (Map.Entry<String, Entry> e : files.entrySet()) {
                byte[] content = e.getValue().content;
                writeHeader(gz, top + e.getKey(), e.getValue().mode, content.length, '0');
                gz.write(content);
                gz.write(new byte[(BLOCK - content.length % BLOCK) % BLOCK]);
            }
            gz.write(new byte[2 * BLOCK]);
        }
        Files.move(part, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return out;
    }

    /** The change files that the last {@link #make} packed, "db/&lt;service&gt;/changes/&lt;file&gt;": shown, so a draft is seen. */
    List<String> changeFiles() {
        return changeFiles;
    }

    static String sha256(byte[] content) {
        try {
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(content)) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Entry text(Path file, int mode) throws IOException {
        if (!Files.isRegularFile(file)) {
            throw new IllegalArgumentException(file + " is missing");
        }
        byte[] bytes = Files.readAllBytes(file);
        if (bytes.length >= 3 && (bytes[0] & 0xff) == 0xef && (bytes[1] & 0xff) == 0xbb && (bytes[2] & 0xff) == 0xbf) {
            throw new IllegalArgumentException(file + " starts with a BOM: save it as UTF-8 without BOM");
        }
        String content;
        try {
            content = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException(file + " isn't saved as UTF-8 (in Eclipse: right-click → Properties → Text file encoding)");
        }
        return new Entry(content.replace("\r\n", "\n").getBytes(StandardCharsets.UTF_8), mode);
    }

    /** All files below the folder, as text (units, nginx files, change files). */
    private static void addFolder(Map<String, Entry> files, Path folder, String prefix) throws IOException {
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(folder)) {
            for (Path file : walk.filter(Files::isRegularFile).sorted().collect(Collectors.toList())) {
                files.put(prefix + folder.relativize(file).toString().replace('\\', '/'), text(file, 0644));
            }
        }
    }

    /** A ustar header (POSIX.1-1988): every Linux tar reads it. */
    private void writeHeader(OutputStream out, String name, int mode, long size, char type) throws IOException {
        byte[] nameBytes = name.getBytes(StandardCharsets.UTF_8);
        if (nameBytes.length > 100) {
            throw new IllegalArgumentException("A path in the release is longer than 100 bytes: " + name);
        }
        ByteArrayOutputStream h = new ByteArrayOutputStream(BLOCK);
        field(h, nameBytes, 100);
        field(h, octal(mode, 7), 8);
        field(h, octal(0, 7), 8);
        field(h, octal(0, 7), 8);
        field(h, octal(size, 11), 12);
        field(h, octal(mtime, 11), 12);
        field(h, "        ".getBytes(StandardCharsets.US_ASCII), 8); // the checksum counts these as spaces
        h.write(type);
        field(h, new byte[0], 100);
        field(h, "ustar\u000000".getBytes(StandardCharsets.US_ASCII), 8);
        field(h, "root".getBytes(StandardCharsets.US_ASCII), 32);
        field(h, "root".getBytes(StandardCharsets.US_ASCII), 32);
        field(h, new byte[0], 8);
        field(h, new byte[0], 8);
        field(h, new byte[0], 155 + 12);
        byte[] header = h.toByteArray();
        long sum = 0;
        for (byte b : header) {
            sum += b & 0xff;
        }
        byte[] checksum = (String.format("%06o", sum) + "\u0000 ").getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(checksum, 0, header, 148, 8);
        out.write(header);
    }

    private static byte[] octal(long value, int digits) {
        return String.format("%0" + digits + "o", value).getBytes(StandardCharsets.US_ASCII);
    }

    private static void field(ByteArrayOutputStream h, byte[] value, int length) {
        h.write(value, 0, Math.min(value.length, length));
        for (int i = value.length; i < length; i++) {
            h.write(0);
        }
    }

    private static final class Entry {
        final byte[] content;
        final int mode;

        Entry(byte[] content, int mode) {
            this.content = content;
            this.mode = mode;
        }
    }
}
