package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.common.data.GameDay;
import io.tanio.lobby.guild.application.GuildPurge;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** The nightly guild purge (database.md §7, D192): old weekly points, and old ended guild matches with their sides and players. */
class GuildPurgeTest extends ApiTest {

    /** Far above the ids of real guilds of the tests: the sides and points of this test name nobody. */
    private static final long GUILD = 8_000_000;

    @Autowired
    GuildPurge purge;
    @Autowired
    GameDay gameDay;

    @Test
    void oldWeeksAndOldEndedMatchesGoButSeasonsOpenMatchesYoungOnesAndContestsStay() {
        Instant now = clock.instant();
        long guild = GUILD + newAccount();
        LocalDate today = gameDay.of(now);
        String gone = GameDay.weekKey(today.minusWeeks(14));
        String kept = GameDay.weekKey(today.minusWeeks(13));
        for (String period : new String[] {gone, kept, "S1"}) {
            db.update("INSERT INTO guild_points (guild_id, period_key, points) VALUES (?, ?, 10)", guild, period);
        }
        Instant old = now.minus(Duration.ofDays(401));
        Instant young = now.minus(Duration.ofDays(399));
        long finished = match(guild, "FINISHED", null, old);
        long voided = match(guild, "VOID", null, old);
        long open = match(guild, "RESERVED", null, old);
        long recent = match(guild, "FINISHED", null, young);
        db.update("INSERT INTO contest (type, name, rules, prizes, stat_policy, starts_at, ends_at, status, created_at) VALUES"
                + " ('POINTS', '{\"en\": \"Old\"}', '{}', '{}', 'NORMAL', ?, ?, 'CANCELLED', ?)", utc(old), utc(old), utc(old));
        long contest = db.queryForObject("SELECT MAX(id) FROM contest", Long.class);
        long ofContest = match(guild, "FINISHED", contest, old);
        List<Long> many = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            many.add(match(guild, "FINISHED", null, old.minusSeconds(i)));
        }

        String result = purge.purge();

        assertThat(result).as("2 + 120 in steps of 50").matches("Deleted: \\d+ weekly guild points, 122 guild matches \\(steps: 3\\)");
        assertThat(db.queryForList("SELECT period_key FROM guild_points WHERE guild_id = ? ORDER BY period_key", String.class, guild))
                .as("13 weeks and the seasons stay").containsExactly(kept, "S1");
        assertThat(left(finished, voided, open, recent, ofContest)).as("open, younger than 400 days, of a contest")
                .containsExactly(open, recent, ofContest);
        assertThat(left(many.toArray(new Long[0]))).isEmpty();
        for (long id : new long[] {finished, voided}) {
            assertThat(db.queryForObject("SELECT COUNT(*) FROM guild_match_side WHERE guild_match_id = ?", Long.class, id)).isZero();
            assertThat(db.queryForObject("SELECT COUNT(*) FROM guild_match_player WHERE guild_match_id = ?", Long.class, id)).isZero();
        }
        assertThat(db.queryForObject("SELECT COUNT(*) FROM guild_match_player WHERE guild_match_id = ?", Long.class, recent))
                .isEqualTo(2);
        assertThat(purge.purge()).as("nothing more").isEqualTo("Deleted: 0 weekly guild points, 0 guild matches (steps: 1)");

        for (long id : new long[] {open, recent, ofContest}) {   // nothing of this test stays for the next ones
            db.update("DELETE FROM guild_match_player WHERE guild_match_id = ?", id);
            db.update("DELETE FROM guild_match_side WHERE guild_match_id = ?", id);
            db.update("DELETE FROM guild_match WHERE id = ?", id);
        }
        db.update("DELETE FROM guild_points WHERE guild_id = ?", guild);
    }

    /** A guild match of two sides of the fake guild and one player on each. */
    private long match(long guild, String status, Long contestId, Instant created) {
        db.update("INSERT INTO guild_match (kind, players_per_side, rule_set, rated, paid, contest_id, status, created_at) VALUES"
                + " (?, 5, 'KILLS', FALSE, FALSE, ?, ?, ?)", contestId == null ? "CHALLENGE" : "CONTEST", contestId, status, utc(created));
        long id = db.queryForObject("SELECT MAX(id) FROM guild_match", Long.class);
        db.update("INSERT INTO guild_match_side (guild_match_id, team, guild_id) VALUES (?, 1, ?), (?, 2, ?)", id, guild, id, guild + 1);
        db.update("INSERT INTO guild_match_player (guild_match_id, account_id, team) VALUES (?, ?, 1), (?, ?, 2)", id, newAccount(), id,
                newAccount());
        return id;
    }

    private List<Long> left(Long... ids) {
        List<Long> left = new ArrayList<>();
        for (Long id : ids) {
            if (db.queryForObject("SELECT COUNT(*) FROM guild_match WHERE id = ?", Long.class, id) > 0) {
                left.add(id);
            }
        }
        return left;
    }

    private static String utc(Instant moment) {
        return moment.toString().replace('T', ' ').replace("Z", "");
    }
}
