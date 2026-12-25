package io.tanio.lobby.contest.application;

import io.tanio.common.data.Settings;
import java.time.Duration;
import java.util.function.IntSupplier;
import org.springframework.stereotype.Component;

/** The settings of the contests (guild-battles.md §5, D184), read again after 60 s. */
@Component
public class ContestSettings {

    static final String ENABLED = "contest.enabled";
    static final String CLOSE_AFTER = "contest.close-after-minutes";
    static final String SEASON_MIN_WARS = "contest.season-min-wars";
    static final String ROOM_RESERVE = "contest.room-reserve-minutes";

    private final IntSupplier enabled;
    private final IntSupplier closeAfterMinutes;
    private final IntSupplier seasonMinWars;
    private final IntSupplier roomReserveMinutes;

    public ContestSettings(Settings settings) {
        enabled = settings.number(ENABLED);
        closeAfterMinutes = settings.number(CLOSE_AFTER);
        seasonMinWars = settings.number(SEASON_MIN_WARS);
        roomReserveMinutes = settings.number(ROOM_RESERVE);
    }

    /** 0 at the start: no contest is made or published; running ones go on to their end (D184(2)). */
    public boolean enabled() {
        return enabled.getAsInt() == 1;
    }

    /** A season closes at the latest this long after its end, also while a guild match of it is still open (30 min). */
    public Duration closeAfter() {
        return Duration.ofMinutes(closeAfterMinutes.getAsInt());
    }

    /** The ranked wars in the season that place a guild in the season contest (10). */
    public int seasonMinWars() {
        return seasonMinWars.getAsInt();
    }

    /** Rooms are kept free for the tournament games due this far ahead (10 min, D188); 0: no room reserve. */
    public Duration roomReserve() {
        return Duration.ofMinutes(roomReserveMinutes.getAsInt());
    }
}
