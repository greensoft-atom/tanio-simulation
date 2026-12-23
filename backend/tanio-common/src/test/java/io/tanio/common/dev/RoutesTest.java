package io.tanio.common.dev;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Every endpoint of a service reaches that service through nginx (deploy/nginx/tanio-routes.conf), and no internal one is open. The
 * paths come from the controllers' mapping annotations; nginx picks the location as it does itself: an exact one, else the longest
 * prefix if it is {@code ^~}, else the first regex that matches, else the longest prefix.
 */
class RoutesTest {

    private static final Path BACKEND = DevTool.findBackend();
    private static final List<String> SERVICES = Arrays.asList("identity", "player", "ranking", "lobby");
    private static final Pattern LOCATION = Pattern.compile("^location\\s+(=|~\\*|~|\\^~)?\\s*(\\S+)\\s*\\{", Pattern.MULTILINE);
    private static final Pattern PROXY = Pattern.compile("proxy_pass\\s+http://([\\w$]+)\\s*;");
    private static final Pattern MAPPING = Pattern.compile("^([ \\t]*)@(Get|Post|Put|Delete|Patch|Request)Mapping(?:\\(([^)]*)\\))?",
            Pattern.MULTILINE);
    private static final Pattern STRING = Pattern.compile("\"([^\"]*)\"");
    /** With more than one element every element is named; then only value or path are paths, not produces or consumes. */
    private static final Pattern NAMED_PATH = Pattern.compile("(?:value|path)\\s*=\\s*(\\{[^}]*}|\"[^\"]*\")");

    @Test
    void everyEndpointReachesItsOwnServiceAndNoInternalOneIsOpen() throws IOException {
        List<Location> routes = locations(read(BACKEND.getParent().resolve("deploy/nginx/tanio-routes.conf")));
        List<String> problems = new ArrayList<>();
        int checked = 0;
        for (String service : SERVICES) {
            List<Path> sources = new ArrayList<>(javaFiles(BACKEND.resolve(service + "-service/src/main/java")));
            sources.addAll(javaFiles(BACKEND.resolve("tanio-common/src/main/java")));
            for (Path source : sources) {
                for (String path : paths(read(source))) {
                    String uri = path.replace("${tanio.service}", service).replaceAll("\\{[^}]+}", "1");
                    if (uri.startsWith("/error")) {
                        continue;
                    }
                    String expected = uri.startsWith("/internal/") ? "404" : "tanio_" + service;
                    String actual = route(routes, uri);
                    if (!expected.equals(actual)) {
                        problems.add(service + ": " + uri + " goes to " + actual + ", not " + expected + " (" + source.getFileName() + ")");
                    }
                    checked++;
                }
            }
        }
        assertThat(problems).isEmpty();
        assertThat(checked).as("endpoints found").isGreaterThan(100);
    }

    @Test
    void theRoutingIsTheOneOfNginx() {
        List<Location> routes = locations("location = /a { proxy_pass http://exact; }\n"
                + "location /a { proxy_pass http://prefix; }\n"
                + "location /a/b/ { proxy_pass http://longer; }\n"
                + "location ^~ /static/ { proxy_pass http://stop; }\n"
                + "location ~ ^/a/b/[0-9]+$ { proxy_pass http://regex; }\n"
                + "location ~ ^/static/x$ { proxy_pass http://never; }\n"
                + "location ~ ^/api/(?<the_svc>one|two)/ {\n    if ($x = 0) { return 404; }\n    proxy_pass http://tanio_$the_svc;\n}\n"
                + "location / { return 404; }\n");
        assertThat(route(routes, "/a")).isEqualTo("exact");
        assertThat(route(routes, "/ab")).as("a prefix needs no slash").isEqualTo("prefix");
        assertThat(route(routes, "/a/b/c")).as("the longest prefix").isEqualTo("longer");
        assertThat(route(routes, "/a/b/12")).as("a regex before the prefix").isEqualTo("regex");
        assertThat(route(routes, "/static/x")).as("^~ stops the regexes").isEqualTo("stop");
        assertThat(route(routes, "/api/two/x")).as("a named group in the upstream").isEqualTo("tanio_two");
        assertThat(route(routes, "/b")).isEqualTo("404");
        assertThat(paths("@RestController\n\n@RequestMapping(\"/api/v1/me\")\nclass X {\n    @GetMapping\n    A a() {}\n"
                + "    @PostMapping(value = \"/{id}/claim\", consumes = \"application/json\")\n    B b() {}\n\n"
                + "    @PutMapping(PATH)\n    C c() {}\n"
                + "    static final String PATH = \"/x\";\n}\n"))
                .containsExactly("/api/v1/me", "/api/v1/me/{id}/claim", "/api/v1/me/x");
    }

    /** The full paths of a controller: the class mapping joined with each method mapping. */
    static List<String> paths(String source) {
        if (!source.contains("@RestController") && !source.contains("@Controller")) {
            return new ArrayList<>();
        }
        String prefix = "";
        List<String> paths = new ArrayList<>();
        Matcher m = MAPPING.matcher(source);
        while (m.find()) {
            List<String> values = values(source, m.group(3));
            if (m.group(1).isEmpty()) {
                prefix = values.isEmpty() ? "" : values.get(0);
                continue;
            }
            for (String value : values.isEmpty() ? Arrays.asList("") : values) {
                paths.add(prefix + value);
            }
        }
        return paths;
    }

    private static List<String> values(String source, String arguments) {
        List<String> values = new ArrayList<>();
        if (arguments == null) {
            return values;
        }
        if (arguments.contains("=")) {
            Matcher named = NAMED_PATH.matcher(arguments);
            if (!named.find()) {
                return values;
            }
            arguments = named.group(1);
        }
        Matcher m = STRING.matcher(arguments);
        while (m.find()) {
            values.add(m.group(1));
        }
        if (values.isEmpty() && arguments.trim().matches("[A-Z_]+")) {
            Matcher constant = Pattern.compile("String " + arguments.trim() + " = \"([^\"]*)\"").matcher(source);
            assertThat(constant.find()).as("the constant " + arguments).isTrue();
            values.add(constant.group(1));
        }
        return values;
    }

    /** The upstream that nginx sends this path to, "404" for a location without proxy_pass. */
    static String route(List<Location> routes, String uri) {
        Location prefix = null;
        for (Location l : routes) {
            if ("=".equals(l.kind) && l.pattern.equals(uri)) {
                return l.upstream(null);
            }
            boolean isPrefix = l.kind == null || "^~".equals(l.kind);
            if (isPrefix && uri.startsWith(l.pattern) && (prefix == null || l.pattern.length() > prefix.pattern.length())) {
                prefix = l;
            }
        }
        if (prefix != null && "^~".equals(prefix.kind)) {
            return prefix.upstream(null);
        }
        for (Location l : routes) {
            if (l.kind != null && l.kind.startsWith("~")) {
                Pattern p = Pattern.compile(javaGroupNames(l.pattern), "~*".equals(l.kind) ? Pattern.CASE_INSENSITIVE : 0);
                Matcher m = p.matcher(uri);
                if (m.find()) {
                    return l.upstream(m);
                }
            }
        }
        return prefix == null ? "none" : prefix.upstream(null);
    }

    /** Java 8 takes only letters and digits in a group name: {@code (?<admin_svc>…)} becomes {@code (?<adminsvc>…)}. */
    private static String javaGroupNames(String regex) {
        Matcher m = Pattern.compile("\\(\\?<(\\w+)>").matcher(regex);
        StringBuffer result = new StringBuffer();
        while (m.find()) {
            m.appendReplacement(result, Matcher.quoteReplacement("(?<" + m.group(1).replace("_", "") + ">"));
        }
        return m.appendTail(result).toString();
    }

    static List<Location> locations(String conf) {
        List<Location> locations = new ArrayList<>();
        Matcher m = LOCATION.matcher(conf);
        while (m.find()) {
            int depth = 1;
            int i = m.end();
            while (depth > 0) {
                char c = conf.charAt(i++);
                depth += c == '{' ? 1 : c == '}' ? -1 : 0;
            }
            Matcher proxy = PROXY.matcher(conf.substring(m.end(), i));
            locations.add(new Location(m.group(1), m.group(2), proxy.find() ? proxy.group(1) : "404"));
        }
        return locations;
    }

    static final class Location {
        final String kind;
        final String pattern;
        final String target;

        Location(String kind, String pattern, String target) {
            this.kind = kind;
            this.pattern = pattern;
            this.target = target;
        }

        String upstream(Matcher match) {
            String result = target;
            Matcher variable = Pattern.compile("\\$(\\w+)").matcher(target);
            if (match != null && variable.find()) {
                result = target.replace("$" + variable.group(1), match.group(variable.group(1).replace("_", "")));
            }
            return result;
        }
    }

    private static List<Path> javaFiles(Path root) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(p -> p.toString().endsWith(".java")).sorted().collect(Collectors.toList());
        }
    }

    private static String read(Path file) {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
