package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.common.security.CurrentAccount;
import io.tanio.lobby.admin.application.AdminGuildService;
import io.tanio.lobby.guild.application.GuildMatchInfo;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** docs/backend/administration.md, section 4.5, step 4g: one guild match, and its end by an admin (D175). */
@Tag(name = "admin: guilds")
@RestController
@RequestMapping("/api/v1/admin/lobby/guild-matches")
@RequiredArgsConstructor
public class AdminGuildMatchController {

    private final AdminGuildService guilds;

    @Operation(summary = "A guild match with its sides (rating, points, treasury) and its starters (played, kills, seconds)")
    @GetMapping("/{id}")
    GuildMatchInfo details(@PathVariable("id") long id) {
        return guilds.match(id);
    }

    @Operation(summary = "End an open guild match (CREATED or RESERVED) as VOID, without rewards; the squads may form again."
            + " Its room plays on to nobody's gain; a later result changes nothing in the lobby")
    @PostMapping("/{id}/void")
    GuildMatchInfo voidMatch(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody ReasonRequest request,
            HttpServletRequest http) {
        return guilds.voidMatch(AdminCall.of(adminId, http, request), id);
    }
}
