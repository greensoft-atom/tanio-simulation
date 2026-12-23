package io.tanio.player.liveops.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.liveops.application.QuestClaimResult;
import io.tanio.player.liveops.application.QuestService;
import io.tanio.player.liveops.application.QuestsInfo;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Quests (liveops.md §2). Progress comes only from the results of the server. */
@Tag(name = "quests")
@RestController
@RequestMapping("/api/v1/me/quests")
@RequiredArgsConstructor
public class QuestController {

    private final QuestService quests;
    private final IdempotentRequests requests;

    @Operation(summary = "Today's daily quests (also claimed ones) and the open overall quests. The first call of a game day draws"
            + " the daily set. target and progress are in minutes for PLAY_MINUTES. lang: en or ko (English if a text is missing)")
    @GetMapping
    QuestsInfo list(@CurrentAccount Long accountId, @RequestParam(name = "lang", defaultValue = "en") String language) {
        return quests.list(accountId, language);
    }

    @Operation(summary = "Claim a completed quest, with an Idempotency-Key: a repeat gets the first answer. 409 QUEST_NOT_DONE,"
            + " QUEST_CLAIMED; 404 QUEST_NOT_FOUND if it isn't one of today's quests or an open overall quest")
    @PostMapping("/{id}/claim")
    QuestClaimResult claim(@CurrentAccount Long accountId, @PathVariable("id") Long id, @RequestHeader(IdempotentRequests.HEADER) String key) {
        return requests.once(accountId, key, "POST /me/quests/{id}/claim", id, QuestClaimResult.class, () -> quests.claim(accountId, id));
    }
}
