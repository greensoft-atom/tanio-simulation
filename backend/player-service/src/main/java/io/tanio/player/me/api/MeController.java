package io.tanio.player.me.api;

import io.swagger.v3.oas.annotations.Operation;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.me.application.MeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class MeController {

    private final MeService me;

    @Operation(summary = "My profile: name, level, cannon, gems and loadout")
    @GetMapping
    MeResponse me(@CurrentAccount Long accountId) {
        return MeResponse.of(me.myProfile(accountId));
    }
}
