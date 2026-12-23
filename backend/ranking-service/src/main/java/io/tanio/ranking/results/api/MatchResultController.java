package io.tanio.ranking.results.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.ranking.results.application.MatchInfo;
import io.tanio.ranking.results.application.MatchService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "statistics")
@RestController
@RequestMapping("/api/v1/me/match-results")
@RequiredArgsConstructor
public class MatchResultController {

    private final MatchService matches;

    @Operation(summary = "My matches of the last 35 days (Domination), newest first: outcome, qualified, score. Next page: ?cursor=")
    @GetMapping
    PageResponse<MatchInfo> mine(@CurrentAccount Long accountId, PageQuery page) {
        return matches.of(accountId, page);
    }
}
