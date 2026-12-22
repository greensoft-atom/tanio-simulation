package io.tanio.ranking.boards.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.security.CurrentAccount;
import io.tanio.ranking.boards.application.BoardPage;
import io.tanio.ranking.boards.application.BoardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "leaderboards")
@RestController
@RequestMapping("/api/v1/leaderboards")
@RequiredArgsConstructor
public class LeaderboardController {

    private final BoardService boards;

    @Operation(summary = "A board: score (best life) or kills (sum) per mode and period, or level. The top and my rank")
    @GetMapping("/{board}")
    BoardPage board(@CurrentAccount Long accountId, @PathVariable("board") String board,
            @RequestParam(name = "mode", required = false) String mode,
            @RequestParam(name = "period", defaultValue = "week") String period,
            @RequestParam(name = "limit", defaultValue = "50") int limit) {
        return boards.read(board, mode, period, limit, accountId);
    }
}
