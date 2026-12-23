package io.tanio.player.shop.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.player.shop.application.GuildFeeService;
import io.tanio.player.wallet.application.WalletInfo;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** For lobby-service only, with X-Internal-Token; nginx never forwards /internal/**. */
@Tag(name = "internal: guild fee")
@RestController
@RequestMapping("/internal/players")
@RequiredArgsConstructor
public class GuildFeeController {

    private final GuildFeeService fees;

    @Operation(summary = "Take the fee of a new guild once per guild id (the same call again takes nothing); checks name and tag first")
    @PostMapping("/{id}/guild-fee")
    WalletInfo pay(@PathVariable("id") Long accountId, @Valid @RequestBody GuildFeeRequest request) {
        return fees.pay(accountId, request.getGuildId(), request.getBlue(), request.getName(), request.getTag());
    }
}
