package io.tanio.common.dev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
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
        assertThatThrownBy(() -> DevTool.orderedChangeFiles(folder)).hasMessageContaining("names 2026-12-31_d.sql");
        Files.delete(folder.resolve("order.txt"));
        assertThatThrownBy(() -> DevTool.orderedChangeFiles(folder)).hasMessageContaining("order.txt is missing");
    }

    private void order(String... lines) throws IOException {
        Files.write(folder.resolve("order.txt"), Arrays.asList(lines), StandardCharsets.UTF_8);
    }
}
