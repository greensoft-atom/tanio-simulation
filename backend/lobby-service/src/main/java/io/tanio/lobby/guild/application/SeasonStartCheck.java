package io.tanio.lobby.guild.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.admin.SettingCheck;
import io.tanio.common.data.Seasons;
import io.tanio.lobby.guild.domain.GuildPointsRepository;
import io.tanio.lobby.guild.domain.GuildStatsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * The lobby's season.first-day (guild-battles.md §5.1, D182), with the rules of ranking-service's own: a Monday like "2027-01-04",
 * and fixed once the guild data has a season (a season row of guild points, or a rating of a season), as a new first day would move
 * the numbers of the old seasons. The admin page sets ranking's and this one in one form.
 */
@Component
@RequiredArgsConstructor
class SeasonStartCheck implements SettingCheck {

    private final GuildPointsRepository points;
    private final GuildStatsRepository stats;

    @Override
    public String problem(String name, JsonNode oldValue, JsonNode newValue) {
        if (!Seasons.FIRST_DAY.equals(name) || newValue.equals(oldValue)) {
            return null;
        }
        String problem = Seasons.problem(newValue.asText());
        if (problem != null) {
            return problem;
        }
        if (points.existsByPeriodKeyStartingWith(Seasons.PREFIX) || stats.existsByRatingSeasonGreaterThan(0)) {
            return "The guild data has a season already. A new first day would move the numbers of the old seasons";
        }
        return null;
    }
}
