package io.tanio.lobby.guild.application;

import io.tanio.common.data.GameDay;
import io.tanio.common.data.Seasons;
import io.tanio.lobby.guild.domain.GuildStats;
import io.tanio.lobby.guild.domain.GuildStatsRepository;
import io.tanio.lobby.guild.domain.GuildTier;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Component;

/**
 * The Guild War rating of a season (guild-battles.md §5.1, D182). One rule for every reader (the matcher, the start rating, the
 * result, the boards, the seeds): a rating stored in an earlier season counts halfway back to 1000 once per season passed. It is
 * worked out when it is read, so no job has to move every guild at a season's start, and a late result can't undo one. A rating of
 * season 0 (before the first season, and every rating of step 4g) counts as one of season 1: season 1 takes it as it is, and a guild
 * that stops playing moves back like every other.
 */
@Component
@RequiredArgsConstructor
public class GuildRatings {

    /** After this many seasons every rating is 1000 anyway; it keeps the shift in range. */
    private static final int MAX_SEASONS_PASSED = 20;

    private final GuildStatsRepository stats;
    private final Seasons seasons;
    private final GameDay gameDay;

    /** The rating, its tier and the rated wars of a guild, for the guild page and the admin. */
    @Value
    public static class Standing {
        int rating;
        GuildTier tier;
        int rankedWars;
    }

    /** The rule; repeated halving cut toward 0 is the same as one division by 2^n, as GuildStatsRepository.topRatings does it. */
    public static int effective(int rating, int ratingSeason, int season) {
        int stored = Math.max(ratingSeason, 1);
        if (season <= stored) {
            return rating;
        }
        int passed = Math.min(season - stored, MAX_SEASONS_PASSED);
        return GuildWarSettings.START_RATING + (rating - GuildWarSettings.START_RATING) / (1 << passed);
    }

    /** The season of a moment: 0 before the first one. */
    public int season(Instant at) {
        return seasons.number(gameDay.of(at));
    }

    /** In a transaction: the rating of a guild in a season; 1000 before its first rated war. */
    public int of(long guildId, int season) {
        return stats.findById(guildId).map(s -> effective(s.getRating(), s.getRatingSeason(), season))
                .orElse(GuildWarSettings.START_RATING);
    }

    /** In a transaction: the ratings of guilds in a season, 1000 for those without a rated war. */
    public Map<Long, Integer> of(Collection<Long> guildIds, int season) {
        Map<Long, Integer> ratings = new HashMap<>();
        for (Long guildId : guildIds) {
            ratings.put(guildId, GuildWarSettings.START_RATING);
        }
        for (GuildStats s : stats.findAllById(guildIds)) {
            ratings.put(s.getGuildId(), effective(s.getRating(), s.getRatingSeason(), season));
        }
        return ratings;
    }

    /** In a transaction: the standing of a guild in a season. */
    public Standing standing(long guildId, int season) {
        return stats.findById(guildId).map(s -> {
            int rating = effective(s.getRating(), s.getRatingSeason(), season);
            return new Standing(rating, GuildTier.of(rating), s.getRankedWars());
        }).orElse(new Standing(GuildWarSettings.START_RATING, GuildTier.of(GuildWarSettings.START_RATING), 0));
    }
}
