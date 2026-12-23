package io.tanio.lobby.guild.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.lobby.guild.domain.GuildTier;
import org.junit.jupiter.api.Test;

/** The rating of a season (guild-battles.md §5.1, D182): halfway back to 1000 per season passed, and the tiers. */
class GuildRatingsTest {

    @Test
    void aRatingOfAnEarlierSeasonCountsHalfwayBackOncePerSeasonPassed() {
        assertThat(GuildRatings.effective(1601, 3, 3)).as("its own season").isEqualTo(1601);
        assertThat(GuildRatings.effective(1601, 3, 2)).as("a late result of an earlier season").isEqualTo(1601);
        assertThat(GuildRatings.effective(1601, 3, 4)).isEqualTo(1300);
        assertThat(GuildRatings.effective(1601, 3, 5)).as("601 / 4, as 601 / 2 / 2").isEqualTo(1150);
        assertThat(GuildRatings.effective(899, 3, 4)).as("cut toward 0").isEqualTo(950);
        assertThat(GuildRatings.effective(899, 3, 5)).isEqualTo(975);
        assertThat(GuildRatings.effective(0, 1, 200)).as("long ago").isEqualTo(1000);
        assertThat(GuildRatings.effective(1601, 0, 0)).as("before the first season").isEqualTo(1601);
        assertThat(GuildRatings.effective(1601, 0, 1)).as("season 0 counts as season 1").isEqualTo(1601);
        assertThat(GuildRatings.effective(1601, 0, 2)).as("and moves back like every other").isEqualTo(1300);
    }

    @Test
    void theTierFollowsTheRating() {
        assertThat(GuildTier.of(0)).isEqualTo(GuildTier.BRONZE);
        assertThat(GuildTier.of(1099)).isEqualTo(GuildTier.BRONZE);
        assertThat(GuildTier.of(1100)).isEqualTo(GuildTier.SILVER);
        assertThat(GuildTier.of(1250)).isEqualTo(GuildTier.GOLD);
        assertThat(GuildTier.of(1399)).isEqualTo(GuildTier.GOLD);
        assertThat(GuildTier.of(1400)).isEqualTo(GuildTier.PLATINUM);
        assertThat(GuildTier.of(1600)).isEqualTo(GuildTier.DIAMOND);
    }
}
