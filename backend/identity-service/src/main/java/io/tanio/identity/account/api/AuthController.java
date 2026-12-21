package io.tanio.identity.account.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.security.CurrentSession;
import io.tanio.identity.account.application.AuthService;
import io.tanio.identity.account.application.LoginTokens;
import io.tanio.identity.account.application.SessionService;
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
    private final SessionService sessions;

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
    LoginTokens login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return auth.login(request.getUsername(), request.getPassword(),
                new ClientInfo(request.getClientVersion(), request.getDeviceInfo(), http.getRemoteAddr()));
    }

    @Operation(summary = "Get a new access token before the old one ends. Every refresh token works once: store the new one")
    @SecurityRequirements
    @PostMapping("/refresh")
    LoginTokens refresh(@Valid @RequestBody RefreshRequest request) {
        return sessions.refresh(request.getRefreshToken());
    }

    @Operation(summary = "Log out on this device. Then forget both tokens")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@CurrentSession Long sessionId) {
        sessions.logout(sessionId);
    }

    @Operation(summary = "Change the own password. All other devices are logged out")
    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changePassword(@CurrentAccount Long accountId, @CurrentSession Long sessionId, @Valid @RequestBody ChangePasswordRequest request) {
        auth.changePassword(accountId, sessionId, request.getOldPassword(), request.getNewPassword());
    }
}
