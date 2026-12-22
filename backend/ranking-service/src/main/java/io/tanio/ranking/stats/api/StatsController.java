package io.tanio.ranking.stats.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.security.CurrentAccount;
import io.tanio.ranking.stats.application.StatsInfo;
import io.tanio.ranking.stats.application.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "statistics")
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService stats;

    @Operation(summary = "My totals per mode: lives, kills (without bots), deaths, best score, seconds played")
    @GetMapping("/me/stats")
    StatsInfo mine(@CurrentAccount Long accountId) {
        return stats.of(accountId);
    }

    @Operation(summary = "The totals of another player. 404 for a deleted account")
    @GetMapping("/players/{id}/stats")
    StatsInfo of(@PathVariable("id") long id) {
        return stats.of(id);
    }
}
