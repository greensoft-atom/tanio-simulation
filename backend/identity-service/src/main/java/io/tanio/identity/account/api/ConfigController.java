package io.tanio.identity.account.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.tanio.identity.account.application.AccessGate;
import io.tanio.identity.account.application.ClientConfig;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ConfigController {

    private final AccessGate gate;

    @Operation(summary = "Ask this first, before the login: lowest client version, maintenance, version of the game rules")
    @SecurityRequirements
    @GetMapping("/config")
    ClientConfig config() {
        return gate.config();
    }
}
