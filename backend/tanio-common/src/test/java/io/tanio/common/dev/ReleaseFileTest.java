package io.tanio.common.dev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReleaseFileTest {

    @TempDir
    Path repo;

    @Test
    void theReleaseHasEveryFileWithItsSumAndLinuxLineEnds() throws IOException {
        Path backend = fakeRepo();
        ReleaseFile release = new ReleaseFile(backend, 1_700_000_000L);
        Path file = release.make("1.2.3");
        assertThat(release.changeFiles()).containsExactly("db/lobby/changes/2026-12-23_guilds.sql");

        assertThat(file.getFileName().toString()).isEqualTo("tanio-1.2.3.tar.gz");
        Map<String, Item> items = read(file);
        assertThat(items.keySet()).contains("tanio-1.2.3/", "tanio-1.2.3/lib/", "tanio-1.2.3/lib/game-server.jar",
                "tanio-1.2.3/lib/restore-split.py", "tanio-1.2.3/bin/tanio", "tanio-1.2.3/systemd/tanio-game@.service",
                "tanio-1.2.3/systemd/nginx.service.d/tanio.conf", "tanio-1.2.3/nginx/tanio-routes.conf", "tanio-1.2.3/admin/index.html",
                "tanio-1.2.3/admin/js/main.js",
                "tanio-1.2.3/db/lobby/schema.sql", "tanio-1.2.3/db/lobby/changes/2026-12-23_guilds.sql", "tanio-1.2.3/VERSION",
                "tanio-1.2.3/SHA256SUMS");
        assertThat(items.get("tanio-1.2.3/bin/tanio").mode).isEqualTo(0755);
        assertThat(items.get("tanio-1.2.3/lib/").mode).isEqualTo(0755);
        assertThat(items.get("tanio-1.2.3/db/lobby/schema.sql").mode).isEqualTo(0644);
        assertThat(items.get("tanio-1.2.3/bin/tanio").text()).as("Windows line ends are gone").isEqualTo("#!/bin/sh\necho hi\n");
        assertThat(items.get("tanio-1.2.3/lib/player-service.jar").content).as("JARs stay as they are")
                .containsExactly(0x50, 0x4b, 0x0d, 0x0a, 0x00);
        assertThat(items.get("tanio-1.2.3/VERSION").text()).isEqualTo("1.2.3\n");

        String sums = items.get("tanio-1.2.3/SHA256SUMS").text();
        int files = 0;
        for (Map.Entry<String, Item> e : items.entrySet()) {
            String name = e.getKey().substring("tanio-1.2.3/".length());
            if (e.getValue().type == '0' && !name.equals("SHA256SUMS")) {
                assertThat(sums).contains(ReleaseFile.sha256(e.getValue().content) + "  " + name + "\n");
                files++;
            }
        }
        assertThat(sums.split("\n")).hasSize(files);
    }

    @Test
    void aMissingJarOrABadVersionStopsIt() throws IOException {
        Path backend = fakeRepo();
        assertThatThrownBy(() -> new ReleaseFile(backend, 0).make("1.0 beta")).hasMessageContaining("1 to 40 letters");
        Files.delete(backend.resolve("dist/lobby-service.jar"));
        assertThatThrownBy(() -> new ReleaseFile(backend, 0).make("1.0")).hasMessageContaining("lobby-service.jar is missing");
    }

    @Test
    void aTextFileWithABomOrNotInUtf8StopsIt() throws IOException {
        Path backend = fakeRepo();
        Path change = backend.resolve("lobby-service/db/changes/2026-12-23_guilds.sql");
        write(change, new byte[] {(byte) 0xef, (byte) 0xbb, (byte) 0xbf, 'S', 'E', 'L', 'E', 'C', 'T', ';', '\n'});
        assertThatThrownBy(() -> new ReleaseFile(backend, 0).make("1.0")).hasMessageContaining("starts with a BOM");
        write(change, "-- caf\u00e9\n".getBytes(StandardCharsets.ISO_8859_1));
        assertThatThrownBy(() -> new ReleaseFile(backend, 0).make("1.0")).hasMessageContaining("isn't saved as UTF-8");
    }

    private Path fakeRepo() throws IOException {
        Path backend = repo.resolve("backend");
        for (String jar : ReleaseFile.JARS) {
            write(backend.resolve("dist").resolve(jar), new byte[] {0x50, 0x4b, 0x0d, 0x0a, 0x00});
        }
        write(repo.resolve("deploy/bin/tanio"), "#!/bin/sh\r\necho hi\r\n".getBytes(StandardCharsets.UTF_8));
        write(repo.resolve("deploy/lib/restore-split.py"), "print(1)\n".getBytes(StandardCharsets.UTF_8));
        write(repo.resolve("deploy/systemd/tanio-game@.service"), "[Unit]\n".getBytes(StandardCharsets.UTF_8));
        write(repo.resolve("deploy/systemd/nginx.service.d/tanio.conf"), "[Service]\n".getBytes(StandardCharsets.UTF_8));
        write(repo.resolve("deploy/nginx/tanio-routes.conf"), "location / {}\n".getBytes(StandardCharsets.UTF_8));
        write(repo.resolve("deploy/admin/index.html"), "<!DOCTYPE html>\n".getBytes(StandardCharsets.UTF_8));
        write(repo.resolve("deploy/admin/js/main.js"), "// main\n".getBytes(StandardCharsets.UTF_8));
        for (String service : new String[] {"identity", "player", "ranking", "lobby"}) {
            Path db = backend.resolve(service + "-service/db");
            write(db.resolve("schema.sql"), "CREATE TABLE t (id INT);\n".getBytes(StandardCharsets.UTF_8));
            write(db.resolve("seed.sql"), "\n".getBytes(StandardCharsets.UTF_8));
        }
        write(backend.resolve("lobby-service/db/changes/2026-12-23_guilds.sql"), "ALTER TABLE t ADD KEY k (id);\n".getBytes(StandardCharsets.UTF_8));
        write(backend.resolve("lobby-service/db/changes/order.txt"), "2026-12-23_guilds.sql\n".getBytes(StandardCharsets.UTF_8));
        return backend;
    }

    private static void write(Path file, byte[] content) throws IOException {
        Files.createDirectories(file.getParent());
        Files.write(file, content);
    }

    /** A small ustar reader, so the test needs no tar program. */
    private static Map<String, Item> read(Path file) throws IOException {
        Map<String, Item> items = new LinkedHashMap<>();
        try (InputStream in = new GZIPInputStream(Files.newInputStream(file))) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0;) {
                all.write(buffer, 0, n);
            }
            byte[] tar = all.toByteArray();
            assertThat(tar.length % 512).isZero();
            int at = 0;
            while (tar[at] != 0) {
                long sum = 0;
                for (int i = 0; i < 512; i++) {
                    sum += i >= 148 && i < 156 ? ' ' : tar[at + i] & 0xff;
                }
                assertThat(Long.parseLong(text(tar, at + 148, 6), 8)).as("checksum").isEqualTo(sum);
                assertThat(text(tar, at + 257, 5)).isEqualTo("ustar");
                String name = text(tar, at, 100);
                int mode = Integer.parseInt(text(tar, at + 100, 7), 8);
                int size = Integer.parseInt(text(tar, at + 124, 11), 8);
                char type = (char) tar[at + 156];
                byte[] content = new byte[size];
                System.arraycopy(tar, at + 512, content, 0, size);
                items.put(name, new Item(type, mode, content));
                at += 512 + (size + 511) / 512 * 512;
            }
            assertThat(tar.length - at).as("two empty blocks at the end").isEqualTo(1024);
        }
        return items;
    }

    private static String text(byte[] tar, int from, int length) {
        int end = from;
        while (end < from + length && tar[end] != 0) {
            end++;
        }
        return new String(tar, from, end - from, StandardCharsets.UTF_8);
    }

    private static final class Item {
        final char type;
        final int mode;
        final byte[] content;

        Item(char type, int mode, byte[] content) {
            this.type = type;
            this.mode = mode;
            this.content = content;
        }

        String text() {
            return new String(content, StandardCharsets.UTF_8);
        }
    }
}
