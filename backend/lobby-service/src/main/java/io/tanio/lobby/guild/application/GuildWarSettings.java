package io.tanio.lobby.guild.application;

import io.tanio.common.data.Settings;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * The numbers of Guild War (guild-battles.md §3, §4, §6, D165, D175). The three that an admin may change are rows of the table setting;
 * the others are fixed here.
 */
@Slf4j
@Component
public class GuildWarSettings {

    /** The queues (a ranked war, a Guild Clash) take squads of 5; a challenge is 5 v 5 or 10 v 10. */
    public static final int RANKED_SIZE = 5;
    public static final int MAX_SIZE = 10;
    /** A challenge for now is open this long. */
    public static final Duration CHALLENGE_LIFETIME = Duration.ofMinutes(10);
    /** A challenge at a time (D183) is on a full minute, at least this far ahead... */
    public static final Duration SCHEDULE_FROM = Duration.ofMinutes(15);
    /** ...and at most this far. */
    public static final Duration SCHEDULE_UNTIL = Duration.ofDays(7);
    /** A challenge at a time waits this long at most for the other guild to agree, and never past its time. */
    public static final Duration AGREE_WITHIN = Duration.ofHours(24);
    /** Open or agreed challenges that one guild may have sent. */
    public static final int MAX_OPEN_CHALLENGES = 5;
    /** The challenges a guild may send in an hour, of any status: each one notifies the other guild's leaders. */
    public static final int MAX_CHALLENGES_PER_HOUR = 10;
    /** An open guild match this long after its deadline is VOID (D165(5)): a crashed node, a lost lobby, a stuck result. */
    public static final Duration TIMEOUT_AFTER = Duration.ofMinutes(10);
    /** Elo (guild-battles.md §4). */
    public static final int START_RATING = 1000;
    public static final int K = 32;
    /** Guild points of a ranked war (§6); a win by forfeit gets half, a loss by forfeit none. */
    public static final int POINTS_WIN = 30;
    public static final int POINTS_LOSS = 5;
    public static final int POINTS_DRAW = 15;
    /** Treasury blue gems per starter who played (§6), and per kill of the winners; a win by forfeit gets half. */
    public static final int BLUE_WIN = 40;
    public static final int BLUE_LOSS = 10;
    public static final int BLUE_DRAW = 20;
    public static final int BLUE_PER_KILL = 1;
    /** Guild exp: this many times the rate of the team modes (guild.exp-per-kill, guild.exp-per-win). */
    public static final int EXP_FACTOR = 2;
    /** Guild Clash (§6, D179), by place 1 to 4: guild points, and treasury blue gems per starter who played. */
    private static final int[] CLASH_POINTS = {20, 12, 6, 2};
    private static final int[] CLASH_BLUE = {40, 20, 10, 0};

    private final IntSupplier ratedPerPair;
    private final IntSupplier paidMatches;
    private final Supplier<List<String>> openHours;
    /** The wrong entries of guild-war.open-hours that are in the log already. */
    private final Set<String> reported = ConcurrentHashMap.newKeySet();

    /** The guild points of a Guild Clash for this place (1 to 4). */
    public static int clashPoints(int place) {
        return CLASH_POINTS[Math.max(1, Math.min(place, CLASH_POINTS.length)) - 1];
    }

    /** The treasury blue gems of a Guild Clash per starter who played, for this place (1 to 4). */
    public static int clashBlue(int place) {
        return CLASH_BLUE[Math.max(1, Math.min(place, CLASH_BLUE.length)) - 1];
    }

    public GuildWarSettings(Settings settings) {
        ratedPerPair = settings.number("guild-war.rated-per-pair");
        paidMatches = settings.number("guild-war.paid-matches");
        openHours = settings.list("guild-war.open-hours");
    }

    /** Rated wars of the same two guilds per game day (3); later ones count for nothing, so two friendly guilds can't farm. */
    public int ratedPerPair() {
        return ratedPerPair.getAsInt();
    }

    /** Guild matches per guild and game day that pay its treasury (10). */
    public int paidMatches() {
        return paidMatches.getAsInt();
    }

    /**
     * Whether the ranked queue is open: guild-war.open-hours is a list of "HH:MM-HH:MM" in UTC (an end before the start goes over
     * midnight); empty = always. A wrong entry counts as closed, with an error in the log (once).
     */
    public boolean isQueueOpen(Instant now) {
        List<String> hours = openHours.get();
        if (hours.isEmpty()) {
            return true;
        }
        LocalTime time = now.atOffset(ZoneOffset.UTC).toLocalTime();
        for (String window : hours) {
            String[] ends = window.split("-");
            try {
                if (ends.length != 2) {
                    throw new DateTimeParseException("not HH:MM-HH:MM", window, 0);
                }
                LocalTime from = LocalTime.parse(ends[0].trim());
                LocalTime to = LocalTime.parse(ends[1].trim());
                boolean inside = from.isBefore(to) ? !time.isBefore(from) && time.isBefore(to) : !time.isBefore(from) || time.isBefore(to);
                if (inside) {
                    return true;
                }
            } catch (DateTimeParseException e) {
                if (reported.add(window)) { // the timer asks every second: once per wrong entry
                    log.error("Setting guild-war.open-hours: '{}' is not HH:MM-HH:MM; that window is closed", window);
                }
            }
        }
        return false;
    }
}
