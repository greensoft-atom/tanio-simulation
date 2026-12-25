package io.tanio.gameserver.result;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.game.result.LifeIds;
import io.tanio.game.result.LifeResult;
import io.tanio.gameserver.config.GameJson;
import io.tanio.gameserver.room.TestClock;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The spool (realtime-and-rooms.md §9, §12 "Spool"): nothing lost, nothing twice, refused results kept, broken lines skipped. */
class ResultSpoolTest {

    static final ObjectMapper JSON = GameJson.create();

    @TempDir
    Path dir;

    private final TestClock clock = new TestClock(Instant.parse("2026-12-22T10:00:00Z"));
    private final FakeRanking ranking = new FakeRanking();

    private ResultSpool spool() {
        ResultSpool spool = new ResultSpool(dir, ranking, JSON, clock);
        spool.open();
        return spool;
    }

    @Test
    void resultsAreWrittenSentAndDeleted() throws IOException {
        ResultSpool spool = spool();
        List<LifeResult> sent = results(3);
        sent.forEach(spool::add);

        spool.runOnce();

        assertThat(ranking.calls).isEqualTo(1);
        assertThat(ranking.lifeIds).containsExactlyElementsOf(ids(sent));
        assertThat(spoolFiles()).isEmpty();
        assertThat(spool.status()).isEqualTo(new ResultSpool.Status(0, 0, 0));
    }

    @Test
    void aFileHoldsAtMost100Results() {
        ResultSpool spool = spool();
        results(250).forEach(spool::add);

        spool.runOnce();

        assertThat(ranking.calls).isEqualTo(3);
        assertThat(ranking.sizes).containsExactly(100, 100, 50);
    }

    @Test
    void whileRankingIsDownTheFilesWaitAndAreSentOnceLater() throws IOException {
        ResultSpool spool = spool();
        List<LifeResult> all = new ArrayList<>();
        ranking.down = true;
        for (int second = 0; second < 60; second++) {
            List<LifeResult> some = results(5);
            all.addAll(some);
            some.forEach(spool::add);
            spool.runOnce();
            clock.advance(Duration.ofSeconds(1));
        }
        assertThat(ranking.lifeIds).isEmpty();
        assertThat(ranking.calls).as("1, 2, 4, 8, 16, 32 s apart, not every second").isLessThanOrEqualTo(7);
        assertThat(spoolFiles()).hasSize(60);
        assertThat(spool.status().getFiles()).isEqualTo(60);
        assertThat(spool.status().getOldestSec()).isEqualTo(59);

        ranking.down = false;
        clock.advance(Duration.ofSeconds(60));
        spool.runOnce();

        assertThat(ranking.lifeIds).hasSize(300).containsExactlyInAnyOrderElementsOf(ids(all));
        assertThat(new HashSet<>(ranking.lifeIds)).as("nothing twice").hasSize(300);
        assertThat(spoolFiles()).isEmpty();
    }

    @Test
    void refusedResultsAreKeptInTheRefusedFolder() throws IOException {
        ResultSpool spool = spool();
        List<LifeResult> sent = results(3);
        ranking.refuse.add(sent.get(1).getLifeId().toString());
        sent.forEach(spool::add);

        spool.runOnce();

        assertThat(spoolFiles()).isEmpty();
        List<Path> refused = list(dir.resolve("refused"));
        assertThat(refused).hasSize(1);
        List<String> lines = Files.readAllLines(refused.get(0), StandardCharsets.UTF_8);
        assertThat(lines).hasSize(1);
        assertThat(JSON.readValue(lines.get(0), LifeResult.class)).isEqualTo(sent.get(1));
        assertThat(spool.status().getRefused()).isEqualTo(1);
    }

    @Test
    void aBrokenLineIsSkippedAndTheRestIsSent() throws IOException {
        List<LifeResult> good = results(2);
        String text = JSON.writeValueAsString(good.get(0)) + "\n{\"lifeId\":\"0190f3c4-5b6e-7c3a\n" + JSON.writeValueAsString(good.get(1))
                + "\n";
        Files.write(dir.resolve("results-20261222T095900.000Z-000.jsonl"), text.getBytes(StandardCharsets.UTF_8));
        ResultSpool spool = spool();

        spool.runOnce();

        assertThat(ranking.lifeIds).containsExactlyElementsOf(ids(good));
        assertThat(spoolFiles()).isEmpty();
    }

    /** A write cut in the middle of a Korean nickname (step 6b): only that line is skipped, not the whole node's results. */
    @Test
    void aLineThatIsNotUtf8IsSkippedAndTheRestIsSent() throws IOException {
        List<LifeResult> good = results(2);
        byte[] korean = "{\"lifeId\":\"x\",\"nickname\":\"탱크".getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write(JSON.writeValueAsBytes(good.get(0)));
        bytes.write("\r\n".getBytes(StandardCharsets.UTF_8));
        bytes.write(korean, 0, korean.length - 1);
        bytes.write('\n');
        bytes.write(JSON.writeValueAsBytes(good.get(1)));
        Files.write(dir.resolve("results-20261222T095900.000Z-000.jsonl"), bytes.toByteArray());
        ResultSpool spool = spool();

        spool.runOnce();

        assertThat(ranking.lifeIds).containsExactlyElementsOf(ids(good));
        assertThat(spoolFiles()).isEmpty();
        assertThat(ResultSpool.lines("a\n\nb\n".getBytes(StandardCharsets.UTF_8))).hasSize(3);
    }

    /** A catch-up of many files (step 6b): the results of lives that end meanwhile are on disk after each file. */
    @Test
    void whileOldFilesAreSentTheNewResultsGoToDiskAfterEachFile() throws IOException {
        ResultSpool spool = spool();
        List<LifeResult> old = results(3);
        for (LifeResult r : old) {
            spool.add(r);
            spool.flush();
        }
        LifeResult late = results(1).get(0);
        List<Boolean> lateOnDisk = new ArrayList<>();
        ranking.onSend = () -> {
            if (ranking.calls == 1) {
                spool.add(late);
            } else {
                lateOnDisk.add(onDisk(late));
            }
        };

        spool.runOnce();

        assertThat(lateOnDisk).as("while the 2nd and 3rd old files are sent").containsExactly(true, true);
        assertThat(ranking.lifeIds).containsExactlyElementsOf(ids(old));
        spool.runOnce();
        assertThat(ranking.lifeIds).hasSize(4).contains(late.getLifeId().toString());
        assertThat(spoolFiles()).isEmpty();
    }

    private boolean onDisk(LifeResult result) {
        try {
            for (Path file : spoolFiles()) {
                if (new String(Files.readAllBytes(file), StandardCharsets.UTF_8).contains(result.getLifeId().toString())) {
                    return true;
                }
            }
            return false;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Test
    void aTmpFileOfAStoppedProcessIsSentAfterTheStart() throws IOException {
        List<LifeResult> left = results(2);
        String text = JSON.writeValueAsString(left.get(0)) + "\n" + JSON.writeValueAsString(left.get(1)) + "\n{\"lifeId\":";
        Files.write(dir.resolve("results-20261222T095900.000Z-000.jsonl.tmp"), text.getBytes(StandardCharsets.UTF_8));
        ResultSpool spool = spool();

        spool.runOnce();

        assertThat(ranking.lifeIds).containsExactlyElementsOf(ids(left));
    }

    @Test
    void flushWritesTheQueueWithoutSending() throws IOException {
        ResultSpool spool = spool();
        results(4).forEach(spool::add);

        spool.flush();

        assertThat(ranking.calls).isZero();
        assertThat(spoolFiles()).hasSize(1);
        assertThat(spool.status().getFiles()).isEqualTo(1);
    }

    @Test
    void aFailedWriteKeepsTheResultsAndWritesThemNextTime() throws IOException {
        ResultSpool spool = spool();
        List<LifeResult> first = results(3);
        first.forEach(spool::add);
        assertThat(dir.toFile().setWritable(false)).isTrue(); // like a full disk
        try {
            spool.runOnce();
            assertThat(ranking.calls).isZero();
        } finally {
            assertThat(dir.toFile().setWritable(true)).isTrue();
        }
        List<LifeResult> second = results(2);
        second.forEach(spool::add);

        spool.runOnce();

        List<LifeResult> all = new ArrayList<>(first);
        all.addAll(second);
        assertThat(ranking.lifeIds).containsExactlyElementsOf(ids(all));
        assertThat(spoolFiles()).isEmpty();
    }

    @Test
    void aFileThatRankingRefusesAsAWholeGoesToRefusedAndTheNextIsSent() throws IOException {
        ResultSpool spool = spool();
        List<LifeResult> bad = results(2);
        bad.forEach(spool::add);
        spool.flush();
        clock.advance(Duration.ofSeconds(1));
        List<LifeResult> good = results(3);
        good.forEach(spool::add);
        ranking.rejectCalls = 1;

        spool.runOnce();

        assertThat(ranking.lifeIds).containsExactlyElementsOf(ids(good));
        assertThat(spoolFiles()).isEmpty();
        List<Path> refused = list(dir.resolve("refused"));
        assertThat(refused).hasSize(1);
        assertThat(Files.readAllLines(refused.get(0), StandardCharsets.UTF_8)).hasSize(2);
        assertThat(spool.status().getRefused()).isEqualTo(1);
    }

    // ---------------------------------------------------------------- helpers

    private List<LifeResult> results(int n) {
        List<LifeResult> list = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Instant end = clock.instant();
            list.add(LifeResult.builder().lifeId(LifeIds.create(end)).accountId(42L + i).mode("FFA").node(1).roomId("1-1")
                    .startedAt(end.minusSeconds(100)).endedAt(end).score(500L).earned(400L).maxLevel(12).kills(1).botKills(0).shapes(20)
                    .gems(1).activeSeconds(95).endReason("KILLED").killerAccountId(7L).build());
        }
        return list;
    }

    private static List<String> ids(List<LifeResult> results) {
        return results.stream().map(r -> r.getLifeId().toString()).collect(Collectors.toList());
    }

    private List<Path> spoolFiles() throws IOException {
        return list(dir).stream().filter(p -> !Files.isDirectory(p)).collect(Collectors.toList());
    }

    private static List<Path> list(Path folder) throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            List<Path> list = files.collect(Collectors.toList());
            Collections.sort(list);
            return list;
        }
    }

    /** ranking-service: takes everything but the ids in `refuse`, or is down. */
    static final class FakeRanking implements ResultSender {
        boolean down;
        /** The next calls that refuse the whole body (like 400 or 413). */
        int rejectCalls;
        int calls;
        /** Runs at each call, after it was counted. */
        Runnable onSend = () -> { };
        final List<String> lifeIds = new ArrayList<>();
        final List<Integer> sizes = new ArrayList<>();
        final Set<String> refuse = new HashSet<>();

        @Override
        public Answer send(byte[] body) throws IOException, RejectedException {
            calls++;
            onSend.run();
            if (down) {
                throw new IOException("connection refused");
            }
            if (rejectCalls > 0) {
                rejectCalls--;
                throw new RejectedException("answered 413");
            }
            JsonNode array = JSON.readTree(body);
            List<Refused> refused = new ArrayList<>();
            sizes.add(array.size());
            for (JsonNode result : array) {
                String id = result.get("lifeId").asText();
                if (refuse.contains(id)) {
                    refused.add(new Refused(id, "unknown mode"));
                } else {
                    lifeIds.add(id);
                }
            }
            return new Answer(array.size() - refused.size(), 0, refused);
        }
    }
}
