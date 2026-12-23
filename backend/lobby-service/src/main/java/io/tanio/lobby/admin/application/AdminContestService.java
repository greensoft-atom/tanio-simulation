package io.tanio.lobby.admin.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.lobby.contest.application.ContestInfo;
import io.tanio.lobby.contest.application.ContestStanding;
import io.tanio.lobby.contest.application.Contests;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Admin endpoints of the contests (administration.md §4.5, D184): every change with its audit row, in the same transaction. */
@Service
@RequiredArgsConstructor
public class AdminContestService {

    private final Contests contests;
    private final AdminAudit audit;
    private final Transactions transactions;

    public PageResponse<ContestInfo> list(PageQuery page) {
        return contests.list(page);
    }

    public ContestInfo details(long contestId) {
        return contests.details(contestId);
    }

    public List<ContestStanding> standings(long contestId) {
        return contests.standings(contestId);
    }

    /** @param name null: unchanged @param prizes null: unchanged */
    public ContestInfo change(AdminCall by, long contestId, JsonNode name, JsonNode prizes) {
        transactions.run(() -> {
            ContestInfo before = contests.change(contestId, name, prizes);
            audit.write(by, "CONTEST_UPDATE", "CONTEST", contestId, "name", before.getName(), "prizes", before.getPrizes(),
                    "newName", name, "newPrizes", prizes);
        });
        return contests.details(contestId);
    }

    public ContestInfo cancel(AdminCall by, long contestId) {
        transactions.run(() -> {
            ContestInfo before = contests.cancel(contestId);
            audit.write(by, "CONTEST_CANCEL", "CONTEST", contestId, "status", before.getStatus());
        });
        return contests.details(contestId);
    }
}
