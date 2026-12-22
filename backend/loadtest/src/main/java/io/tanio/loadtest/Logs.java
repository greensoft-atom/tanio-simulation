package io.tanio.loadtest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Reads the logs that env/loadtest.sh writes into the run's folder: the GC logs of the game-servers and the services' logs. */
final class Logs {

    /** Java 8 with -XX:+PrintGCApplicationStoppedTime: every stop of the application threads, GC or not. */
    private static final Pattern STOPPED = Pattern.compile("Total time for which application threads were stopped: ([0-9.]+) seconds");
    /** G1 with -XX:+PrintGCDetails: "Heap: 1024.0M(2048.0M)->14.5M(2048.0M)"; a full collection: "1980M->900M(2048M)". */
    private static final Pattern HEAP_AFTER = Pattern.compile("Heap: [0-9.]+[BKMG]\\([0-9.]+[BKMG]\\)->([0-9.]+)([BKMG])");
    /** -XX:+PrintGCDateStamps: "2026-12-22T16:43:18.095+0000: 62.462: …"; the detail lines below it have no stamp. */
    private static final Pattern STAMP = Pattern.compile("^(\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\.\\d{3}[+-]\\d{4}):");
    private static final DateTimeFormatter STAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ");
    /** The start of a collection that stops the threads; the next STOPPED line is its pause. */
    private static final Pattern GC_EVENT = Pattern.compile("\\[(GC pause|GC remark|GC cleanup|Full GC)");
    private static final Pattern FULL_AFTER = Pattern.compile("\\[Full GC.*?[0-9.]+[BKMG]->([0-9.]+)([BKMG])\\(");

    private Logs() {
    }

    /** What one GC log says. */
    static final class Gc {
        /** The stops of the collections, from the stop to the start again (with the time to reach the safepoint). */
        final List<Double> pausesMs = new ArrayList<>();
        /** The other stops: deoptimization, biased locks, the JVM's own timer. Shown, not a target. */
        final List<Double> otherStopsMs = new ArrayList<>();
        /** After any collection: at least the live data, so ≤ 1 GB here means ≤ 1 GB after a full collection too. */
        double maxHeapAfterMb = -1;
        int fullCollections;

        double pauseP99() {
            return p99(pausesMs);
        }

        double pauseMax() {
            return pausesMs.isEmpty() ? -1 : Collections.max(pausesMs);
        }

        double otherP99() {
            return p99(otherStopsMs);
        }

        private static double p99(List<Double> values) {
            if (values.isEmpty()) {
                return -1;
            }
            List<Double> sorted = new ArrayList<>(values);
            Collections.sort(sorted);
            return sorted.get(Math.max(0, (int) Math.ceil(sorted.size() * 0.99) - 1));
        }
    }

    /**
     * @param since only what happened from then on counts: the warm-up's end. A line without a stamp belongs to the stamp above
     *     it; lines before the first stamp don't count.
     */
    static Gc gc(List<String> lines, Instant since) {
        Gc gc = new Gc();
        Instant at = null;
        boolean collection = false;
        for (String line : lines) {
            Matcher stamp = STAMP.matcher(line);
            if (stamp.find()) {
                at = OffsetDateTime.parse(stamp.group(1), STAMP_FORMAT).toInstant();
            }
            if (GC_EVENT.matcher(line).find()) {
                collection = true;
            }
            Matcher stopped = STOPPED.matcher(line);
            if (stopped.find()) {
                if (at != null && !at.isBefore(since)) {
                    (collection ? gc.pausesMs : gc.otherStopsMs).add(Double.parseDouble(stopped.group(1)) * 1000);
                }
                collection = false;
            }
            if (at == null || at.isBefore(since)) {
                continue;
            }
            Matcher heap = HEAP_AFTER.matcher(line);
            if (heap.find()) {
                gc.maxHeapAfterMb = Math.max(gc.maxHeapAfterMb, megabytes(heap.group(1), heap.group(2)));
            }
            Matcher full = FULL_AFTER.matcher(line);
            if (full.find()) {
                gc.fullCollections++;
                gc.maxHeapAfterMb = Math.max(gc.maxHeapAfterMb, megabytes(full.group(1), full.group(2)));
            }
        }
        return gc;
    }

    private static double megabytes(String number, String unit) {
        double value = Double.parseDouble(number);
        switch (unit) {
            case "B":
                return value / 1024 / 1024;
            case "K":
                return value / 1024;
            case "G":
                return value * 1024;
            default:
                return value;
        }
    }

    /** The files gc-*.log of the folder. */
    static List<Path> gcLogs(Path folder) throws IOException {
        return files(folder, name -> name.startsWith("gc-") && name.endsWith(".log"));
    }

    /** The logs of the services, not the GC logs (gc-*.log of the nodes, loadtest-gc.log of the test program). */
    static List<Path> serviceLogs(Path folder) throws IOException {
        return files(folder, name -> name.endsWith(".log") && !name.startsWith("gc-") && !name.endsWith("-gc.log"));
    }

    /** The lines with the level ERROR (the services write "HH:mm:ss ERROR logger - text"). */
    static List<String> errors(Path log) throws IOException {
        return lines(log).stream().filter(l -> l.contains(" ERROR ")).collect(Collectors.toList());
    }

    /** Bytes that aren't UTF-8 don't stop the reading. */
    static List<String> lines(Path file) throws IOException {
        return Arrays.asList(new String(Files.readAllBytes(file), StandardCharsets.UTF_8).split("\r?\n"));
    }

    private static List<Path> files(Path folder, java.util.function.Predicate<String> name) throws IOException {
        if (!Files.isDirectory(folder)) {
            return Collections.emptyList();
        }
        try (Stream<Path> list = Files.list(folder)) {
            return list.filter(p -> name.test(p.getFileName().toString())).sorted().collect(Collectors.toList());
        }
    }
}
