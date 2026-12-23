package io.tanio.lobby.contest.application;

import io.tanio.common.data.Json;
import io.tanio.common.data.Transactions;
import io.tanio.lobby.contest.domain.BracketStatus;
import io.tanio.lobby.contest.domain.Contest;
import io.tanio.lobby.contest.domain.ContestBracket;
import io.tanio.lobby.contest.domain.ContestBracketRepository;
import io.tanio.lobby.contest.domain.ContestRepository;
import io.tanio.lobby.contest.domain.ContestStatus;
import io.tanio.lobby.contest.domain.TournamentRules;
import io.tanio.lobby.guild.application.GuildMatches;
import io.tanio.lobby.live.application.TournamentGames;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * The games of the tournament squads (D186): stored only while their slot is due for that game, in one transaction with the
 * tournament's lock first, so the runner's decisions and the starts never cross. It needs nothing of the squads, so the squads may
 * need it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TournamentMatches implements TournamentGames {

    private final ContestRepository contests;
    private final ContestBracketRepository brackets;
    private final GuildMatches matches;
    private final Json json;
    private final Transactions transactions;

    @Override
    public GuildMatches.Created store(Key key, List<GuildMatches.Side> sides) {
        return transactions.run(() -> {
            Optional<Contest> c = contests.lockById(key.getContestId()).filter(x -> x.getStatus() == ContestStatus.RUNNING);
            ContestBracket b = c.isPresent() ? slot(key).orElse(null) : null;
            if (b == null || b.getStatus() != BracketStatus.DUE || b.gameNo() != key.getGameNo() || sides.size() != 2
                    || !Objects.equals(b.getGuildA(), sides.get(0).getGuildId())
                    || !Objects.equals(b.getGuildB(), sides.get(1).getGuildId())) {
                log.info("Contest {}: game {} isn't due any more, its squads don't start", key.getContestId(), key);
                return null;
            }
            TournamentRules rules = TournamentRules.read(json.tree(c.get().getRules()));
            GuildMatches.Created created = matches.createForContest(new GuildMatches.ContestGame(key.getContestId(), key.getRound(),
                    key.getSlot(), key.getGameNo(), rules.getPlayersPerSide(), rules.getRuleSet(), rules.getStatPolicy()), sides);
            b.playing();
            return created;
        });
    }

    @Override
    public void notStarted(Key key, long guildMatchId, boolean noRoom) {
        transactions.run(() -> {
            contests.lockById(key.getContestId()); // the tournament first, as every change of its bracket
            if (matches.notStarted(guildMatchId, noRoom)) { // not when an admin ended it meanwhile: the runner sees that end
                slot(key).filter(b -> b.getStatus() == BracketStatus.PLAYING && b.gameNo() == key.getGameNo())
                        .ifPresent(ContestBracket::due);
            }
        });
    }

    private Optional<ContestBracket> slot(Key key) {
        return brackets.findById(new ContestBracket.Key(key.getContestId(), key.getRound(), key.getSlot()));
    }
}
