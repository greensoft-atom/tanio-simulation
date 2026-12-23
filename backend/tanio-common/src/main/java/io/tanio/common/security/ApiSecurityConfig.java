package io.tanio.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.error.ErrorResponse;
import io.tanio.common.web.RequestIdFilter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import javax.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Login check of every service. Each request needs the access token of identity-service
 * ("Authorization: Bearer ..."), except the {@link PublicPaths} of the service.
 * The token is checked with the public key, so no call to identity-service is needed.
 */
@Configuration
@RequiredArgsConstructor
public class ApiSecurityConfig {

    private static final String[] ALWAYS_OPEN = {
        "/error", "/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"
    };

    private static final String INTERNAL_TOKEN_HEADER = "X-Internal-Token";

    private final ObjectMapper json;

    /**
     * Calls between our own services: no player token, but a secret that only our servers know (tanio.properties).
     * nginx never forwards this path from outside.
     */
    @Bean
    @Order(1)
    SecurityFilterChain internalSecurity(HttpSecurity http, @Value("${tanio.internal-token:}") String token) throws Exception {
        if (token.isEmpty()) {
            throw new IllegalStateException("tanio.internal-token is missing in tanio.properties. Run \"1 setup\" in Eclipse or env/db.sh setup");
        }
        byte[] expected = token.getBytes(StandardCharsets.UTF_8);
        return http
                .antMatcher("/internal/**")
                .csrf(c -> c.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.anyRequest().access((user, context) -> {
                    String sent = context.getRequest().getHeader(INTERNAL_TOKEN_HEADER);
                    return new AuthorizationDecision(sent != null && MessageDigest.isEqual(expected, sent.getBytes(StandardCharsets.UTF_8)));
                }))
                .exceptionHandling(e -> e.authenticationEntryPoint((request, response, denied) ->
                        write(response, HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", INTERNAL_TOKEN_HEADER + " is missing or wrong")))
                .build();
    }

    /**
     * For the client that calls another service: the secret, and the id of the request that is being handled, so both logs show
     * the same id.
     */
    public static RestTemplateBuilder withInternalToken(RestTemplateBuilder builder, String token) {
        return builder.defaultHeader(INTERNAL_TOKEN_HEADER, token)
                .additionalInterceptors((request, body, execution) -> {
                    String id = RequestIdFilter.currentId();
                    if (id != null && !request.getHeaders().containsKey(RequestIdFilter.HEADER)) {
                        request.getHeaders().set(RequestIdFilter.HEADER, id);
                    }
                    return execution.execute(request, body);
                });
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, PublicPaths publicPaths) throws Exception {
        AuthenticationEntryPoint loginNeeded = (request, response, e) ->
                write(response, HttpStatus.UNAUTHORIZED, "AUTH_REQUIRED", "Login needed: the access token is missing, wrong or expired");
        return http
                .csrf(c -> c.disable()) // no cookies, so no CSRF
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .antMatchers(ALWAYS_OPEN).permitAll()
                        .antMatchers(publicPaths.getPatterns()).permitAll()
                        .antMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .bearerTokenResolver(withoutTokenOn(publicPaths))
                        .authenticationEntryPoint(loginNeeded)
                        .jwt(j -> j.jwtAuthenticationConverter(rolesFromToken())))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(loginNeeded)
                        .accessDeniedHandler((request, response, denied) ->
                                write(response, HttpStatus.FORBIDDEN, "FORBIDDEN", "Not allowed for this account")))
                .build();
    }

    /**
     * A public path ignores the access token: an old token that the client still sends there (for example to the news on the title
     * screen) must not turn the answer into 401.
     */
    private static BearerTokenResolver withoutTokenOn(PublicPaths publicPaths) {
        List<RequestMatcher> open = new ArrayList<>();
        for (String pattern : ALWAYS_OPEN) {
            open.add(new AntPathRequestMatcher(pattern));
        }
        for (String pattern : publicPaths.getPatterns()) {
            open.add(new AntPathRequestMatcher(pattern));
        }
        DefaultBearerTokenResolver standard = new DefaultBearerTokenResolver();
        return request -> open.stream().anyMatch(matcher -> matcher.matches(request)) ? null : standard.resolve(request);
    }

    private static JwtAuthenticationConverter rolesFromToken() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    private void write(HttpServletResponse response, HttpStatus status, String code, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(response.getOutputStream(), ErrorResponse.of(code, message));
    }
}
