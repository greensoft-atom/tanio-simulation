package io.tanio.lobby.guild.application;

import io.tanio.common.data.NightlyCheck;
import io.tanio.common.data.PurgeRules;
import io.tanio.lobby.guild.domain.GuildRepository;
import io.tanio.lobby.guild.domain.GuildStatus;
import io.tanio.lobby.guild.domain.GuildTreasuryTxRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The numbers of a guild must match its member rows (database.md §11), its treasury the newest row of its ledger, and no guild may
 * wait for its fee for an hour: the job guild-fees asks player-service every minute, so a guild that is still CREATING then needs a
 * person.
 */
@Component
class GuildCheck implements NightlyCheck {

    static final Duration STUCK_AFTER = Duration.ofHours(1);

    private final GuildRepository guilds;
    private final GuildTreasuryTxRepository ledger;
    private final PurgeRules purge;
    private final Clock clock;

    GuildCheck(GuildRepository guilds, GuildTreasuryTxRepository ledger, PurgeRules purge, Clock clock) {
        this.guilds = guilds;
        this.ledger = ledger;
        this.purge = purge;
        this.clock = clock;
    }

    @Override
    public String name() {
        return "guilds";
    }

    @Override
    public List<String> problems() {
        List<String> problems = new ArrayList<>();
        for (GuildRepository.Mismatch m : guilds.mismatches()) {
            problems.add("guild " + m.getGuildId() + " (" + m.getStatus() + "): member_count " + m.getMemberCount() + ", " + m.getMembers()
                    + " member rows, " + m.getLeaders() + " leaders, " + m.getNamedLeaders() + " of them the leader_id:"
                    + " GET /admin/lobby/guilds/" + m.getGuildId());
        }
        guilds.findByStatusAndCreatedAtBeforeOrderById(GuildStatus.CREATING, clock.instant().minus(STUCK_AFTER))
                .forEach(g -> problems.add("guild " + g.getId() + " waits for its fee since " + g.getCreatedAt()
                        + ": what does player-service answer to POST /internal/players/" + g.getLeaderId() + "/guild-fee?"));
        for (GuildTreasuryTxRepository.WrongBalance w : ledger.wrongBalances(reliableSince())) {
            String ledgerSays = w.getTxId() == null ? "it has no guild_treasury_tx row"
                    : "its newest guild_treasury_tx row (" + w.getTxId() + ") says " + w.getBalanceAfter();
            problems.add("guild " + w.getGuildId() + ": treasury_blue " + w.getBalance() + ", but " + ledgerSays
                    + " (somebody changed a table by hand?): GET /admin/lobby/guilds/" + w.getGuildId() + "/treasury");
        }
        return problems;
    }

    /** As the wallet check: a newest row younger than the shortest purge time of the ledger is surely the newest one. */
    private Instant reliableSince() {
        int days = purge.shortestDays("guild_treasury_tx");
        return days == 0 ? Instant.EPOCH : clock.instant().minus(Duration.ofDays(days - 1L));
    }
}
