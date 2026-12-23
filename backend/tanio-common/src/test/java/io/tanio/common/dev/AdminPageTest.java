package io.tanio.common.dev;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * The rules of the web admin page (deploy/admin, D161), checked in the build because no browser runs here: nothing as HTML, nothing
 * from other sites, the tokens only in memory, only api.js talks to the servers, and every import names a file and a name that exist.
 */
class AdminPageTest {

    private static final Path PAGE = DevTool.findBackend().getParent().resolve("deploy/admin");

    /** Ways to put text in as HTML or to run text as code, to keep tokens, and a reload, which loses the login (showAgain instead). */
    private static final List<String> NOT_IN_SCRIPTS = Arrays.asList("innerHTML", "outerHTML", "insertAdjacentHTML", "document.write",
            "eval(", "new Function", "setAttribute(", ".style.", "localStorage", "sessionStorage", "document.cookie", "http://",
            "https://", "javascript:", "XMLHttpRequest", "import(", "location.reload");
    private static final Pattern IMPORT = Pattern.compile("^import (?:\\{([^}]*)\\}|\\* as \\w+) from '([^']+)';", Pattern.MULTILINE);
    private static final Pattern EXPORT = Pattern.compile("^export (?:async )?(?:function|const|let|class) (\\w+)", Pattern.MULTILINE);

    @Test
    void thePageHasOnlyFilesOfItsOwnAndNoInlineCode() throws IOException {
        String html = read(PAGE.resolve("index.html"));
        assertThat(html).contains("<script type=\"module\" src=\"js/main.js\"></script>");
        assertThat(Pattern.compile("<script[^>]*>[^<]+</script>").matcher(html).find()).as("no inline script").isFalse();
        assertThat(Pattern.compile("\\son[a-z]+\\s*=", Pattern.CASE_INSENSITIVE).matcher(html).find()).as("no on…= attribute").isFalse();
        assertThat(html).as("no style attribute (the CSP refuses it)").doesNotContain("style=");
        assertThat(html).as("nothing from another site").doesNotContain("http:").doesNotContain("https:");
        assertThat(read(PAGE.resolve("admin.css"))).doesNotContain("@import").doesNotContain("url(");
    }

    @Test
    void scriptsPutTextInOnlyAsText() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Path script : scripts()) {
            problems.addAll(problemsOf(name(script), read(script)));
        }
        assertThat(problems).isEmpty();
    }

    @Test
    void theRulesFindTheMistakes() {
        assertThat(problemsOf("js/x.js", "node.innerHTML = name;")).containsExactly("js/x.js: innerHTML");
        assertThat(problemsOf("js/x.js", "fetch('/api/v1/x');")).containsExactly("js/x.js: fetch only in api.js");
        assertThat(problemsOf("js/api.js", "fetch('/api/v1/x');")).isEmpty();
        assertThat(problemsOf("js/x.js", "load('https://cdn.example/x.js');")).contains("js/x.js: https://");
        assertThat(problemsOf("js/x.js", "// node.innerHTML is never used\nf(a);")).as("a comment").isEmpty();
        assertThat(balanced("f(a[1], {b: ')'}, \"]\")")).isTrue();
        assertThat(balanced("f(a[1)]")).isFalse();
        assertThat(balanced("if (x) {")).isFalse();
    }

    static List<String> problemsOf(String name, String source) {
        List<String> problems = new ArrayList<>();
        String code = withoutComments(source);
        for (String forbidden : NOT_IN_SCRIPTS) {
            if (code.contains(forbidden)) {
                problems.add(name + ": " + forbidden);
            }
        }
        if (code.contains("fetch(") && !name.equals("js/api.js")) {
            problems.add(name + ": fetch only in api.js");
        }
        if (!balanced(code)) {
            problems.add(name + ": brackets ( [ { don't close in the right order");
        }
        return problems;
    }

    @Test
    void everyImportNamesAFileAndNamesItExports() throws IOException {
        List<String> problems = new ArrayList<>();
        for (Path script : scripts()) {
            Matcher m = IMPORT.matcher(read(script));
            while (m.find()) {
                Path target = script.getParent().resolve(m.group(2)).normalize();
                if (!Files.isRegularFile(target) || !target.startsWith(PAGE)) {
                    problems.add(name(script) + ": no file " + m.group(2));
                    continue;
                }
                Set<String> exported = exports(target);
                if (m.group(1) != null) {
                    for (String imported : m.group(1).split(",")) {
                        if (!imported.trim().isEmpty() && !exported.contains(imported.trim())) {
                            problems.add(name(script) + ": " + m.group(2) + " doesn't export " + imported.trim());
                        }
                    }
                }
            }
        }
        assertThat(problems).isEmpty();
    }

    private static Set<String> exports(Path script) throws IOException {
        Set<String> names = new HashSet<>();
        Matcher m = EXPORT.matcher(read(script));
        while (m.find()) {
            names.add(m.group(1));
        }
        return names;
    }

    /** Strings, template texts and regular expressions are left out, so a bracket in a text doesn't count. */
    static boolean balanced(String code) {
        StringBuilder open = new StringBuilder();
        for (int i = 0; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c == '\'' || c == '"' || c == '`') {
                i = endOfString(code, i);
            } else if (c == '(' || c == '[' || c == '{') {
                open.append(c);
            } else if (c == ')' || c == ']' || c == '}') {
                if (open.length() == 0 || open.charAt(open.length() - 1) != "([{".charAt(")]}".indexOf(c))) {
                    return false;
                }
                open.setLength(open.length() - 1);
            }
        }
        return open.length() == 0;
    }

    private static int endOfString(String code, int start) {
        char quote = code.charAt(start);
        for (int i = start + 1; i < code.length(); i++) {
            char c = code.charAt(i);
            if (c == '\\') {
                i++;
            } else if (c == quote) {
                return i;
            }
        }
        return code.length();
    }

    /** Line comments at the start of a line or after code, and block comments; a // inside a string isn't one of them here. */
    private static String withoutComments(String code) {
        return Arrays.stream(code.replaceAll("(?s)/\\*.*?\\*/", "").split("\n"))
                .map(line -> line.trim().startsWith("//") ? "" : line.replaceAll("\\s//\\s.*$", ""))
                .collect(Collectors.joining("\n"));
    }

    private static List<Path> scripts() throws IOException {
        try (Stream<Path> files = Files.walk(PAGE.resolve("js"))) {
            List<Path> scripts = files.filter(f -> f.toString().endsWith(".js")).sorted().collect(Collectors.toList());
            assertThat(scripts).isNotEmpty();
            return scripts;
        }
    }

    private static String name(Path file) {
        return PAGE.relativize(file).toString().replace('\\', '/');
    }

    private static String read(Path file) throws IOException {
        return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
    }
}
