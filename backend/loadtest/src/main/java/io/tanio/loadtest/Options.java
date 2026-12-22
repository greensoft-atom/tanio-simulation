package io.tanio.loadtest;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/** The options of the command line (load-test.md §3). */
final class Options {

    int players = 2000;
    int minutes = 30;
    int startPerSecond = 10;
    /**
     * Login and /play go straight to the services: nginx allows 5 logins and 30 /play per second and IP (deploy/nginx), and all
     * test players have one IP. nginx is only used for the WebSocket with --ws nginx.
     */
    String identity = "http://127.0.0.1:8110";
    String lobby = "http://127.0.0.1:8140";
    String nginx = "http://127.0.0.1:8080";
    /** false: the WebSocket goes straight to the port of the node; true: through nginx, like a phone (https: with TLS). */
    boolean throughNginx;
    /** The nodes whose status is read, and whose port the WebSocket uses without nginx: 9100 + node. */
    List<Integer> nodes = new ArrayList<>();
    /** 0: no drain. */
    int drainNode;
    int drainAtMinute;
    int drainMinutes = 3;
    /** The first seconds don't count for the targets: the JIT compiles and the first GCs size the heap (load-test.md §3.3). */
    int warmupSeconds = 60;
    /** Netty threads of all test players together. */
    int threads = 2;
    /** load00001 is 1. */
    int firstAccount = 1;
    /** report.txt goes here; the logs of the services are read from here (env/loadtest.sh puts them there). */
    Path out = Paths.get(".");
    /** tanio.properties: the database and the internal token. */
    Path settings = Paths.get("../local/tanio.properties");

    static final String USAGE = "Options: --players 2000 --minutes 30 --start-per-second 10 --identity http://127.0.0.1:8110"
            + " --lobby http://127.0.0.1:8140 --nginx http://127.0.0.1:8080 --ws direct|nginx --nodes 1,2 --drain 2@25"
            + " --drain-minutes 3 --warmup-seconds 60 --threads 2 --first-account 1 --out <folder> --settings <tanio.properties>";

    static Options parse(String[] args) {
        Options o = new Options();
        for (int i = 0; i < args.length; i += 2) {
            String name = args[i];
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException("No value for " + name + ". " + USAGE);
            }
            String value = args[i + 1];
            switch (name) {
                case "--players":
                    o.players = positive(name, value);
                    break;
                case "--minutes":
                    o.minutes = positive(name, value);
                    break;
                case "--start-per-second":
                    o.startPerSecond = positive(name, value);
                    break;
                case "--identity":
                    o.identity = withoutSlash(value);
                    break;
                case "--lobby":
                    o.lobby = withoutSlash(value);
                    break;
                case "--nginx":
                    o.nginx = withoutSlash(value);
                    break;
                case "--ws":
                    if (!value.equals("direct") && !value.equals("nginx")) {
                        throw new IllegalArgumentException("--ws is direct or nginx");
                    }
                    o.throughNginx = value.equals("nginx");
                    break;
                case "--nodes": // the last one counts: env/loadtest.sh gives the started nodes first
                    o.nodes.clear();
                    for (String node : value.split(",")) {
                        o.nodes.add(positive(name, node.trim()));
                    }
                    break;
                case "--drain":
                    String[] parts = value.split("@");
                    if (parts.length != 2) {
                        throw new IllegalArgumentException("--drain is <node>@<minute>, for example 2@25");
                    }
                    o.drainNode = positive(name, parts[0]);
                    o.drainAtMinute = positive(name, parts[1]);
                    break;
                case "--drain-minutes":
                    o.drainMinutes = positive(name, value);
                    break;
                case "--warmup-seconds":
                    o.warmupSeconds = notNegative(name, value);
                    break;
                case "--threads":
                    o.threads = positive(name, value);
                    break;
                case "--first-account":
                    o.firstAccount = positive(name, value);
                    break;
                case "--out":
                    o.out = Paths.get(value);
                    break;
                case "--settings":
                    o.settings = Paths.get(value);
                    break;
                default:
                    throw new IllegalArgumentException("Unknown option " + name + ". " + USAGE);
            }
        }
        if (o.nodes.isEmpty()) {
            o.nodes.add(1);
            o.nodes.add(2);
        }
        if (o.drainNode != 0 && !o.nodes.contains(o.drainNode)) {
            throw new IllegalArgumentException("--drain names node " + o.drainNode + ", which isn't in --nodes");
        }
        if (o.warmupSeconds + 60 > o.minutes * 60) {
            throw new IllegalArgumentException("--warmup-seconds leaves less than a minute to measure in --minutes " + o.minutes);
        }
        return o;
    }

    private static String withoutSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static int positive(String name, String value) {
        int number = number(name, value);
        if (number > 0) {
            return number;
        }
        throw new IllegalArgumentException(name + " needs a whole number above 0, not " + value);
    }

    private static int notNegative(String name, String value) {
        int number = number(name, value);
        if (number >= 0) {
            return number;
        }
        throw new IllegalArgumentException(name + " needs a whole number of 0 or more, not " + value);
    }

    private static int number(String name, String value) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(name + " needs a whole number, not " + value);
        }
    }

    /** The port of a node's WebSocket and /internal/** (realtime-and-rooms.md §11). */
    static int portOf(int node) {
        return 9100 + node;
    }
}
