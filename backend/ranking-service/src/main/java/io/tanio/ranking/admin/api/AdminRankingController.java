package io.tanio.ranking.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.admin.ReasonRequest;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.ranking.admin.application.AdminRankingService;
import io.tanio.ranking.results.application.LifeDetails;
import io.tanio.ranking.results.application.MatchDetails;
import io.tanio.ranking.results.application.MatchInfo;
import java.util.Collections;
import java.util.Map;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * docs/backend/administration.md, section 4.4. The role ADMIN is checked in ApiSecurityConfig for all admin paths. The setting
 * season.first-day: PUT /api/v1/admin/ranking/settings/season.first-day; SeasonStartCheck keeps it a Monday and fixed once a
 * season has results.
 */
@Tag(name = "admin: results and boards")
@RestController
@RequestMapping("/api/v1/admin/ranking")
@RequiredArgsConstructor
public class AdminRankingController {

    private final AdminRankingService ranking;

    @Operation(summary = "The lives of a player of the last 35 days, newest first: also node, room, exp earned, killer, arrival")
    @GetMapping("/players/{id}/results")
    PageResponse<LifeDetails> results(@PathVariable("id") long id, PageQuery page) {
        return ranking.results(id, page);
    }

    @Operation(summary = "The matches of a player of the last 35 days, newest first (as GET /me/match-results)")
    @GetMapping("/players/{id}/match-results")
    PageResponse<MatchInfo> matchResults(@PathVariable("id") long id, PageQuery page) {
        return ranking.matchResults(id, page);
    }

    @Operation(summary = "One match: node, room, end, winner, counted, and every player in the room at its end. 404 MATCH_NOT_FOUND")
    @GetMapping("/matches/{matchId}")
    MatchDetails match(@PathVariable("matchId") String matchId) {
        return ranking.match(matchId);
    }

    @Operation(summary = "Delete the player's entries on every board and period, for good (a cheater). Statistics stay")
    @PostMapping("/players/{id}/clear-boards")
    Map<String, Integer> clearBoards(@CurrentAccount Long adminId, @PathVariable("id") long id,
            @Valid @RequestBody ReasonRequest request, HttpServletRequest http) {
        return Collections.singletonMap("deleted", ranking.clearBoards(AdminCall.of(adminId, http, request), id));
    }
}
