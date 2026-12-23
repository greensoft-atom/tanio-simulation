package io.tanio.ranking.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.ranking.boards.application.BoardService;
import io.tanio.ranking.results.application.LifeDetails;
import io.tanio.ranking.results.application.MatchDetails;
import io.tanio.ranking.results.application.MatchInfo;
import io.tanio.ranking.results.application.MatchService;
import io.tanio.ranking.results.application.ResultService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** administration.md §4.4: the results and matches of a player, a match, and clearing a cheater's boards. */
@Service
@RequiredArgsConstructor
public class AdminRankingService {

    private final ResultService results;
    private final MatchService matches;
    private final BoardService boards;
    private final AdminAudit audit;
    private final Transactions transactions;

    public PageResponse<LifeDetails> results(long accountId, PageQuery page) {
        return results.details(accountId, page);
    }

    public PageResponse<MatchInfo> matchResults(long accountId, PageQuery page) {
        return matches.of(accountId, page);
    }

    public MatchDetails match(String matchId) {
        return matches.details(matchId);
    }

    /** Deletes the player's entries of every board and period, for good. Statistics and lives stay. */
    public int clearBoards(AdminCall by, long accountId) {
        return transactions.run(() -> {
            int deleted = boards.clear(accountId);
            audit.write(by, "BOARDS_CLEAR", "ACCOUNT", accountId, "entries", deleted);
            return deleted;
        });
    }
}
