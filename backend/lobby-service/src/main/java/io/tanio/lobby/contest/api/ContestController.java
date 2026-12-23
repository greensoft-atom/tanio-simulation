package io.tanio.lobby.contest.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.security.CurrentAccount;
import io.tanio.lobby.contest.application.ContestViews;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** docs/backend/http-api.md, guild contests (guild-battles.md §5, D184): what every player may see of them. */
@Tag(name = "social: guild contests")
@RestController
@RequestMapping("/api/v1/social/contests")
@RequiredArgsConstructor
public class ContestController {

    private final ContestViews views;

    @Operation(summary = "The contests that run (also while their prizes are paid), that come, and the last 10 that ended")
    @GetMapping
    ContestViews.ContestList list() {
        return views.list();
    }

    @Operation(summary = "One contest: rules, prizes, the first 100 (a running season: the order now, read again after 30 s, with the"
            + " prize each place would get; from the close: the places) and my guild with its place or the ranked wars it still needs")
    @GetMapping("/{id}")
    ContestViews.ContestView view(@CurrentAccount Long me, @PathVariable("id") long id) {
        return views.view(me, id);
    }
}
