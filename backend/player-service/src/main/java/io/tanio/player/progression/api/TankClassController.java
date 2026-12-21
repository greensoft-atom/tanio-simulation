package io.tanio.player.progression.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.progression.application.TankClassService;
import io.tanio.player.progression.application.TankClassesInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "tank classes")
@RestController
@RequestMapping("/api/v1/me/tank-classes")
@RequiredArgsConstructor
public class TankClassController {

    private final TankClassService tankClasses;
    private final IdempotentRequests requests;

    @Operation(summary = "My tank classes: unlocked, available now, free choices")
    @GetMapping
    TankClassesInfo tankClasses(@CurrentAccount Long accountId) {
        return tankClasses.info(accountId);
    }

    @Operation(summary = "Unlock a class with a free choice. With gems: buy its offer in the shop")
    @PostMapping("/{classId}/unlock")
    TankClassesInfo unlock(@CurrentAccount Long accountId, @PathVariable("classId") String classId,
            @RequestHeader(IdempotentRequests.HEADER) String key) {
        return requests.once(accountId, key, "POST /me/tank-classes/{classId}/unlock", classId, TankClassesInfo.class,
                () -> tankClasses.choose(accountId, classId));
    }
}
