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
import io.tanio.lobby.contest.application.TournamentRunner;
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
    private final TournamentRunner runner;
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
        runner.cancelled(contestId); // a tournament's squads close
        return contests.details(contestId);
    }

    /** A slot of a tournament is decided (D186); then the tournament runs at once: the next slot, its squads, or the end. */
    public List<Tournaments.SlotInfo> decide(AdminCall by, long contestId, int round, int slot, long winnerGuildId) {
        transactions.run(() -> {
            Long voided = runner.decideByAdmin(contestId, round, slot, winnerGuildId);
            audit.write(by, "CONTEST_SLOT_DECIDE", "CONTEST", contestId, "round", round, "slot", slot, "winnerGuildId", winnerGuildId,
                    "voidedGuildMatchId", voided);
        });
        runner.runOne(contestId);
        return tournaments.bracketOf(contestId);
    }

    /** A slot of a tournament plays again from its first game (D186); then the tournament runs at once: its squads open. */
    public List<Tournaments.SlotInfo> replay(AdminCall by, long contestId, int round, int slot) {
        transactions.run(() -> {
            Long voided = runner.replayByAdmin(contestId, round, slot);
            audit.write(by, "CONTEST_SLOT_REPLAY", "CONTEST", contestId, "round", round, "slot", slot, "voidedGuildMatchId", voided);
        });
        runner.runOne(contestId);
        return tournaments.bracketOf(contestId);
    }
}
