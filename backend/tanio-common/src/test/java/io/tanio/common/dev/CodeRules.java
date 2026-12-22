package io.tanio.common.dev;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The structure rules of docs/backend/code-guide.md, checked by reading the import lines of a class.
 * Packages are always io.tanio.(service).(module).(layer), except in the libraries io.tanio.common and io.tanio.game.
 */
final class CodeRules {

    /**
     * The modules of each service, top first. A module may only use modules further down, so there's never a circle.
     * A new module must be added here at its place.
     */
    static final Map<String, List<String>> MODULES = new HashMap<>();
    /** Domain classes that other modules may use too: the player row and simple lists of words. Everything else stays inside its module. */
    private static final String SHARED_ENTITY = "io.tanio.player.profile.domain.Player";
    private static final List<String> SHARED_WORDS = Arrays.asList("io.tanio.player.wallet.domain.Currency",
            "io.tanio.player.wallet.domain.WalletReason", "io.tanio.player.progression.domain.UnlockSource",
            "io.tanio.player.payment.domain.OrderStatus");
    /** What each layer may use inside its own module. */
    private static final Map<String, List<String>> LAYERS = new HashMap<>();
    /** tanio-game is plain Java (D112): the game-server and the tools of the client need nothing else from it. */
    private static final List<String> NOT_IN_GAME = Arrays.asList("org.springframework.", "javax.persistence.", "javax.servlet.",
            "io.tanio.common.");
    /** Never used in this project, see code-guide.md 5.3. */
    private static final List<String> NOT_USED = Arrays.asList("org.springframework.beans.factory.annotation.Autowired",
            "javax.persistence.OneToMany", "javax.persistence.ManyToOne", "javax.persistence.OneToOne", "javax.persistence.ManyToMany");

    static {
        MODULES.put("identity", Arrays.asList("admin", "account"));
        MODULES.put("player", Arrays.asList(
                "events", "admin", "me", "liveops", "payment", "shop", "progression", "wallet", "profile"));
        LAYERS.put("api", Arrays.asList("api", "application", "domain"));
        LAYERS.put("infra", Arrays.asList("infra", "application", "domain"));
        LAYERS.put("application", Arrays.asList("application", "domain"));
        LAYERS.put("domain", Collections.singletonList("domain"));
    }

    private static final Pattern WRONG_TRANSACTION =
            Pattern.compile("@Transactional(?!\\(propagation = Propagation\\.MANDATORY\\))");
    private static final Pattern PACKAGE = Pattern.compile("^package ([\\w.]+);", Pattern.MULTILINE);
    private static final Pattern IMPORT = Pattern.compile("^import (?:static )?([\\w.*]+);", Pattern.MULTILINE);

    private CodeRules() {
    }

    /** All broken rules of one class, empty if it's fine. */
    static List<String> problems(String source) {
        List<String> result = new ArrayList<>();
        Matcher packageLine = PACKAGE.matcher(source);
        if (!packageLine.find()) {
            return Collections.singletonList("no package line");
        }
        if (WRONG_TRANSACTION.matcher(source).find()) {
            result.add("only Transactions starts a transaction: use transactions.run(…), or for a part of a bigger change"
                    + " @Transactional(propagation = Propagation.MANDATORY)");
        }
        String[] self = packageLine.group(1).split("\\.");
        if (self[2].equals("common")) {
            return result; // the library has no modules
        }
        if (self[2].equals("game")) {
            result.addAll(gameProblems(source));
            return result; // a library too
        }
        if (self.length < 4 || self[3].equals("config")) {
            return result; // the main class and the Spring settings of a service may use everything
        }
        List<String> modules = MODULES.getOrDefault(self[2], Collections.emptyList());
        if (!modules.contains(self[3])) {
            result.add("the module " + self[3] + " isn't in the list MODULES in CodeRules. Add it at its place");
            return result;
        }
        if (self.length != 5 || !LAYERS.containsKey(self[4])) {
            result.add("the package must be io.tanio." + self[2] + "." + self[3] + ".(api|application|domain|infra)");
            return result;
        }
        Matcher imports = IMPORT.matcher(source);
        while (imports.find()) {
            String problem = problemOf(imports.group(1), self, modules);
            if (problem != null) {
                result.add(imports.group(1) + ": " + problem);
            }
        }
        return result;
    }

    private static List<String> gameProblems(String source) {
        List<String> result = new ArrayList<>();
        Matcher imports = IMPORT.matcher(source);
        while (imports.find()) {
            String used = imports.group(1);
            if (NOT_IN_GAME.stream().anyMatch(used::startsWith)) {
                result.add(used + ": tanio-game is plain Java, without Spring and tanio-common (D112)");
            }
        }
        return result;
    }

    private static String problemOf(String used, String[] self, List<String> modules) {
        String layer = self[4];
        if (NOT_USED.contains(used)) {
            return "not used in this project";
        }
        if (layer.equals("api") && used.equals("lombok.Data")) {
            return "use @Getter and @Setter: @Data also makes a toString(), and that writes passwords into the log";
        }
        if (!layer.equals("api") && (used.startsWith("javax.servlet.") || used.startsWith("org.springframework.web."))
                && !layer.equals("infra")) {
            return "only the layer api knows web requests";
        }
        String[] other = used.split("\\.");
        if (!used.startsWith("io.tanio." + self[2] + ".") || other.length < 5 || other[3].equals("config")) {
            return null; // a library, tanio-common or the settings of the service
        }
        if (layer.equals("api") && used.endsWith("Repository")) {
            return "a controller uses the service, not the repository";
        }
        if (other[3].equals(self[3])) {
            return LAYERS.get(layer).contains(other[4]) ? null : "the layer " + layer + " may not use the layer " + other[4];
        }
        if (modules.indexOf(other[3]) < modules.indexOf(self[3])) {
            return "the module " + self[3] + " may only use modules below it: " + modules;
        }
        if (SHARED_WORDS.contains(used)) {
            return null;
        }
        if (layer.equals("domain")) {
            return "the layer domain uses only its own module";
        }
        return other[4].equals("application") || used.equals(SHARED_ENTITY) ? null
                : "other modules may use only the layer application of " + other[3];
    }
}
