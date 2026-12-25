package io.tanio.lobby.contest.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.admin.SettingCheck;
import io.tanio.common.data.Seasons;
import io.tanio.lobby.contest.domain.ContestRepository;
import io.tanio.lobby.contest.domain.ContestType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * contest.enabled 0 or 1; contest.close-after-minutes 0 to 1,440; contest.season-min-wars 1 to 1,000; contest.room-reserve-minutes 0
 * to 60. The lobby's season.first-day
 * is fixed once the lobby made a season contest: its key and its days are those of the old calendar (also a cancelled one keeps
 * its key, so its season would get none).
 */
@Component
@RequiredArgsConstructor
class ContestSettingCheck implements SettingCheck {

    private final ContestRepository contests;

    @Override
    public String problem(String name, JsonNode oldValue, JsonNode newValue) {
        if (Seasons.FIRST_DAY.equals(name)) {
            if (newValue.equals(oldValue) || Seasons.problem(newValue.asText()) != null) {
                return null; // the format: SeasonStartCheck of the guilds
            }
            return contests.existsByType(ContestType.SEASON) ? "The lobby has a season already: it made a season contest. A new first"
                    + " day would move the seasons of its contests" : null;
        }
        long value = newValue.isIntegralNumber() ? newValue.asLong() : -1;
        switch (name) {
            case ContestSettings.ENABLED:
                return value == 0 || value == 1 ? null : name + " must be 0 or 1";
            case ContestSettings.CLOSE_AFTER:
                return value >= 0 && value <= 1_440 ? null : name + " must be 0 to 1440 minutes";
            case ContestSettings.SEASON_MIN_WARS:
                return value >= 1 && value <= 1_000 ? null : name + " must be 1 to 1000";
            case ContestSettings.ROOM_RESERVE:
                return value >= 0 && value <= 60 ? null : name + " must be 0 to 60 minutes";
            default:
                return null;
        }
    }
}
