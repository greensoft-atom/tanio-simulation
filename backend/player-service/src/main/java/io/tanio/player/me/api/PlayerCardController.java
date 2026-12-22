package io.tanio.player.me.api;

import io.swagger.v3.oas.annotations.Operation;
import io.tanio.player.me.application.MeService;
import io.tanio.player.me.application.PlayerCard;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/players")
@RequiredArgsConstructor
public class PlayerCardController {

    private final MeService me;

    @Operation(summary = "The public card of a player: name, level, cannon, VIP level, look. The id is the account id")
    @GetMapping("/{accountId}")
    PlayerCard card(@PathVariable Long accountId) {
        return me.card(accountId);
    }
}
