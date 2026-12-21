package io.tanio.player.progression.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.progression.application.CannonInfo;
import io.tanio.player.progression.application.CannonService;
import io.tanio.player.progression.application.UpgradeResult;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "cannon")
@RestController
@RequestMapping("/api/v1/me/features")
@RequiredArgsConstructor
public class CannonController {

    private final CannonService cannons;
    private final IdempotentRequests requests;

    @Operation(summary = "My 8 cannon features: level, bonus, and what the next level needs. "
            + "0 Max Health, 1 Health Regen, 2 Body Damage, 3 Bullet Speed, 4 Bullet Damage, 5 Reload, 6 Movement Speed, 7 Penetration")
    @GetMapping
    CannonInfo features(@CurrentAccount Long accountId) {
        return cannons.info(accountId);
    }

    @Operation(summary = "Raise one feature by one level. Costs one feature point and gems")
    @PostMapping("/{feature}/upgrade")
    UpgradeResult upgrade(@CurrentAccount Long accountId, @PathVariable("feature") int feature,
            @RequestHeader(IdempotentRequests.HEADER) String key, @Valid @RequestBody UpgradeFeatureRequest request) {
        return requests.once(accountId, key, "POST /me/features/" + feature + "/upgrade", request, UpgradeResult.class,
                () -> cannons.upgrade(accountId, feature, request.getCurrency(), request.getExpectedPrice()));
    }
}
