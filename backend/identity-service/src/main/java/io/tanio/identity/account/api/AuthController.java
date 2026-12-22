package io.tanio.identity.account.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.security.CurrentSession;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.identity.account.application.AccountDetails;
import io.tanio.identity.account.application.AuthService;
import io.tanio.identity.account.application.LoginTokens;
import io.tanio.identity.account.application.MyDevices;
import io.tanio.identity.account.application.SessionService;
import io.tanio.identity.account.domain.ClientInfo;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
        return sessions.refresh(request.getRefreshToken(), request.getClientVersion());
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

    @Operation(summary = "The devices where I'm logged in. currentSessionId is this device")
    @GetMapping("/sessions")
    MyDevices sessions(@CurrentAccount Long accountId, @CurrentSession Long sessionId) {
        return sessions.myDevices(accountId, sessionId);
    }

    @Operation(summary = "Log out one of my devices, for example a lost phone")
    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void endSession(@CurrentAccount Long accountId, @PathVariable Long sessionId) {
        sessions.endSession(accountId, sessionId);
    }

    @Operation(summary = "My logins of the last 90 days, newest first, also the ones with a wrong password")
    @GetMapping("/login-history")
    PageResponse<AccountDetails.Login> loginHistory(@CurrentAccount Long accountId, PageQuery page) {
        return auth.loginHistory(accountId, page);
    }

    @Operation(summary = "Delete my account, at once and for ever. Gems, items and the name are lost")
    @PostMapping("/account/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAccount(@CurrentAccount Long accountId, @Valid @RequestBody DeleteAccountRequest request) {
        auth.deleteAccount(accountId, request.getPassword());
    }
}
