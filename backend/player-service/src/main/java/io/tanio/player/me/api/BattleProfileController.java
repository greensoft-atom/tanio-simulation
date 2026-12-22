package io.tanio.player.me.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.player.me.application.BattleProfile;
import io.tanio.player.me.application.BattleProfileService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** For lobby-service only, with X-Internal-Token; nginx never forwards /internal/**. */
@Tag(name = "internal: battle profile")
@RestController
@RequestMapping("/internal/players")
@RequiredArgsConstructor
public class BattleProfileController {

    private final BattleProfileService battleProfiles;

    @Operation(summary = "Name, level, badges, bonus per stat, classes and look for a join ticket. Creates the player if needed")
    @GetMapping("/{id}/battle-profile")
    BattleProfile battleProfile(@PathVariable("id") Long accountId) {
        return battleProfiles.get(accountId);
    }
}
