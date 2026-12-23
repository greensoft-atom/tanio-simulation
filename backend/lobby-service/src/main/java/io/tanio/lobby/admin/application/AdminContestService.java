package io.tanio.lobby.admin.application;

import io.tanio.common.admin.AdminAudit;
import io.tanio.common.admin.AdminCall;
import io.tanio.common.data.Transactions;
import io.tanio.common.web.PageQuery;
import io.tanio.common.web.PageResponse;
import io.tanio.lobby.contest.application.ContestForm;
import io.tanio.lobby.contest.application.ContestInfo;
import io.tanio.lobby.contest.application.ContestStanding;
import io.tanio.lobby.contest.application.Contests;
import io.tanio.lobby.contest.application.Tournaments;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Admin endpoints of the contests (administration.md §4.5, D184, D185, D186): every change with its audit row, in the same
 * transaction.
 */
@Service
@RequiredArgsConstructor
public class AdminContestService {

    private final Contests contests;
    private final Tournaments tournaments;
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

    public List<Tournaments.EntryInfo> entries(long contestId) {
        return tournaments.entriesOf(contestId);
    }

    public List<Tournaments.SlotInfo> bracket(long contestId) {
        return tournaments.bracketOf(contestId);
    }

    /** A new points event or tournament, a draft (D185, D186). */
    public ContestInfo create(AdminCall by, String type, ContestForm form) {
        long contestId = transactions.run(() -> {
            ContestInfo made = contests.create(type, form, by.getAdminId());
            audit.write(by, "CONTEST_CREATE", "CONTEST", made.getContestId(), "type", made.getType(), "name", made.getName(),
                    "rules", made.getRules(), "prizes", made.getPrizes(), "minGuildLevel", made.getMinGuildLevel(), "maxGuilds",
                    made.getMaxGuilds(), "registrationOpensAt", made.getRegistrationOpensAt(), "registrationClosesAt",
                    made.getRegistrationClosesAt(), "startsAt", made.getStartsAt(), "endsAt", made.getEndsAt());
            return made.getContestId();
        });
        return contests.details(contestId);
    }

    /** What the form leaves out stays; the audit row has the old and the new values of what it gives. */
    public ContestInfo change(AdminCall by, long contestId, ContestForm form) {
        transactions.run(() -> {
            ContestInfo before = contests.change(contestId, form);
            audit.write(by, "CONTEST_UPDATE", "CONTEST", contestId, "name", before.getName(), "prizes", before.getPrizes(),
                    "rules", before.getRules(), "minGuildLevel", before.getMinGuildLevel(), "maxGuilds", before.getMaxGuilds(),
                    "registrationOpensAt", before.getRegistrationOpensAt(), "registrationClosesAt", before.getRegistrationClosesAt(),
                    "startsAt", before.getStartsAt(), "endsAt", before.getEndsAt(), "new", form);
        });
        return contests.details(contestId);
    }

    public ContestInfo publish(AdminCall by, long contestId) {
        transactions.run(() -> {
            ContestInfo before = contests.publish(contestId);
            audit.write(by, "CONTEST_PUBLISH", "CONTEST", contestId, "status", before.getStatus(), "startsAt", before.getStartsAt(),
                    "countsFrom", contests.details(contestId).getStartsAt(), "endsAt", before.getEndsAt());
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
