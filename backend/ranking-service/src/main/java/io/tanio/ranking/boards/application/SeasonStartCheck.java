package io.tanio.ranking.boards.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.admin.SettingCheck;
import io.tanio.common.data.Seasons;
import io.tanio.ranking.boards.domain.BoardEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * season.first-day (ranking.md §5.2, D47, D182): a Monday like "2027-01-04", and fixed once a result was counted in a season, as a new
 * first day would move the numbers of the old seasons.
 */
@Component
@RequiredArgsConstructor
class SeasonStartCheck implements SettingCheck {

    private final BoardEntryRepository entries;

    @Override
    public String problem(String name, JsonNode oldValue, JsonNode newValue) {
        if (!Periods.SEASON_FIRST_DAY.equals(name) || newValue.equals(oldValue)) {
            return null;
        }
        String problem = Seasons.problem(newValue.asText());
        if (problem != null) {
            return problem;
        }
        if (entries.periods().stream().anyMatch(p -> p.getPeriodKey().startsWith(Periods.SEASON_PREFIX))) {
            return "Results were counted in a season already. A new first day would move the numbers of the old seasons";
        }
        return null;
    }
}
