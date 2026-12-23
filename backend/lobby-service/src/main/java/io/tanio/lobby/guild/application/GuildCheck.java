package io.tanio.lobby.guild.application;

import io.tanio.common.data.NightlyCheck;
import io.tanio.lobby.guild.domain.GuildRepository;
import io.tanio.lobby.guild.domain.GuildStatus;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * The numbers of a guild must match its member rows (database.md §11), and no guild may wait for its fee for an hour: the job
 * guild-fees asks player-service every minute, so a guild that is still CREATING then needs a person.
 */
@Component
class GuildCheck implements NightlyCheck {

    static final Duration STUCK_AFTER = Duration.ofHours(1);

    private final GuildRepository guilds;
    private final Clock clock;

    GuildCheck(GuildRepository guilds, Clock clock) {
        this.guilds = guilds;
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
        return problems;
    }
}
