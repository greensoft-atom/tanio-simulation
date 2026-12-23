package io.tanio.lobby.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.common.data.IdempotentRequests;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.lobby.admin.application.AdminGuildService;
import io.tanio.lobby.guild.application.ChallengeInfo;
import io.tanio.lobby.guild.application.GuildAdminInfo;
import io.tanio.lobby.guild.application.GuildMatchInfo;
import io.tanio.lobby.guild.application.TreasuryInfo;
import java.util.List;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** docs/backend/administration.md, section 4.5, step 3e: guilds. Every change has an audit row; the members get guild.updated. */
@Tag(name = "admin: guilds")
@RestController
@RequestMapping("/api/v1/admin/lobby/guilds")
@RequiredArgsConstructor
public class AdminGuildController {

    private final AdminGuildService guilds;
    private final IdempotentRequests requests;

    @Operation(summary = "Guilds of every status by id, or name or tag starting so; at most 50, the newest first")
    @GetMapping
    List<GuildAdminInfo> search(@RequestParam(name = "query", required = false) String query) {
        return guilds.search(query);
    }

    @Operation(summary = "A guild with all members (also banned ones), its open requests and invites")
    @GetMapping("/{id}")
    GuildAdminInfo details(@PathVariable("id") long id) {
        return guilds.details(id);
    }

    @Operation(summary = "Replace a bad name or tag. Tanks in rooms keep the old tag until their next ticket")
    @PostMapping("/{id}/rename")
    GuildAdminInfo rename(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody GuildRenameRequest request,
            HttpServletRequest http) {
        return guilds.rename(AdminCall.of(adminId, http, request), id, request.getName(), request.getTag());
    }

    @Operation(summary = "Make a member the leader; the old leader becomes a vice, or a member if there are 2 vices")
    @PostMapping("/{id}/leader")
    GuildAdminInfo leader(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody GuildLeaderRequest request,
            HttpServletRequest http) {
        return guilds.leader(AdminCall.of(adminId, http, request), id, request.getAccountId());
    }

    @Operation(summary = "The treasury of a guild and its ledger, newest first (also of a disbanded guild)")
    @GetMapping("/{id}/treasury")
    TreasuryInfo treasury(@PathVariable("id") long id, PageQuery page) {
        return guilds.treasury(id, page);
    }

    @Operation(summary = "Give or take blue gems of a guild's treasury, for corrections. It can't go below 0")
    @PostMapping("/{id}/treasury")
    TreasuryInfo correctTreasury(@CurrentAccount Long adminId, @PathVariable("id") long id,
            @RequestHeader(IdempotentRequests.HEADER) String key, @Valid @RequestBody TreasuryChangeRequest request,
            HttpServletRequest http) {
        return requests.once(adminId, key, "POST /admin/lobby/guilds/" + id + "/treasury", request, TreasuryInfo.class,
                () -> guilds.correctTreasury(AdminCall.of(adminId, http, request), id, request.getAmount()));
    }

    @Operation(summary = "The guild matches of a guild (Guild War, D175), newest first, with their sides")
    @GetMapping("/{id}/matches")
    PageResponse<GuildMatchInfo> matches(@PathVariable("id") long id, PageQuery page) {
        return guilds.matches(id, page);
    }

    @Operation(summary = "The 50 newest challenges that the guild sent or got")
    @GetMapping("/{id}/challenges")
    List<ChallengeInfo> challenges(@PathVariable("id") long id) {
        return guilds.challenges(id);
    }

    @Operation(summary = "Send every active and disbanded guild and the members of the active ones to player-service and ranking"
            + " again: once after the deploy of step 4f, or when tags are wrong; with leavers also every player who left a guild."
            + " Harmless to repeat")
    @PostMapping("/send-cards")
    AdminGuildService.CardsSent sendCards(@CurrentAccount Long adminId, @Valid @RequestBody SendCardsRequest request,
            HttpServletRequest http) {
        return guilds.sendCards(AdminCall.of(adminId, http, request), request.isLeavers());
    }

    @Operation(summary = "End a guild: all members leave without the 24 h wait; the treasury is written off; name and tag are free again")
    @PostMapping("/{id}/disband")
    GuildAdminInfo disband(@CurrentAccount Long adminId, @PathVariable("id") long id, @Valid @RequestBody ReasonRequest request,
            HttpServletRequest http) {
        return guilds.disband(AdminCall.of(adminId, http, request), id);
    }
}
