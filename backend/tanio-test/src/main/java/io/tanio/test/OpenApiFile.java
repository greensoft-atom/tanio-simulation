package io.tanio.test;

import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * The player-facing part of the OpenAPI of a service, the input of the C# client: client/api/&lt;service&gt;.json
 * (docs/backend/csharp-client.md §4.2, D195). Only the paths under /api/v1/ without /admin/, and only the schemas they use,
 * with the keys sorted, so that a diff shows what changed. The test of each service fails while the file differs from the
 * code; {@code -Dtanio.openapi.write=true} writes it again. Then make the C# files again: client/tools/gen_api.py.
 */
public final class OpenApiFile {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String SCHEMAS = "#/components/schemas/";

    private OpenApiFile() {
    }

    /** @param notForPlayers paths under /api/v1/ that a player's app never calls, such as the payment provider's callback */
    public static void check(MockMvc mvc, String service, String... notForPlayers) throws Exception {
        String text = mvc.perform(MockMvcRequestBuilders.get("/v3/api-docs")).andReturn().getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        JsonNode made = playerPart(JSON.readTree(text), new HashSet<>(Arrays.asList(notForPlayers)));
        Path file = Paths.get("../../client/api/" + service + ".json");
        if (Boolean.getBoolean("tanio.openapi.write")) {
            write(file, made);
        }
        JsonNode saved = Files.exists(file) ? JSON.readTree(file.toFile()) : null;
        if (!made.equals(saved)) {
            throw new AssertionError("client/api/" + service + ".json is old or missing. If the change of the API is right, write it"
                    + " again (mvn test -pl ... -Dtest=OpenApiTest -Dtanio.openapi.write=true) and make the C# files again"
                    + " (python3 client/tools/gen_api.py)");
        }
        Set<String> ids = new HashSet<>();
        for (JsonNode path : made.path("paths")) {
            for (JsonNode operation : path) {
                if (!ids.add(operation.path("operationId").asText())) {
                    throw new AssertionError("two operations with the id " + operation.path("operationId").asText());
                }
            }
        }
    }

    static JsonNode playerPart(JsonNode all, Set<String> notForPlayers) {
        ObjectNode paths = JSON.createObjectNode();
        all.path("paths").fields().forEachRemaining(path -> {
            String name = path.getKey();
            if (name.startsWith("/api/v1/") && !name.contains("/admin/") && !notForPlayers.contains(name)) {
                paths.set(name, path.getValue());
            }
        });
        Set<String> used = new HashSet<>();
        List<JsonNode> todo = new ArrayList<>();
        todo.add(paths);
        JsonNode schemas = all.path("components").path("schemas");
        while (!todo.isEmpty()) {
            JsonNode node = todo.remove(todo.size() - 1);
            if (node.isObject() && node.path("$ref").isTextual() && node.path("$ref").asText().startsWith(SCHEMAS)) {
                String schema = node.path("$ref").asText().substring(SCHEMAS.length());
                if (used.add(schema)) {
                    todo.add(schemas.path(schema));
                }
            }
            node.forEach(todo::add);
        }
        ObjectNode components = JSON.createObjectNode();
        ObjectNode kept = components.putObject("schemas");
        used.forEach(schema -> kept.set(schema, schemas.path(schema)));
        components.set("securitySchemes", all.path("components").path("securitySchemes"));
        ObjectNode part = JSON.createObjectNode();
        part.set("openapi", all.path("openapi"));
        part.set("info", all.path("info"));
        part.set("security", all.path("security"));
        part.set("paths", paths);
        part.set("components", components);
        return sorted(part);
    }

    /** The keys in order, and the lists of required properties too (their order means nothing). */
    private static JsonNode sorted(JsonNode node) {
        if (node.isObject()) {
            Map<String, JsonNode> fields = new TreeMap<>();
            node.fields().forEachRemaining(field -> fields.put(field.getKey(), sorted(field.getValue())));
            ObjectNode copy = JSON.createObjectNode();
            fields.forEach((key, value) -> copy.set(key, key.equals("required") && value.isArray() ? sortedTexts(value) : value));
            return copy;
        }
        if (node.isArray()) {
            ArrayNode copy = JSON.createArrayNode();
            node.forEach(item -> copy.add(sorted(item)));
            return copy;
        }
        return node;
    }

    private static JsonNode sortedTexts(JsonNode list) {
        List<String> texts = new ArrayList<>();
        for (Iterator<JsonNode> it = list.elements(); it.hasNext(); ) {
            JsonNode item = it.next();
            if (!item.isTextual()) {
                return list;
            }
            texts.add(item.asText());
        }
        texts.sort(null);
        ArrayNode copy = JSON.createArrayNode();
        texts.forEach(copy::add);
        return copy;
    }

    /** Two spaces and \n on every computer, so that the file is the same when written on Windows. */
    private static void write(Path file, JsonNode made) throws IOException {
        DefaultPrettyPrinter printer = new DefaultPrettyPrinter().withObjectIndenter(new DefaultIndenter("  ", "\n"))
                .withArrayIndenter(new DefaultIndenter("  ", "\n"));
        Files.createDirectories(file.getParent());
        Files.write(file, (JSON.writer(printer).writeValueAsString(made) + "\n").getBytes(StandardCharsets.UTF_8));
        System.out.println("written: " + file.toAbsolutePath().normalize());
    }
}
