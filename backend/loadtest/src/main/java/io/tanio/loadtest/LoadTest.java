package io.tanio.loadtest;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * The load test of step 2f (docs/backend/load-test.md): test players play against the services on this machine, the report
 * says every 10 s what they get, and at the end it checks the targets of D119. Exit code 0: every target met; 1: not; 2: the
 * test couldn't run.
 *
 * <pre>
 *   env/loadtest.sh start; env/loadtest.sh run --players 2070 --minutes 30 --drain 2@25; env/loadtest.sh stop
 * </pre>
 */
public final class LoadTest {

    private static final long REPORT_MS = 10_000;
    /** D119 */
    private static final double ROOM_TICK_MS = 5;
    private static final double WORKER_ROUND_MS = 25;
    private static final double DOWN_KB_S = 3;
    private static final double UP_KB_S = 0.5;
    private static final int GAP_MS = 80;
    /** Not D119 (D135): a packet may come this much later than the connection's best one. */
    private static final int DELAY_MS = 100;
    private static final double GC_PAUSE_MS = 20;
    private static final double HEAP_AFTER_MB = 1024;
    /**
     * A tank that leaves in a fight stays until 10 s after the last hit, one whose connection broke 30 s (game-protocol.md §2):
     * the results check tries again until then.
     */
    private static final long RESULTS_WAIT_MS = 60_000;
    /** Not D119: the test program must keep its 50 ms steps, else its numbers say more about itself than about the servers. */
    private static final int STEP_MS = 75;
    /** env/loadtest.sh run writes the test program's GC log here. */
    private static final String OWN_GC_LOG = "loadtest-gc.log";

    private final Options options;
    private final LocalSettings settings;
    private final Crowd crowd;
    private final NodeWatch nodes;
    private final CpuWatch cpu = new CpuWatch();
    private final List<Phone> phones = new ArrayList<>();
    private final PrintWriter report;

    private LoadTest(Options options) throws IOException {
        this.options = options;
        this.settings = LocalSettings.read(options.settings);
        this.crowd = new Crowd(options);
        this.nodes = new NodeWatch(options.nodes, settings.internalToken());
        Files.createDirectories(options.out);
        this.report = new PrintWriter(Files.newBufferedWriter(options.out.resolve("report.txt"), StandardCharsets.UTF_8), true);
    }

    public static void main(String[] args) {
        int exit;
        try {
            LoadTest test = new LoadTest(Options.parse(args));
            try {
                exit = test.run() ? 0 : 1;
            } finally {
                test.crowd.close();
                test.report.close();
            }
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            exit = 2;
        } catch (Exception e) {
            e.printStackTrace();
            exit = 2;
        }
        System.exit(exit);
    }

    private boolean run() throws Exception {
        say("Load test: %d players for %d min, %d new per second, WebSocket %s, nodes %s%s", options.players, options.minutes,
                options.startPerSecond, options.throughNginx ? "through nginx" : "direct", options.nodes,
                options.drainNode == 0 ? "" : ", drain of node " + options.drainNode + " at minute " + options.drainAtMinute);
        TestAccounts.make(settings, options.firstAccount, options.players);
        crowd.gameDataVersion = Http.get(options.identity + "/api/v1/config", Collections.emptyMap()).path("gameDataVersion").asInt();
        Instant start = Instant.now();
        Instant warmupEnd = start.plusSeconds(options.warmupSeconds);
        cpu.find();
        long startNanos = System.nanoTime();
        long warmupNanos = TimeUnit.SECONDS.toNanos(options.warmupSeconds);
        boolean warm = options.warmupSeconds == 0;
        long endNanos = startNanos + TimeUnit.MINUTES.toNanos(options.minutes);
        long drainNanos = options.drainNode == 0 ? Long.MAX_VALUE : startNanos + TimeUnit.MINUTES.toNanos(options.drainAtMinute);
        long nextReport = startNanos + TimeUnit.MILLISECONDS.toNanos(REPORT_MS);
        Window window = new Window(crowd.meter);
        int started = 0;
        say("%8s %7s %6s %10s %10s %10s %9s %9s %13s %16s  %s", "time", "online", "lives", "pkt/s/pl", "down B/s", "up B/s", "gap p99",
                "gap max", "delay p99/max", "room/worker ms", "errors, cpu %");
        while (System.nanoTime() < endNanos) {
            long now = System.nanoTime();
            int due = (int) Math.min(options.players, (now - startNanos) / 1_000_000L * options.startPerSecond / 1000 + 1);
            for (; started < due; started++) {
                Phone phone = new Phone(crowd, TestAccounts.username(options.firstAccount + started));
                phones.add(phone);
                phone.start();
            }
            if (now >= drainNanos) {
                drainNanos = Long.MAX_VALUE;
                crowd.draining = true;
                try {
                    nodes.drain(options.drainNode, options.drainMinutes);
                    say("Node %d drains: its rooms end in %d min", options.drainNode, options.drainMinutes);
                } catch (Http.Failure f) {
                    crowd.meter.error("drain call " + f.kind());
                    say("The drain call to node %d failed: %s", options.drainNode, f.kind());
                }
            }
            if (now >= nextReport) {
                // the window and the nodes' tick times cover the last 10 s: they count when those began after the warm-up
                boolean counted = nextReport - TimeUnit.MILLISECONDS.toNanos(REPORT_MS) - startNanos >= warmupNanos;
                nextReport += TimeUnit.MILLISECONDS.toNanos(REPORT_MS);
                line(now - startNanos, window.next(counted), nodes.sample(counted));
            }
            if (!warm && now - startNanos >= warmupNanos) {
                warm = true;
                say("%8s Warm-up over: the targets count from here", clock(now - startNanos));
            }
            Thread.sleep(50);
        }
        long testedNanos = System.nanoTime() - startNanos;
        Map<String, Integer> cpuTotal = cpu.sinceStart();
        Window.Numbers whole = window.whole();
        say("Stop: every player leaves");
        for (int notStarted = started; notStarted < options.players; notStarted++) {
            crowd.finished.countDown(); // only the started players finish
        }
        crowd.stop();
        if (!crowd.finished.await(60, TimeUnit.SECONDS)) {
            say("%d players didn't finish within 60 s", crowd.finished.getCount());
        }
        waitForSpool();
        return summary(start, warmupEnd, testedNanos, whole, cpuTotal);
    }

    /** The results of the last lives are written at the next tick and sent within a second; the check waits for both nodes. */
    private void waitForSpool() throws InterruptedException {
        Thread.sleep(3_000);
        for (int i = 0; i < 60; i++) {
            NodeWatch.Sample s = nodes.sample(false);
            if (s.problems.isEmpty() && s.spoolFiles == 0) {
                return;
            }
            Thread.sleep(1_000);
        }
        say("The spool of the nodes isn't empty after 60 s");
    }

    private void line(long sinceStart, Window.Numbers n, NodeWatch.Sample s) {
        StringBuilder errors = new StringBuilder();
        errors.append(crowd.meter.errorCount());
        if (!s.problems.isEmpty()) {
            errors.append(' ').append(s.problems);
        }
        StringBuilder cpuText = new StringBuilder();
        cpu.sinceLast().forEach((name, percent) -> cpuText.append(' ').append(name).append('=').append(percent));
        say("%8s %7d %6d %10.1f %10.0f %10.0f %9d %9d %7d/%-5d %7.1f/%-8.1f  %s,%s", clock(sinceStart), crowd.meter.online.get(), n.lives,
                n.packetsPerPlayer, n.downPerPlayer, n.upPerPlayer, n.gapP99, n.gapMax, n.delayP99, n.delayMax, s.worstRoomP99,
                s.worstWorkerP99, errors, cpuText);
    }

    private boolean summary(Instant start, Instant warmupEnd, long testedNanos, Window.Numbers whole, Map<String, Integer> cpuTotal)
            throws Exception {
        say("");
        say("Summary of %s (%s of play; the targets count after the warm-up of %d s)", start, clock(testedNanos),
                options.warmupSeconds);
        List<Boolean> met = new ArrayList<>();
        double[] rooms = nodes.rooms();
        double[] workers = nodes.workers();
        met.add(target("Tick of one room p99", rooms[0] <= ROOM_TICK_MS, "%.2f ms (worst %.2f), target ≤ %.0f ms", rooms[0], rooms[1],
                ROOM_TICK_MS));
        met.add(target("Worker per 50 ms p99", workers[0] <= WORKER_ROUND_MS, "%.2f ms (worst %.2f), target ≤ %.0f ms", workers[0],
                workers[1], WORKER_ROUND_MS));
        met.add(target("Down per player", whole.downPerPlayer <= DOWN_KB_S * 1024, "%.0f B/s, target ≤ %.0f", whole.downPerPlayer,
                DOWN_KB_S * 1024));
        met.add(target("Up per player", whole.upPerPlayer <= UP_KB_S * 1024, "%.0f B/s, target ≤ %.0f", whole.upPerPlayer,
                UP_KB_S * 1024));
        met.add(target("Gap between packets p99", whole.gapP99 >= 0 && whole.gapP99 <= GAP_MS, "%d ms (max %d), target ≤ %d ms",
                whole.gapP99, whole.gapMax, GAP_MS));
        met.add(target("Delay of the packets p99", whole.delayP99 >= 0 && whole.delayP99 <= DELAY_MS,
                "%d ms (max %d), target ≤ %d ms: later than the best packet of the connection", whole.delayP99, whole.delayMax,
                DELAY_MS));
        met.add(target("Test program's steps p99", whole.stepP99 >= 0 && whole.stepP99 <= STEP_MS,
                "%d ms (max %d), target ≤ %d ms: else the test program is too slow to judge the servers", whole.stepP99, whole.stepMax,
                STEP_MS));
        for (Path log : Logs.gcLogs(options.out)) {
            Logs.Gc gc = Logs.gc(Logs.lines(log), warmupEnd);
            boolean ok = !gc.pausesMs.isEmpty() && gc.pauseP99() <= GC_PAUSE_MS && gc.maxHeapAfterMb <= HEAP_AFTER_MB;
            met.add(target("GC " + log.getFileName(), ok,
                    "pauses p99 %.1f ms (max %.1f, %d pauses), heap after GC max %.0f MB, %d full GCs; targets ≤ %.0f ms, ≤ %.0f MB."
                            + " Other stops: %d, p99 %.1f ms",
                    gc.pauseP99(), gc.pauseMax(), gc.pausesMs.size(), gc.maxHeapAfterMb, gc.fullCollections, GC_PAUSE_MS, HEAP_AFTER_MB,
                    gc.otherStopsMs.size(), gc.otherP99()));
        }
        Instant since = start.minus(Duration.ofSeconds(1));
        ResultCheck.Outcome results = ResultCheck.check(settings, phones, since);
        long resultsDeadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(RESULTS_WAIT_MS);
        while (results.missing > 0 && results.extra == 0 && System.nanoTime() < resultsDeadline) {
            Thread.sleep(2_000);
            results = ResultCheck.check(settings, phones, since);
        }
        met.add(target("Results", results.ok(), "%d lives and %d takeovers that may go on with a life, %d results: %d missing, %d"
                + " too many%n%s", results.lives, results.maybeLives, results.results, results.missing, results.extra, results.examples));
        met.add(target("Errors of the players", crowd.meter.errorCount() == 0, "%s", crowd.meter.errors()));
        long errorLines = 0;
        StringBuilder firstErrors = new StringBuilder();
        for (Path log : Logs.serviceLogs(options.out)) {
            List<String> errors = Logs.errors(log);
            errorLines += errors.size();
            for (String e : errors.subList(0, Math.min(3, errors.size()))) {
                firstErrors.append(String.format("%n  %s: %s", log.getFileName(), e));
            }
        }
        met.add(target("ERROR in the logs", errorLines == 0, "%d lines%s", errorLines, firstErrors));
        say("Expected events: %s", crowd.meter.events());
        say("Logins %d, /play %d, lives %d", crowd.meter.logins.sum(), crowd.meter.plays.sum(), crowd.meter.lifeStarts.sum());
        say("CPU %% of one core over the run: %s", cpuTotal);
        Path ownGc = options.out.resolve(OWN_GC_LOG);
        if (Files.exists(ownGc)) {
            Logs.Gc gc = Logs.gc(Logs.lines(ownGc), warmupEnd);
            say("GC of the test program: pauses p99 %.1f ms, max %.1f ms (%d pauses)", gc.pauseP99(), gc.pauseMax(), gc.pausesMs.size());
        }
        boolean all = !met.contains(false);
        say(all ? "Every target is met." : "A target is missed.");
        return all;
    }

    private boolean target(String name, boolean ok, String format, Object... values) {
        say("%-4s %-26s %s", ok ? "OK" : "MISS", name, String.format(format, values));
        return ok;
    }

    private void say(String format, Object... values) {
        String text = String.format(format, values);
        System.out.println(text);
        report.println(text);
    }

    private static String clock(long nanos) {
        long seconds = TimeUnit.NANOSECONDS.toSeconds(nanos);
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    /** The meter's numbers per 10 s, and for the whole run. */
    private static final class Window {

        static final class Numbers {
            long lives;
            double packetsPerPlayer;
            double downPerPlayer;
            double upPerPlayer;
            int gapP99;
            int gapMax;
            int delayP99;
            int delayMax;
            int stepP99;
            int stepMax;
        }

        private final Meter meter;
        /** The gaps when the counted windows began: the end of the warm-up. */
        private long[] countedFrom;
        private long[] lastGaps;
        private long[] delaysFrom;
        private long[] lastDelays;
        private long[] stepsFrom;
        private long[] lastSteps;
        private int lastOnline;
        private long lastNanos = System.nanoTime();
        private long lastLives;
        private long lastPackets;
        private long lastDown;
        private long lastUp;
        /** Player-seconds online in the counted windows, for the averages of the whole run. */
        private double playerSeconds;
        private long sumPackets;
        private long sumDown;
        private long sumUp;

        Window(Meter meter) {
            this.meter = meter;
            this.countedFrom = meter.gaps.snapshot();
            this.lastGaps = countedFrom;
            this.delaysFrom = meter.delays.snapshot();
            this.lastDelays = delaysFrom;
            this.stepsFrom = meter.steps.snapshot();
            this.lastSteps = stepsFrom;
        }

        /** @param counted whether the window counts for {@link #whole()} */
        Numbers next(boolean counted) {
            long now = System.nanoTime();
            double seconds = (now - lastNanos) / 1e9;
            int online = meter.online.get();
            double average = (lastOnline + online) / 2.0; // players online over the window
            double players = Math.max(1, average);
            Numbers n = new Numbers();
            long lives = meter.lifeStarts.sum();
            long packets = meter.packetsDown.sum();
            long down = meter.bytesDown.sum();
            long up = meter.bytesUp.sum();
            n.lives = lives - lastLives;
            n.packetsPerPlayer = (packets - lastPackets) / seconds / players;
            n.downPerPlayer = (down - lastDown) / seconds / players;
            n.upPerPlayer = (up - lastUp) / seconds / players;
            long[] gaps = meter.gaps.snapshot();
            long[] window = Histogram.since(gaps, lastGaps);
            n.gapP99 = Histogram.percentile(window, 0.99);
            n.gapMax = Histogram.max(window);
            long[] delays = meter.delays.snapshot();
            long[] delayWindow = Histogram.since(delays, lastDelays);
            n.delayP99 = Histogram.percentile(delayWindow, 0.99);
            n.delayMax = Histogram.max(delayWindow);
            long[] steps = meter.steps.snapshot();
            if (counted) {
                playerSeconds += seconds * average;
                sumPackets += packets - lastPackets;
                sumDown += down - lastDown;
                sumUp += up - lastUp;
            } else {
                countedFrom = gaps;
                delaysFrom = delays;
                stepsFrom = steps;
            }
            lastNanos = now;
            lastLives = lives;
            lastPackets = packets;
            lastDown = down;
            lastUp = up;
            lastGaps = gaps;
            lastDelays = delays;
            lastSteps = steps;
            lastOnline = online;
            return n;
        }

        /** Averages per player-second over the counted windows, and their gaps. */
        Numbers whole() {
            Numbers n = new Numbers();
            double seconds = Math.max(1, playerSeconds);
            n.lives = lastLives;
            n.packetsPerPlayer = sumPackets / seconds;
            n.downPerPlayer = sumDown / seconds;
            n.upPerPlayer = sumUp / seconds;
            long[] gaps = Histogram.since(lastGaps, countedFrom);
            n.gapP99 = Histogram.percentile(gaps, 0.99);
            n.gapMax = Histogram.max(gaps);
            long[] delays = Histogram.since(lastDelays, delaysFrom);
            n.delayP99 = Histogram.percentile(delays, 0.99);
            n.delayMax = Histogram.max(delays);
            long[] steps = Histogram.since(lastSteps, stepsFrom);
            n.stepP99 = Histogram.percentile(steps, 0.99);
            n.stepMax = Histogram.max(steps);
            return n;
        }
    }
}
