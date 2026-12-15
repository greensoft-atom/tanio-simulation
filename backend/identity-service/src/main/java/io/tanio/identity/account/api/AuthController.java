package io.tanio.identity.account.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.tanio.identity.account.application.AuthService;
import io.tanio.identity.account.application.LoginTokens;
import io.tanio.identity.account.domain.ClientInfo;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService auth;

    @Operation(summary = "Create an account. Then log in with the same username and password.")
    @SecurityRequirements
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    RegisterResponse register(@Valid @RequestBody RegisterRequest request) {
        return new RegisterResponse(auth.register(request.getUsername(), request.getPassword()));
    }

    @Operation(summary = "Log in. Send the access token with every other request: Authorization: Bearer <accessToken>")
    @SecurityRequirements
    @PostMapping("/login")
    LoginResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        LoginTokens tokens = auth.login(request.getUsername(), request.getPassword(),
                new ClientInfo(request.getClientVersion(), request.getDeviceInfo(), http.getRemoteAddr()));
        return new LoginResponse(tokens.getAccessToken(), tokens.getRefreshToken(), tokens.getExpiresIn(), tokens.getAccountId());
    }
}
