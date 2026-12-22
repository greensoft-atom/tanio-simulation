package io.tanio.loadtest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * CPU of the processes on this machine, for the capacity plan (load-test.md §1), from /proc (Linux only; elsewhere it shows
 * nothing). A process is named by its command line: the JAR, the node of a game-server, nginx, mysqld, the test itself.
 */
final class CpuWatch {

    /** Clock ticks per second of /proc/[pid]/stat; 100 on every Linux we use. */
    private static final double TICKS = 100;

    private final Map<String, List<Integer>> processes = new LinkedHashMap<>();
    private final Map<String, Long> startTicks = new LinkedHashMap<>();
    private long startNanos;
    private final Map<String, Long> lastTicks = new LinkedHashMap<>();
    private long lastNanos;

    /** Finds the processes once; call it when all of them run. */
    void find() {
        Path proc = Paths.get("/proc");
        if (!Files.isDirectory(proc)) {
            return;
        }
        try (Stream<Path> entries = Files.list(proc)) {
            entries.filter(p -> p.getFileName().toString().matches("\\d+")).forEach(p -> {
                String name = nameOf(commandLine(p));
                if (name != null) {
                    processes.computeIfAbsent(name, n -> new ArrayList<>()).add(Integer.parseInt(p.getFileName().toString()));
                }
            });
        } catch (IOException e) {
            return;
        }
        startNanos = lastNanos = System.nanoTime();
        processes.forEach((name, pids) -> {
            long ticks = ticks(pids);
            startTicks.put(name, ticks);
            lastTicks.put(name, ticks);
        });
    }

    /** Short name of a command line, or null for a process that isn't watched. */
    static String nameOf(String commandLine) {
        if (commandLine.contains("loadtest.jar")) {
            return "loadtest";
        }
        if (commandLine.contains("game-server.jar")) {
            int at = commandLine.indexOf("--tanio.game.node=");
            return "game-" + (at < 0 ? "1" : commandLine.substring(at + 18).split("[\\s\\u0000]")[0]);
        }
        for (String service : new String[] {"identity", "player", "ranking", "lobby"}) {
            if (commandLine.contains(service + "-service.jar")) {
                return service;
            }
        }
        if (commandLine.startsWith("nginx: worker")) {
            return "nginx";
        }
        if (commandLine.contains("mysqld") && !commandLine.contains("mysqld_safe")) {
            return "mysqld";
        }
        return null;
    }

    /** % of one core per process since the last call: 100 is one full core. */
    Map<String, Integer> sinceLast() {
        return percent(lastTicks, lastNanos, true);
    }

    /** % of one core per process since find(). */
    Map<String, Integer> sinceStart() {
        return percent(startTicks, startNanos, false);
    }

    private Map<String, Integer> percent(Map<String, Long> before, long beforeNanos, boolean move) {
        Map<String, Integer> result = new LinkedHashMap<>();
        long now = System.nanoTime();
        double seconds = (now - beforeNanos) / 1e9;
        processes.forEach((name, pids) -> {
            long ticks = ticks(pids);
            result.put(name, seconds <= 0 ? 0 : (int) Math.round((ticks - before.get(name)) / TICKS / seconds * 100));
            if (move) {
                before.put(name, ticks);
            }
        });
        if (move) {
            lastNanos = now;
        }
        return result;
    }

    private static long ticks(List<Integer> pids) {
        long sum = 0;
        for (int pid : pids) {
            try {
                String stat = new String(Files.readAllBytes(Paths.get("/proc", String.valueOf(pid), "stat")), StandardCharsets.US_ASCII);
                String[] fields = stat.substring(stat.lastIndexOf(')') + 2).split(" ");
                sum += Long.parseLong(fields[11]) + Long.parseLong(fields[12]); // utime and stime: fields 14 and 15 of the line
            } catch (IOException | RuntimeException e) {
                // the process ended
            }
        }
        return sum;
    }

    private static String commandLine(Path process) {
        try {
            return new String(Files.readAllBytes(process.resolve("cmdline")), StandardCharsets.UTF_8).replace('\u0000', ' ').trim();
        } catch (IOException e) {
            return "";
        }
    }
}
