package io.tanio.ranking.stats.application;

import io.tanio.common.error.ApiException;
import io.tanio.game.result.EndReason;
import io.tanio.game.result.LifeResult;
import io.tanio.ranking.boards.application.CardService;
import io.tanio.ranking.stats.domain.PlayerStats;
import io.tanio.ranking.stats.domain.PlayerStatsRepository;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Totals per player and mode (ranking.md §4). */
@Service
@RequiredArgsConstructor
public class StatsService {

    private final PlayerStatsRepository stats;
    private final CardService cards;

    /** One stored result (ranking.md §4): a life, unless it's the empty final life of a match; a win if it pays one (D171). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void addResult(LifeResult r) {
        boolean died = EndReason.KILLED.name().equals(r.getEndReason());
        stats.add(r.getAccountId(), r.getMode(), r.emptyFinal() ? 0 : 1, r.qualifiedWin() ? 1 : 0, r.getKills(), died ? 1 : 0,
                r.getScore(), r.getActiveSeconds());
    }

    /** A deleted account: 404, like its public card (D109). A banned one is shown. */
    public StatsInfo of(long accountId) {
        if (cards.isDeleted(accountId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "PLAYER_NOT_FOUND", "There's no player " + accountId);
        }
        List<StatsInfo.ModeStats> modes = new ArrayList<>();
        long games = 0;
        long wins = 0;
        long kills = 0;
        long deaths = 0;
        long best = 0;
        long seconds = 0;
        for (PlayerStats s : stats.findByAccountIdOrderByMode(accountId)) {
            modes.add(new StatsInfo.ModeStats(s.getMode(), s.getGames(), s.getWins(), s.getKills(), s.getDeaths(), s.getBestScore(),
                    s.getPlaySeconds()));
            games += s.getGames();
            wins += s.getWins();
            kills += s.getKills();
            deaths += s.getDeaths();
            best = Math.max(best, s.getBestScore());
            seconds += s.getPlaySeconds();
        }
        return new StatsInfo(accountId, new StatsInfo.ModeStats("ALL", games, wins, kills, deaths, best, seconds), modes);
    }
}
