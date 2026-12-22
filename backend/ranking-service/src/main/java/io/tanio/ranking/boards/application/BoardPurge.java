package io.tanio.ranking.boards.application;

import io.tanio.common.data.JobRunner;
import io.tanio.common.data.Transactions;
import io.tanio.ranking.boards.domain.BoardEntryRepository;
import io.tanio.ranking.boards.domain.PeriodRow;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every night: day boards older than 35 days and week boards older than 13 weeks go (ranking.md §9). By period, not by time: the
 * delete uses the start of the primary key and reads no other rows. Seasons and all time are kept for ever.
 */
@Component
@RequiredArgsConstructor
public class BoardPurge {

    static final int KEEP_DAYS = 35;
    static final int KEEP_WEEKS = 13;
    private static final Pattern DAY_KEY = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern WEEK_KEY = Pattern.compile("\\d{4}-W\\d{2}");

    private final BoardEntryRepository entries;
    private final Periods periods;
    private final Transactions transactions;
    private final JobRunner jobs;

    @Scheduled(cron = "0 40 4 * * *", zone = "UTC")
    void run() {
        jobs.run("boards-purge", Duration.ofMinutes(30), this::purge);
    }

    public String purge() {
        LocalDate today = periods.today();
        String oldestDay = Periods.dayKey(today.minusDays(KEEP_DAYS));
        String oldestWeek = Periods.weekKey(today.minusWeeks(KEEP_WEEKS));
        int periodsGone = 0;
        long rows = 0;
        for (PeriodRow p : entries.periods()) {
            String key = p.getPeriodKey();
            boolean old = DAY_KEY.matcher(key).matches() && isDate(key) && key.compareTo(oldestDay) < 0
                    || WEEK_KEY.matcher(key).matches() && key.compareTo(oldestWeek) < 0;
            if (old) {
                periodsGone++;
                for (int n; (n = transactions.run(() -> entries.deletePart(p.getBoard(), p.getMode(), key))) > 0; ) {
                    rows += n;
                }
            }
        }
        return periodsGone + " periods, " + rows + " rows";
    }

    private static boolean isDate(String key) {
        try {
            LocalDate.parse(key);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
