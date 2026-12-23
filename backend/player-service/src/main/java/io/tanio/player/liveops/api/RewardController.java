package io.tanio.player.liveops.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.liveops.application.ClaimResult;
import io.tanio.player.liveops.application.RewardBoxService;
import io.tanio.player.liveops.application.RewardsInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Reward boxes (liveops.md §3). */
@Tag(name = "rewards")
@RestController
@RequestMapping("/api/v1/me/rewards")
@RequiredArgsConstructor
public class RewardController {

    private final RewardBoxService boxes;
    private final IdempotentRequests requests;

    @Operation(summary = "My open reward boxes, newest first, and the login calendar. Call it after each login and when a game day"
            + " starts: it makes the boxes that are due (daily gift, birthday, campaigns)")
    @GetMapping
    RewardsInfo open(@CurrentAccount Long accountId) {
        return boxes.open(accountId);
    }

    @Operation(summary = "Claim one box, with an Idempotency-Key: a repeat gets the first answer. 409 REWARD_CLAIMED if it was claimed"
            + " before, REWARD_EXPIRED if it is too late")
    @PostMapping("/{id}/claim")
    ClaimResult claim(@CurrentAccount Long accountId, @PathVariable("id") Long id, @RequestHeader(IdempotentRequests.HEADER) String key) {
        return requests.once(accountId, key, "POST /me/rewards/{id}/claim", id, ClaimResult.class, () -> boxes.claim(accountId, id));
    }
}
