package io.tanio.common.dev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Every change file is in its order.txt, which tanio deploy follows (database.md §3, D191): files of one day can't rely on their
 * names, as 2026-12-23_contest_entry_order.sql needs 2026-12-23_contests.sql first.
 */
class ChangeOrderTest {

    private static final Path BACKEND = DevTool.findBackend();
    private static final List<String> SERVICES = Arrays.asList("identity", "player", "ranking", "lobby");

    @TempDir
    Path folder;

    @Test
    void everyChangeFileOfTheServicesIsInItsOrder() throws IOException {
        for (String service : SERVICES) {
            List<String> files = DevTool.orderedChangeFiles(BACKEND.resolve(service + "-service/db/changes"));
            assertThat(files).as(service).isNotEmpty();
        }
        List<String> lobby = DevTool.orderedChangeFiles(BACKEND.resolve("lobby-service/db/changes"));
        assertThat(lobby.indexOf("2026-12-23_contests.sql")).isLessThan(lobby.indexOf("2026-12-23_contest_entry_order.sql"));
        assertThat(lobby.indexOf("2026-12-23_tournaments.sql")).isLessThan(lobby.indexOf("2026-12-23_guild_tournament_index.sql"));
        List<String> ranking = DevTool.orderedChangeFiles(BACKEND.resolve("ranking-service/db/changes"));
        assertThat(ranking.indexOf("2026-12-23_matches.sql")).isLessThan(ranking.indexOf("2026-12-23_match_players.sql"));
    }

    @Test
    void aFileThatIsntListedOrIsListedTwiceOrIsMissingIsRefused() throws IOException {
        Files.write(folder.resolve("2026-12-30_b.sql"), new byte[0]);
        Files.write(folder.resolve("2026-12-30_a.sql"), new byte[0]);
        order("# comment", "2026-12-30_b.sql", "", "2026-12-30_a.sql");
        assertThat(DevTool.orderedChangeFiles(folder)).containsExactly("2026-12-30_b.sql", "2026-12-30_a.sql");

        Files.write(folder.resolve("2026-12-31_c.sql"), new byte[0]);
        assertThatThrownBy(() -> DevTool.orderedChangeFiles(folder)).hasMessageContaining("2026-12-31_c.sql isn't in");
        order("2026-12-30_b.sql", "2026-12-30_a.sql", "2026-12-31_c.sql", "2026-12-30_a.sql");
        assertThatThrownBy(() -> DevTool.orderedChangeFiles(folder)).hasMessageContaining("twice");
        order("2026-12-30_b.sql", "2026-12-30_a.sql", "2026-12-31_c.sql", "2026-12-31_d.sql");
        assertThatThrownBy(() -> DevTool.orderedChangeFiles(folder)).hasMessageContaining("names 2026-12-31_d.sql, which isn't there");
        Files.delete(folder.resolve("order.txt"));
        assertThatThrownBy(() -> DevTool.orderedChangeFiles(folder)).hasMessageContaining("order.txt is missing");
    }

    /** The build and tanio deploy read order.txt the same way, so a release that the build lets through is never stopped by the deploy. */
    @Test
    void tanioDeployReadsOrderTxtLikeTheBuild() throws Exception {
        Path script = BACKEND.resolveSibling("deploy").resolve("bin/tanio");
        assumeTrue(Files.isExecutable(Paths.get("/bin/bash")), "no bash here (Windows): the dev server runs it");
        Files.write(folder.resolve("2026-12-30_b.sql"), new byte[0]);
        Files.write(folder.resolve("2026-12-30_a.sql"), new byte[0]);
        String inOrder = "2026-12-30_b.sql 2026-12-30_a.sql";
        assertThat(both(script, "# comment", "2026-12-30_b.sql", "", "  ", "2026-12-30_a.sql")).isEqualTo(inOrder);
        assertThat(both(script, "2026-12-30_b.sql\r", "2026-12-30_a.sql\r")).as("Windows line ends").isEqualTo(inOrder);
        assertThat(both(script, "2026-12-30_b.sql ", "2026-12-30_a.sql")).as("a space after the name").isEqualTo("refused");
        assertThat(both(script, "  # comment", "2026-12-30_b.sql", "2026-12-30_a.sql")).as("a comment not in column 1")
                .isEqualTo("refused");
        assertThat(both(script, "2026-12-30_b.sql 2026-12-30_a.sql")).as("two names on a line").isEqualTo("refused");
        assertThat(both(script, "2026-12-30_b.sql")).as("a file not listed").isEqualTo("refused");
        assertThat(both(script, "2026-12-30_b.sql", "2026-12-30_a.sql", "2026-12-30_b.sql")).as("twice").isEqualTo("refused");
        assertThat(both(script, "2026-12-30_b.sql", "2026-12-30_a.sql", "2026-12-30_c.sql")).as("missing").isEqualTo("refused");
    }

    /** Writes order.txt and asks both: the names in order, or "refused"; a different answer fails the test. */
    private String both(Path script, String... lines) throws Exception {
        Files.write(folder.resolve("order.txt"), String.join("\n", lines).concat("\n").getBytes(StandardCharsets.UTF_8));
        String java;
        try {
            java = String.join(" ", DevTool.orderedChangeFiles(folder));
        } catch (IllegalStateException e) {
            java = "refused";
        }
        String text = new String(Files.readAllBytes(script), StandardCharsets.UTF_8);
        int start = text.indexOf("\nordered_changes() {") + 1;
        String function = text.substring(start, text.indexOf("\n}\n", start) + 3);
        Process bash = new ProcessBuilder("/bin/bash", "-c", "set -euo pipefail; die() { echo \"$*\" >&2; exit 1; }\n" + function
                + "ordered_changes \"$1\"", "bash", folder.toString()).start();
        String out;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(bash.getInputStream(), StandardCharsets.UTF_8))) {
            out = reader.lines().map(line -> line.substring(line.lastIndexOf('/') + 1)).collect(Collectors.joining(" "));
        }
        assertThat(bash.waitFor(10, TimeUnit.SECONDS)).isTrue();
        String deploy = bash.exitValue() == 0 ? out : "refused";
        assertThat(deploy).as("tanio deploy, for " + Arrays.asList(lines)).isEqualTo(java);
        return java;
    }

    private void order(String... lines) throws IOException {
        Files.write(folder.resolve("order.txt"), Arrays.asList(lines), StandardCharsets.UTF_8);
    }
}
