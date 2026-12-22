package io.tanio.loadtest;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Reads GET /internal/status of every node (realtime-and-rooms.md §10): the tick p99 of each room and each worker (the last
 * 200 ticks, about 10 s), players, bots, rooms, spool. Called by the report every 10 s, so each sample covers its own 10 s.
 * Only the samples after the warm-up count for the summary.
 */
final class NodeWatch {

    private final List<Integer> nodes;
    private final Map<String, String> token;
    /** Every room's tick p99 of every sample, in ms. */
    private final List<Double> roomSamples = Collections.synchronizedList(new ArrayList<>());
    private final List<Double> workerSamples = Collections.synchronizedList(new ArrayList<>());

    NodeWatch(List<Integer> nodes, String internalToken) {
        this.nodes = nodes;
        this.token = Collections.singletonMap("X-Internal-Token", internalToken);
    }

    /** What all nodes said just now. */
    static final class Sample {
        int players;
        int bots;
        int rooms;
        double worstRoomP99 = -1;
        double worstWorkerP99 = -1;
        int spoolFiles;
        int refusedFiles;
        final List<String> problems = new ArrayList<>();
    }

    /** @param counted whether the tick times count for {@link #rooms()} and {@link #workers()} */
    Sample sample(boolean counted) {
        Sample s = new Sample();
        for (int node : nodes) {
            JsonNode status;
            try {
                status = Http.get(url(node) + "/internal/status", token);
            } catch (Http.Failure f) {
                s.problems.add("node " + node + ": " + f.kind());
                continue;
            }
            s.players += status.path("players").asInt();
            s.bots += status.path("bots").asInt();
            s.rooms += status.path("rooms").size();
            s.spoolFiles += status.path("spool").path("files").asInt();
            s.refusedFiles += status.path("spool").path("refused").asInt();
            for (JsonNode room : status.path("rooms")) {
                double p99 = room.path("tickP99Ms").asDouble();
                if (counted) {
                    roomSamples.add(p99);
                }
                s.worstRoomP99 = Math.max(s.worstRoomP99, p99);
            }
            for (JsonNode worker : status.path("workers")) {
                double p99 = worker.path("tickP99Ms").asDouble();
                if (counted) {
                    workerSamples.add(p99);
                }
                s.worstWorkerP99 = Math.max(s.worstWorkerP99, p99);
            }
        }
        return s;
    }

    /** The p99 over all samples of all rooms, and the worst one. */
    double[] rooms() {
        return summary(roomSamples);
    }

    double[] workers() {
        return summary(workerSamples);
    }

    private static double[] summary(List<Double> samples) {
        List<Double> sorted;
        synchronized (samples) {
            sorted = new ArrayList<>(samples);
        }
        if (sorted.isEmpty()) {
            return new double[] {-1, -1};
        }
        Collections.sort(sorted);
        int index = (int) Math.ceil(sorted.size() * 0.99) - 1;
        return new double[] {sorted.get(Math.max(0, index)), sorted.get(sorted.size() - 1)};
    }

    /** POST /internal/drain: the node takes no new players, its rooms end after the minutes (realtime-and-rooms.md §10). */
    void drain(int node, int minutes) throws Http.Failure {
        Http.post(url(node) + "/internal/drain", token, Http.object().put("minutes", minutes));
    }

    private static String url(int node) {
        return "http://127.0.0.1:" + Options.portOf(node);
    }
}
