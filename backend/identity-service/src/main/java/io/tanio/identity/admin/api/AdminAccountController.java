package io.tanio.identity.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageResponse;
import io.tanio.identity.account.application.AccountDetails;
import io.tanio.identity.account.application.AccountInfo;
import io.tanio.identity.admin.application.AdminAccountService;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** docs/backend/administration.md, section 4.2. The role ADMIN is checked in ApiSecurityConfig for all admin paths. */
@Tag(name = "admin: accounts")
@RestController
@RequestMapping("/api/v1/admin/identity/accounts")
@RequiredArgsConstructor
public class AdminAccountController {

    private final AdminAccountService accounts;

    @Operation(summary = "Search accounts, newest first. The username may be only the beginning")
    @GetMapping
    PageResponse<AccountInfo> search(
            @RequestParam(name = "username", required = false) String username,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "cursor", required = false) Long cursor,
            @RequestParam(name = "limit", required = false) Integer limit) {
        return accounts.search(username, status, cursor, PageResponse.limit(limit));
    }

    @Operation(summary = "One account with its devices, bans and last logins")
    @GetMapping("/{id}")
    AccountDetails details(@PathVariable("id") Long id) {
        return accounts.details(id);
    }

    @Operation(summary = "Ban, for a time or for ever. The player is logged out on all devices")
    @PostMapping("/{id}/ban")
    AccountDetails ban(@CurrentAccount Long adminId, @PathVariable("id") Long id,
            @Valid @RequestBody BanRequest request, HttpServletRequest http) {
        return accounts.ban(call(adminId, request, http), id, request.getUntil());
    }

    @Operation(summary = "End a ban")
    @PostMapping("/{id}/unban")
    AccountDetails unban(@CurrentAccount Long adminId, @PathVariable("id") Long id,
            @Valid @RequestBody ReasonRequest request, HttpServletRequest http) {
        return accounts.unban(call(adminId, request, http), id);
    }

    @Operation(summary = "Log the player out on all devices, for example after a stolen phone")
    @PostMapping("/{id}/logout")
    AccountDetails logout(@CurrentAccount Long adminId, @PathVariable("id") Long id,
            @Valid @RequestBody ReasonRequest request, HttpServletRequest http) {
        return accounts.logout(call(adminId, request, http), id);
    }

    @Operation(summary = "New random password, shown once. Only for a player who really owns the account")
    @PostMapping("/{id}/password")
    PasswordResponse resetPassword(@CurrentAccount Long adminId, @PathVariable("id") Long id,
            @Valid @RequestBody ReasonRequest request, HttpServletRequest http) {
        return new PasswordResponse(accounts.resetPassword(call(adminId, request, http), id));
    }

    private static AdminCall call(Long adminId, ReasonRequest request, HttpServletRequest http) {
        return new AdminCall(adminId, http.getRemoteAddr(), request.getReason());
    }
}
