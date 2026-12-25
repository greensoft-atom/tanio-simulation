package io.tanio.player.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.admin.application.AdminContentService;
import io.tanio.player.liveops.application.QuestInfo;
import java.util.List;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** docs/backend/administration.md, section 4.3, "Content": quests (liveops.md §2, D160). */
@Tag(name = "admin: quests")
@RestController
@RequestMapping("/api/v1/admin/player/quests")
@RequiredArgsConstructor
public class AdminQuestController {

    private final AdminContentService content;

    @Operation(summary = "Every quest, also switched-off ones: daily first, then by sort and id")
    @GetMapping
    List<QuestInfo> all() {
        return content.quests();
    }

    @Operation(summary = "A new quest. The code is unique, so a second click gives 409 QUEST_CODE_TAKEN. A mode must be one that the"
            + " game-server has (QUEST_MODE_NOT_READY); the two guild match objectives aren't counted yet (QUEST_OBJECTIVE_NOT_READY)")
    @PostMapping
    QuestInfo create(@CurrentAccount Long adminId, @Valid @RequestBody QuestRequest request, HttpServletRequest http) {
        return content.createQuest(AdminCall.of(adminId, http, request), request.toChange());
    }

    @Operation(summary = "Change the title, lowest level, weight, sort or switch. Send the complete quest as GET gives it: code, kind,"
            + " objective, mode, target, reward and prevQuestId are fixed. For another one make a new quest and switch this one off")
    @PutMapping("/{id}")
    QuestInfo change(@CurrentAccount Long adminId, @PathVariable("id") Long id, @Valid @RequestBody QuestRequest request,
            HttpServletRequest http) {
        return content.changeQuest(AdminCall.of(adminId, http, request), id, request.toChange());
    }
}
