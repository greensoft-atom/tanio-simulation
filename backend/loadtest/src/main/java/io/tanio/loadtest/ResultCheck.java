package io.tanio.loadtest;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Every life a test player started has exactly one row in tanio_ranking.life_result (load-test.md §3.4): fewer is a lost result,
 * more a result twice. A LifeStart that may continue a life (a takeover) may have a row or not.
 */
final class ResultCheck {

    /** Lives without a result, and results more than lives, over all test accounts; plus the counts. */
    static final class Outcome {
        long lives;
        long maybeLives;
        long results;
        long missing;
        long extra;
        /** A few accounts that don't fit, for the report. */
        final StringBuilder examples = new StringBuilder();

        boolean ok() {
            return missing == 0 && extra == 0;
        }
    }

    private ResultCheck() {
    }

    /** @param since the start of the run: only lives that started after it count */
    static Outcome check(LocalSettings settings, List<Phone> phones, Instant since) throws SQLException {
        Map<Long, Integer> rows = new HashMap<>();
        long low = Long.MAX_VALUE;
        long high = 0;
        for (Phone p : phones) {
            if (p.accountId() > 0) {
                low = Math.min(low, p.accountId());
                high = Math.max(high, p.accountId());
            }
        }
        if (high > 0) {
            try (Connection db = settings.connect("tanio_ranking");
                    PreparedStatement query = db.prepareStatement("SELECT account_id, COUNT(*) FROM life_result"
                            + " WHERE account_id BETWEEN ? AND ? AND started_at >= ? GROUP BY account_id")) {
                query.setLong(1, low);
                query.setLong(2, high);
                query.setTimestamp(3, Timestamp.from(since));
                try (ResultSet rs = query.executeQuery()) {
                    while (rs.next()) {
                        rows.put(rs.getLong(1), rs.getInt(2));
                    }
                }
            }
        }
        Outcome outcome = new Outcome();
        int examples = 0;
        for (Phone p : phones) {
            int lives = p.lifeStarts.get();
            int maybe = p.maybeLives.get();
            int results = rows.getOrDefault(p.accountId(), 0);
            outcome.lives += lives;
            outcome.maybeLives += maybe;
            outcome.results += results;
            int missing = missing(lives, results);
            int extra = extra(lives, maybe, results);
            if (missing > 0 || extra > 0) {
                outcome.missing += missing;
                outcome.extra += extra;
                if (examples++ < 5) {
                    outcome.examples.append(String.format("  %s (account %d): %d lives, %d maybe, %d results%n", p.username,
                            p.accountId(), lives, maybe, results));
                }
            }
        }
        return outcome;
    }

    /** Sure lives without a result. */
    static int missing(int lives, int results) {
        return Math.max(0, lives - results);
    }

    /** Results more than the sure lives and the takeovers that may have gone on with a life. */
    static int extra(int lives, int maybeLives, int results) {
        return Math.max(0, results - lives - maybeLives);
    }
}
