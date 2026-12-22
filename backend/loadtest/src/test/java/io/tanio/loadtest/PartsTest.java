package io.tanio.loadtest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

/** The parts of the load test that need no server: percentiles, GC logs, process names, options. */
class PartsTest {

    @Test
    void percentilesOfTheGaps() {
        Histogram h = new Histogram(100);
        long[] before = h.snapshot();
        for (int i = 0; i < 98; i++) {
            h.add(50);
        }
        h.add(70);
        h.add(5_000); // counts in the last step
        long[] counts = Histogram.since(h.snapshot(), before);
        assertThat(Histogram.percentile(counts, 0.5)).isEqualTo(50);
        assertThat(Histogram.percentile(counts, 0.99)).isEqualTo(70);
        assertThat(Histogram.max(counts)).isEqualTo(99);
        assertThat(Histogram.percentile(new long[10], 0.99)).as("no counts").isEqualTo(-1);
    }

    @Test
    void theGcLogOfJava8WithG1() {
        Logs.Gc gc = Logs.gc(Arrays.asList(
                "OpenJDK 64-Bit Server VM (25.292-b10) for linux-aarch64 JRE (1.8.0_292-b10)",
                "2026-12-22T16:59:59.000+0000: 11.000: [GC pause (G1 Evacuation Pause) (young), 0.0900000 secs]",
                "   [Eden: 96.0M(96.0M)->0.0B(91.0M) Survivors: 8.0M->13.0M Heap: 1500.5M(2048.0M)->1100.0M(2048.0M)]",
                "2026-12-22T16:59:59.090+0000: 11.090: Total time for which application threads were stopped: 0.0900000 seconds,"
                        + " Stopping threads took: 0.0000210 seconds",
                "2026-12-22T17:00:00.123+0000: 12.345: [GC pause (G1 Evacuation Pause) (young), 0.0123456 secs]",
                "   [Eden: 1024.0M(1024.0M)->0.0B(1012.0M) Survivors: 0.0B->12.0M Heap: 1024.0M(2048.0M)->14.5M(2048.0M)]",
                "2026-12-22T17:00:00.136+0000: 12.358: Total time for which application threads were stopped: 0.0130000 seconds,"
                        + " Stopping threads took: 0.0000210 seconds",
                "2026-12-22T17:00:01.000+0000: 13.000: Total time for which application threads were stopped: 0.0002000 seconds,"
                        + " Stopping threads took: 0.0000100 seconds",
                "2026-12-22T17:01:00.000+0000: 72.000: [Full GC (Allocation Failure)  1980M->900M(2048M), 3.2100000 secs]",
                "   [Eden: 0.0B(1024.0M)->0.0B(1024.0M) Survivors: 0.0B->0.0B Heap: 1.9G(2048.0M)->0.9G(2048.0M)]"),
                Instant.parse("2026-12-22T17:00:00Z"));
        assertThat(gc.pausesMs).as("the collection after the warm-up").containsExactly(13.0);
        assertThat(gc.otherStopsMs).as("a stop without a collection").containsExactly(0.2);
        assertThat(gc.pauseMax()).isEqualTo(13.0);
        assertThat(gc.pauseP99()).isEqualTo(13.0);
        assertThat(gc.fullCollections).isEqualTo(1);
        assertThat(gc.maxHeapAfterMb).isEqualTo(921.6);
    }

    @Test
    void aPacketIsLateComparedWithTheBestOfItsConnection() {
        Lateness lateness = new Lateness();
        long ms = 1_000_000;
        long start = 7_000 * ms; // the clock of the phone: any start
        assertThat(lateness.packet(start + 20 * ms, 100)).as("the first one is the best so far").isZero();
        assertThat(lateness.packet(start + 50 * ms + 20 * ms, 101)).as("on time").isZero();
        assertThat(lateness.packet(start + 50 * ms * 2 + 3_020 * ms, 102)).as("waited 3 s: 50 ms after the one before").isEqualTo(3_000);
        assertThat(lateness.packet(start + 50 * ms * 3 + 3_020 * ms, 103)).as("still 3 s late").isEqualTo(3_000);
        assertThat(lateness.packet(start + 50 * ms * 4 + 5 * ms, 104)).as("earlier than the best: the new best").isZero();
        assertThat(lateness.packet(start + 50 * ms * 5 + 20 * ms, 105)).isEqualTo(15);
    }

    @Test
    void aTakeoverMayGoOnWithALife() {
        assertThat(ResultCheck.missing(3, 3)).isZero();
        assertThat(ResultCheck.missing(3, 2)).as("a lost result").isEqualTo(1);
        assertThat(ResultCheck.extra(3, 1, 3)).as("the takeover went on with the life").isZero();
        assertThat(ResultCheck.extra(3, 1, 4)).as("the takeover was a new tank").isZero();
        assertThat(ResultCheck.extra(3, 1, 5)).as("a result twice").isEqualTo(1);
        assertThat(ResultCheck.missing(3, 4)).isZero();
    }

    @Test
    void theProcessesAreNamedByTheirCommandLine() {
        assertThat(CpuWatch.nameOf("java -Xmx2g -jar ../dist/game-server.jar --tanio.game.node=2 --tanio.game.port=9102")).isEqualTo("game-2");
        assertThat(CpuWatch.nameOf("java -jar ../dist/game-server.jar")).isEqualTo("game-1");
        assertThat(CpuWatch.nameOf("java -Xmx512m -jar ../dist/lobby-service.jar --tanio.game.nodes[1].id=2")).isEqualTo("lobby");
        assertThat(CpuWatch.nameOf("nginx: worker process")).isEqualTo("nginx");
        assertThat(CpuWatch.nameOf("nginx: master process /x/nginx -c nginx.conf")).isNull();
        assertThat(CpuWatch.nameOf("/home/x/tools/mysql-8.0.28/bin/mysqld --defaults-file=/x/my.cnf")).isEqualTo("mysqld");
        assertThat(CpuWatch.nameOf("java -jar backend/dist/loadtest.jar --players 10")).isEqualTo("loadtest");
        assertThat(CpuWatch.nameOf("bash")).isNull();
    }

    @Test
    void options() {
        Options o = Options.parse(new String[] {"--players", "500", "--ws", "nginx", "--drain", "2@25", "--nginx", "http://x:8080/"});
        assertThat(o.players).isEqualTo(500);
        assertThat(o.throughNginx).isTrue();
        assertThat(o.drainNode).isEqualTo(2);
        assertThat(o.drainAtMinute).isEqualTo(25);
        assertThat(o.nginx).isEqualTo("http://x:8080");
        assertThat(o.nodes).containsExactly(1, 2);
        assertThat(Options.parse(new String[] {"--nodes", "1,2", "--nodes", "1"}).nodes).as("the last one counts").containsExactly(1);
        assertThatThrownBy(() -> Options.parse(new String[] {"--players", "0"})).hasMessageContaining("above 0");
        assertThatThrownBy(() -> Options.parse(new String[] {"--drain", "3@5"})).hasMessageContaining("isn't in --nodes");
        assertThatThrownBy(() -> Options.parse(new String[] {"--speed"})).hasMessageContaining("No value");
        assertThat(Options.parse(new String[] {"--minutes", "1", "--warmup-seconds", "0"}).warmupSeconds).isZero();
        assertThatThrownBy(() -> Options.parse(new String[] {"--minutes", "1"})).hasMessageContaining("less than a minute");
        assertThatThrownBy(() -> Options.parse(new String[] {"--warmup-seconds", "-1"})).hasMessageContaining("0 or more");
    }
}
