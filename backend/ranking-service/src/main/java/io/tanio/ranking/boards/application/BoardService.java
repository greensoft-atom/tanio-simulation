package io.tanio.ranking.boards.application;

import io.tanio.common.error.ApiException;
import io.tanio.game.data.Mode;
import io.tanio.game.result.LifeResult;
import io.tanio.ranking.boards.domain.BoardEntry;
import io.tanio.ranking.boards.domain.BoardEntryRepository;
import io.tanio.ranking.boards.domain.BoardRow;
import io.tanio.ranking.boards.domain.PeriodRow;
import io.tanio.ranking.boards.domain.PlayerCard;
import io.tanio.ranking.boards.domain.PlayerCardRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import lombok.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The boards score, kills, wins and level (ranking.md §5): written per result, read by players. */
@Service
public class BoardService {

    public static final String SCORE = "score";
    public static final String KILLS = "kills";
    /** Wins of match modes that paid (qualified, D171): the sum of the period. */
    public static final String WINS = "wins";
    public static final String LEVEL = "level";
    static final int MAX_LIMIT = 100;
    static final Duration CACHE_TIME = Duration.ofSeconds(30);
    /** Above this many entries before mine, the rank isn't counted (ranking.md §5.4). */
    static final int MAX_RANK = 10_000;

    private final BoardEntryRepository entries;
    private final PlayerCardRepository cards;
    private final Periods periods;
    private final Clock clock;
    /** The top 100 per board, mode and period key, for 30 s in this instance. */
    private final Map<String, Top> cache = new ConcurrentHashMap<>();

    public BoardService(BoardEntryRepository entries, PlayerCardRepository cards, Periods periods, Clock clock) {
        this.entries = entries;
        this.cards = cards;
        this.periods = periods;
        this.clock = clock;
    }

    /**
     * One result: its score, kills and win in every period of its end, always in this order (ranking.md §3). The empty final life
     * of a match has no score, only maybe a win. Nothing for a deleted account, which has left the boards for good.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(LifeResult r) {
        long accountId = r.getAccountId();
        if (cards.findById(accountId).map(PlayerCard::isDeleted).orElse(false)) {
            return;
        }
        String mode = r.getMode();
        List<String> keys = periods.keys(r.getEndedAt());
        Date at = Date.from(r.getEndedAt());
        if (!r.emptyFinal()) {
            for (String key : keys) {
                entries.keepBest(SCORE, mode, key, accountId, r.getScore(), at);
            }
        }
        if (r.getKills() > 0) {
            for (String key : keys) {
                entries.addUp(KILLS, mode, key, accountId, r.getKills(), at);
            }
        }
        if (r.qualifiedWin()) {
            for (String key : keys) {
                entries.addUp(WINS, mode, key, accountId, 1, at);
            }
        }
    }

    public BoardPage read(String board, String mode, String period, int limit, long me) {
        int rows = Math.max(1, Math.min(limit, MAX_LIMIT));
        if (LEVEL.equals(board)) {
            return levels(rows, me);
        }
        if (!SCORE.equals(board) && !KILLS.equals(board) && !WINS.equals(board)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "BOARD_NOT_FOUND", "There's no board '" + board + "'");
        }
        if (mode == null || Mode.ofName(mode) == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "mode: one of the game modes, for example FFA");
        }
        if (!Periods.DAY.equals(period) && !Periods.WEEK.equals(period) && !Periods.SEASON.equals(period) && !Periods.ALL.equals(period)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "period: day, week, season or all");
        }
        Instant now = clock.instant();
        Optional<String> key = periods.key(period, now);
        if (!key.isPresent()) {
            return new BoardPage(board, mode, period, null, new ArrayList<>(), null);
        }
        List<BoardPage.Entry> top = top(board, mode, key.get(), now);
        return new BoardPage(board, mode, period, key.get(), top.subList(0, Math.min(rows, top.size())), mine(board, mode, key.get(), me));
    }

    /**
     * Deletes the entries of one player on every board, mode and period. The card stays. The tops of this instance are read again
     * at once; the other instance shows its cached tops for at most CACHE_TIME.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int clear(long accountId) {
        int deleted = 0;
        for (PeriodRow p : entries.periods()) {
            deleted += entries.deleteOne(p.getBoard(), p.getMode(), p.getPeriodKey(), accountId);
        }
        cache.clear();
        return deleted;
    }

    /** The top of a board from the cache of this instance, at most CACHE_TIME old (ranking.md §5.4). */
    private List<BoardPage.Entry> top(String board, String mode, String key, Instant now) {
        String cacheKey = board + "/" + mode + "/" + key;
        Top cached = cache.get(cacheKey);
        if (cached != null && now.isBefore(cached.getUntil())) {
            return cached.getEntries();
        }
        List<BoardPage.Entry> list = entries(LEVEL.equals(board) ? cards.topLevels(MAX_LIMIT) : entries.top(board, mode, key, MAX_LIMIT));
        cache.values().removeIf(old -> !now.isBefore(old.getUntil())); // the periods that are over go: a new day key comes every day
        cache.put(cacheKey, new Top(list, now.plus(CACHE_TIME)));
        return list;
    }

    private BoardPage.Me mine(String board, String mode, String key, long me) {
        Optional<BoardEntry> entry = entries.findById(new BoardEntry.Key(board, mode, key, me));
        Optional<PlayerCard> card = cards.findById(me);
        if (!entry.isPresent() || !card.isPresent() || card.get().isHidden()) {
            return null;
        }
        BoardEntry e = entry.get();
        Date reachedAt = Date.from(e.getReachedAt());
        // The index alone counts the hidden entries too; the banned ones are few and subtracted (ranking.md §5.4).
        long banned = entries.countBannedBefore(board, mode, key, e.getValue(), reachedAt, me);
        long before = Math.max(0, entries.countBefore(board, mode, key, e.getValue(), reachedAt, me, MAX_RANK + banned) - banned);
        return new BoardPage.Me(before >= MAX_RANK ? null : (int) before + 1, e.getValue());
    }

    private BoardPage levels(int rows, long me) {
        List<BoardPage.Entry> top = top(LEVEL, "-", Periods.ALL, clock.instant());
        List<BoardPage.Entry> list = top.subList(0, Math.min(rows, top.size()));
        BoardPage.Me mine = null;
        Optional<PlayerCard> card = cards.findById(me);
        if (card.isPresent() && !card.get().isHidden() && card.get().getLevelReachedAt() != null) {
            PlayerCard c = card.get();
            long before = cards.countBeforeLevel(c.getLevel(), Date.from(c.getLevelReachedAt()), me, MAX_RANK);
            mine = new BoardPage.Me(before >= MAX_RANK ? null : (int) before + 1, c.getLevel());
        }
        return new BoardPage(LEVEL, null, Periods.ALL, Periods.ALL, list, mine);
    }

    private static List<BoardPage.Entry> entries(List<BoardRow> rows) {
        List<BoardPage.Entry> list = new ArrayList<>(rows.size());
        for (BoardRow r : rows) {
            list.add(new BoardPage.Entry(list.size() + 1, r.getAccountId(), r.getNickname(), r.getTag(), emptyIfNull(r.getAvatar()),
                    r.getLevel(), emptyIfNull(r.getGuildTag()), r.getValue()));
        }
        return list;
    }

    private static String emptyIfNull(String text) {
        return text == null ? "" : text;
    }

    @Value
    private static class Top {
        List<BoardPage.Entry> entries;
        Instant until;
    }
}
