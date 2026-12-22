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

    private static final Path BACKEND = DevTool.findBackend();

    /** Reads the code of all services and of the libraries. If this fails, the message names the class and the rule. */
    @Test
    void theCodeKeepsTheRules() throws IOException {
        List<Path> projects = projectsWith("src/main/java/io/tanio");
        assertThat(projects).as("the projects are found").hasSizeGreaterThanOrEqualTo(3);
        List<String> problems = new ArrayList<>();
        for (Path project : projects) {
            try (Stream<Path> files = Files.walk(project.resolve("src/main/java"))) {
                for (Path file : files.filter(f -> f.toString().endsWith(".java")).sorted().collect(Collectors.toList())) {
                    for (String problem : CodeRules.problems(new String(Files.readAllBytes(file), StandardCharsets.UTF_8))) {
                        problems.add(file.getFileName() + ": " + problem);
                    }
                }
            }
        }
        assertThat(problems).isEmpty();
    }

    /** Both lists are written by hand. So a new service can't be forgotten there. */
    @Test
    void everyServiceIsInTheLists() throws IOException {
        assertThat(CodeRules.MODULES.keySet()).as("MODULES in CodeRules").containsExactlyInAnyOrderElementsOf(services("src/main/java"));
        assertThat(DevTool.SCHEMAS.keySet()).as("SCHEMAS in DevTool").containsExactlyInAnyOrderElementsOf(services("db/schema.sql"));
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

    @Test
    void findsUnclearTransactionsAndPasswordsInTheLog() {
        String service = "package io.tanio.player.shop.application;\n\nclass A {\n    %s\n    void b() {\n    }\n}\n";
        assertThat(CodeRules.problems(String.format(service, "@Transactional"))).hasSize(1);
        assertThat(CodeRules.problems(String.format(service, "@Transactional(noRollbackFor = ApiException.class)"))).hasSize(1);
        assertThat(CodeRules.problems(String.format(service, "@Transactional(propagation = Propagation.MANDATORY)"))).isEmpty();
        assertThat(CodeRules.problems(String.format(service, "@TransactionalEventListener"))).as("runs after a commit, starts none").isEmpty();
        assertThat(problems("shop.api", "lombok.Data")).contains("passwords");
        assertThat(problems("shop.domain", "lombok.Data")).as("ids of two columns need it").isEmpty();
    }

    @Test
    void tanioGameIsPlainJava() {
        String game = "package io.tanio.game.protocol;\n\nimport %s;\n\nclass A {\n}\n";
        assertThat(CodeRules.problems(String.format(game, "com.fasterxml.jackson.annotation.JsonInclude"))).isEmpty();
        assertThat(CodeRules.problems(String.format(game, "io.tanio.game.data.Mode"))).isEmpty();
        assertThat(CodeRules.problems(String.format(game, "org.springframework.stereotype.Component"))).hasSize(1);
        assertThat(CodeRules.problems(String.format(game, "io.tanio.common.error.ApiException"))).hasSize(1);
    }

    @Test
    void theGameServerKeepsItsPackageOrder() {
        String code = "package io.tanio.gameserver.%s;\n\nimport %s;\n\nclass A {\n}\n";
        assertThat(CodeRules.problems(String.format(code, "room", "io.tanio.gameserver.sim.Simulation"))).isEmpty();
        assertThat(CodeRules.problems(String.format(code, "net", "io.netty.channel.Channel"))).isEmpty();
        assertThat(CodeRules.problems(String.format(code, "config", "org.springframework.context.annotation.Bean"))).isEmpty();
        assertThat(CodeRules.problems(String.format(code, "sim", "io.tanio.game.data.Stat"))).isEmpty();
        assertThat(CodeRules.problems(String.format(code, "sim", "io.tanio.gameserver.room.Room"))).hasSize(1);
        assertThat(CodeRules.problems(String.format(code, "world", "io.netty.buffer.ByteBuf"))).hasSize(1);
        assertThat(CodeRules.problems(String.format(code, "room", "org.springframework.stereotype.Component"))).hasSize(1);
        assertThat(CodeRules.problems(String.format(code, "api", "io.tanio.common.error.ApiException"))).hasSize(1);
        assertThat(CodeRules.problems(String.format(code, "tools", "java.util.List"))).hasSize(1);
        assertThat(CodeRules.problems("package io.tanio.gameserver;\n\nimport org.springframework.boot.SpringApplication;\n")).isEmpty();
    }

    /** The names of the services that have this file or folder: "player" for player-service. */
    private static List<String> services(String path) throws IOException {
        return projectsWith(path).stream()
                .map(p -> p.getFileName().toString())
                .filter(name -> name.endsWith("-service"))
                .map(name -> name.replace("-service", ""))
                .collect(Collectors.toList());
    }

    private static List<Path> projectsWith(String path) throws IOException {
        try (Stream<Path> folders = Files.list(BACKEND)) {
            return folders.filter(f -> Files.exists(f.resolve(path))).sorted().collect(Collectors.toList());
        }
    }

    private static String problems(String packageEnd, String used) {
        return String.join("\n", CodeRules.problems(
                "package io.tanio.player." + packageEnd + ";\n\nimport " + used + ";\n\nclass A {\n}\n"));
    }
}
