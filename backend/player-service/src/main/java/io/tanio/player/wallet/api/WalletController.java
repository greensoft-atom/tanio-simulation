package io.tanio.player.wallet.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageResponse;
import io.tanio.player.wallet.application.WalletEntry;
import io.tanio.player.wallet.application.WalletInfo;
import io.tanio.player.wallet.application.WalletService;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "wallet")
@RestController
@RequestMapping("/api/v1/me/wallet")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService wallets;
    private final IdempotentRequests requests;

    @Operation(summary = "My gems")
    @GetMapping
    WalletResponse wallet(@CurrentAccount Long accountId) {
        WalletInfo info = wallets.info(accountId);
        return new WalletResponse(info.getBlue(), info.getRed(), wallets.bluePerRed());
    }

    @Operation(summary = "My gem history, newest first")
    @GetMapping("/history")
    PageResponse<WalletEntry> history(@CurrentAccount Long accountId,
            @RequestParam(name = "cursor", required = false) Long cursor,
            @RequestParam(name = "limit", required = false) Integer limit) {
        return wallets.history(accountId, cursor, PageResponse.limit(limit));
    }

    @Operation(summary = "Turn red gems into blue ones. The answer has the new balances")
    @PostMapping("/convert")
    WalletInfo convert(@CurrentAccount Long accountId, @RequestHeader(IdempotentRequests.HEADER) String key,
            @Valid @RequestBody ConvertRequest request) {
        return requests.once(accountId, key, "POST /me/wallet/convert", request, WalletInfo.class,
                () -> wallets.convert(accountId, request.getRedAmount(), request.getExpectedBlue(), key));
    }
}
