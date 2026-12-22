package io.tanio.ranking.results.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.ranking.results.application.LifeInfo;
import io.tanio.ranking.results.application.ResultService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "statistics")
@RestController
@RequestMapping("/api/v1/me/matches")
@RequiredArgsConstructor
public class MatchController {

    private final ResultService results;

    @Operation(summary = "My lives of the last 35 days, newest first. The next page: ?cursor=(nextCursor)")
    @GetMapping
    PageResponse<LifeInfo> mine(@CurrentAccount Long accountId, PageQuery page) {
        return results.mine(accountId, page);
    }
}
