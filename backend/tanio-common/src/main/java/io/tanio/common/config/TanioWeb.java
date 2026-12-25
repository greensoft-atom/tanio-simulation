package io.tanio.common.config;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.type.TypeFactory;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.core.jackson.TypeNameResolver;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.tanio.common.data.Json;
import io.tanio.common.error.ApiErrorController;
import io.tanio.common.error.ApiExceptionHandler;
import io.tanio.common.security.ApiSecurityConfig;
import io.tanio.common.security.PublicPaths;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.RequestIdFilter;
import java.lang.annotation.Annotation;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springdoc.core.customizers.OpenApiCustomiser;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.customizers.PropertyCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.ClassUtils;

/** Everything a service with an HTTP API needs. Every service imports it in its main class. */
@Configuration
@Import({ApiSecurityConfig.class, ApiExceptionHandler.class, ApiErrorController.class, RequestIdFilter.class})
public class TanioWeb {

    /** Use this clock instead of Instant.now(), so that tests can set the time. */
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    Json json(ObjectMapper mapper) {
        return new Json(mapper);
    }

    /** Swagger page (only on dev, tanio.swagger=true) with an "Authorize" button for the access token. */
    @Bean
    OpenAPI openApi(@Value("${spring.application.name}") String service) {
        return new OpenAPI()
                .info(new Info().title(service).version("v1"))
                .components(new Components().addSecuritySchemes("accessToken",
                        new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("accessToken"));
    }

    /**
     * The id of an operation is its controller and method: QuestController.claim is "Quest.claim". These are the names of the
     * C# client (docs/backend/csharp-client.md, D195), and they stay the same however the controllers are read.
     */
    @Bean
    @ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
    OperationCustomizer operationIds() {
        return (operation, handler) -> {
            String controller = ClassUtils.getUserClass(handler.getBeanType()).getSimpleName();
            operation.operationId(controller.replaceFirst("Controller$", "") + "." + handler.getMethod().getName());
            if (Arrays.stream(handler.getMethodParameters()).anyMatch(p -> p.getParameterType() == PageQuery.class)) {
                pageParameters(operation);
            }
            return operation;
        };
    }

    /** springdoc doesn't show the fields of PageQuery (it has no getters), so the client wouldn't know them. */
    private static void pageParameters(Operation operation) {
        boolean shown = operation.getParameters() != null
                && operation.getParameters().stream().anyMatch(p -> "cursor".equals(p.getName()) || "limit".equals(p.getName()));
        if (!shown) {
            operation.addParametersItem(new Parameter().in("query").name("limit").description("How many rows: 1 to 100, normally 50")
                    .schema(new IntegerSchema().format("int32")));
            operation.addParametersItem(new Parameter().in("query").name("cursor")
                    .description("The nextCursor of the page before. Leave it out for the newest rows")
                    .schema(new IntegerSchema().format("int64")));
        }
    }

    /**
     * For the C# client (D195): a property whose Java type isn't a primitive can be null in the JSON (Long, Instant, an enum),
     * unless @NotNull or the like says it can't, and the OpenAPI says so with "nullable", so that C# makes it long? and not
     * long. An enum, or a list of one, gets the name of its Java type in "x-tanio-enum", so that C# makes one type of it.
     */
    @Bean
    @ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
    PropertyCustomizer clientProperties() {
        return (property, type) -> {
            if (property == null || property.get$ref() != null) {
                return property;
            }
            JavaType java = TypeFactory.defaultInstance().constructType(type.getType());
            if (!java.isPrimitive() && !notNull(type.getCtxAnnotations())) {
                property.setNullable(true);
            }
            if (java.isEnumType()) {
                property.addExtension("x-tanio-enum", typeName(java.getRawClass()));
            } else if (java.isCollectionLikeType() && java.getContentType().isEnumType() && property.getItems() != null) {
                property.getItems().addExtension("x-tanio-enum", typeName(java.getContentType().getRawClass()));
            }
            return property;
        };
    }

    /**
     * Two corrections of the OpenAPI, for the C# client (D195). The public paths of the service need no token (security: []),
     * as ApiSecurityConfig lets them through. A Jackson JsonNode is any JSON value: without this, the shared schema "JsonNode"
     * gets the text and the example of the first property that used it (an admin setting's value), also in the player's part.
     */
    @Bean
    @ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
    OpenApiCustomiser clientOpenApi(PublicPaths publicPaths) {
        AntPathMatcher matcher = new AntPathMatcher();
        return api -> {
            if (api.getPaths() != null) {
                api.getPaths().forEach((path, item) -> {
                    if (Arrays.stream(publicPaths.getPatterns()).anyMatch(pattern -> matcher.match(pattern, path))) {
                        item.readOperations().forEach(operation -> operation.setSecurity(new ArrayList<>()));
                    }
                });
            }
            if (api.getComponents() != null && api.getComponents().getSchemas() != null
                    && api.getComponents().getSchemas().containsKey("JsonNode")) {
                api.getComponents().getSchemas().put("JsonNode", new Schema<>().description("Any JSON value"));
            }
        };
    }

    /**
     * The names of the schemas: a nested class gets its outer class in front (TreasuryInfo.Entry → "TreasuryInfoEntry"), as
     * swagger's simple names let GuildBoards.Entry and TreasuryInfo.Entry share one schema. Two classes with the same name stop
     * the OpenAPI, so that one can never stand for the other silently (D195). First in the list, so that springdoc puts it
     * last in its chain: it answers every type, and the converters before it (the property customizers) still run. These
     * beans exist only where the OpenAPI is made (dev and the tests, tanio.swagger), so production never touches swagger.
     */
    @Bean
    @ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
    @Order(Ordered.HIGHEST_PRECEDENCE)
    ModelResolver schemaNames() {
        return new ModelResolver(io.swagger.v3.core.util.Json.mapper(), new SchemaNames());
    }

    /** The names of the schemas (see {@link #schemaNames()}); one per Spring context. */
    static final class SchemaNames extends TypeNameResolver {

        private final Map<String, Class<?>> classes = new ConcurrentHashMap<>();

        @Override
        protected String getNameOfClass(Class<?> type) {
            String name = typeName(type);
            Class<?> before = classes.putIfAbsent(name, type);
            if (before != null && before != type) {
                throw new IllegalStateException("Two classes have the schema name " + name + ": " + before.getName() + " and "
                        + type.getName() + ". Give one of them @Schema(name = ...)");
            }
            return name;
        }
    }

    /**
     * The name of a type for the client: Currency → "Currency", Order.Status → "OrderStatus", TreasuryInfo.Entry →
     * "TreasuryInfoEntry"; but Received.ReceivedItem → "ReceivedItem" and GuildBoards.GuildBoard → "GuildBoard", where the
     * outer name is in the inner one already.
     */
    static String typeName(Class<?> type) {
        Class<?> outer = type.getEnclosingClass();
        if (outer == null) {
            return type.getSimpleName();
        }
        String inner = type.getSimpleName();
        String stem = outer.getSimpleName().endsWith("s") ? outer.getSimpleName().substring(0, outer.getSimpleName().length() - 1)
                : outer.getSimpleName();
        return inner.startsWith(stem) ? inner : outer.getSimpleName() + inner;
    }

    private static boolean notNull(Annotation[] annotations) {
        if (annotations != null) {
            for (Annotation annotation : annotations) {
                String name = annotation.annotationType().getSimpleName();
                if (name.equals("NotNull") || name.equals("NotBlank") || name.equals("NotEmpty")) {
                    return true;
                }
            }
        }
        return false;
    }
}
