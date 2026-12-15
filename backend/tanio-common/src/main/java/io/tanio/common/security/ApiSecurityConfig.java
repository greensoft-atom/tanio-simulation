package io.tanio.common.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.common.error.ErrorResponse;
import java.io.IOException;
import javax.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;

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

    private final ObjectMapper json;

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
                        .authenticationEntryPoint(loginNeeded)
                        .jwt(j -> j.jwtAuthenticationConverter(rolesFromToken())))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(loginNeeded)
                        .accessDeniedHandler((request, response, denied) ->
                                write(response, HttpStatus.FORBIDDEN, "FORBIDDEN", "Not allowed for this account")))
                .build();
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
