package io.tanio.common.dev;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class CodeRulesTest {

    /** Reads the code of all services. If this fails, the message names the class and the rule. */
    @Test
    void allServicesKeepTheRules() throws IOException {
        Path backend = DevTool.findBackend();
        List<String> problems = new ArrayList<>();
        for (String service : CodeRules.MODULES.keySet()) {
            Path code = backend.resolve(service + "-service").resolve("src/main/java");
            List<Path> classes;
            try (Stream<Path> files = Files.walk(code)) {
                classes = files.filter(f -> f.toString().endsWith(".java")).sorted().collect(Collectors.toList());
            }
            assertThat(classes).as("classes of " + service).isNotEmpty();
            for (Path file : classes) {
                for (String problem : CodeRules.problems(new String(Files.readAllBytes(file), StandardCharsets.UTF_8))) {
                    problems.add(file.getFileName() + ": " + problem);
                }
            }
        }
        assertThat(problems).isEmpty();
    }

    @Test
    void allowsServicesOfLowerModulesAndThePlayerRow() {
        assertThat(problems("shop.application", "io.tanio.player.wallet.application.WalletService")).isEmpty();
        assertThat(problems("progression.application", "io.tanio.player.profile.domain.Player")).isEmpty();
        assertThat(problems("me.api", "io.tanio.player.shop.application.LoadoutInfo")).isEmpty();
        assertThat(problems("shop.application", "io.tanio.player.shop.domain.LoadoutRepository")).isEmpty();
        assertThat(problems("shop.application", "io.tanio.common.error.ApiException")).isEmpty();
    }

    @Test
    void findsBrokenModuleRules() {
        assertThat(problems("wallet.application", "io.tanio.player.shop.application.LoadoutService")).contains("modules below it");
        assertThat(problems("me.application", "io.tanio.player.wallet.domain.Wallet")).contains("only the layer application");
        assertThat(problems("me.application", "io.tanio.player.wallet.domain.*")).contains("only the layer application");
        assertThat(problems("quests.application", "java.util.List")).contains("isn't in the list MODULES");
    }

    @Test
    void findsBrokenLayerRules() {
        assertThat(problems("shop.domain", "io.tanio.player.shop.application.LoadoutService")).contains("may not use the layer");
        assertThat(problems("shop.application", "io.tanio.player.shop.api.ShopController")).contains("may not use the layer");
        assertThat(problems("shop.api", "io.tanio.player.shop.domain.LoadoutRepository")).contains("not the repository");
        assertThat(problems("shop.domain", "io.tanio.player.wallet.application.WalletService")).contains("only its own module");
        assertThat(problems("shop.application", "javax.servlet.http.HttpServletRequest")).contains("only the layer api");
        assertThat(problems("shop.domain", "javax.persistence.OneToMany")).contains("not used");
        assertThat(problems("shop.tools", "java.util.List")).contains("the package must be");
    }

    private static String problems(String packageEnd, String used) {
        return String.join("\n", CodeRules.problems(
                "package io.tanio.player." + packageEnd + ";\n\nimport " + used + ";\n\nclass A {\n}\n"));
    }
}
