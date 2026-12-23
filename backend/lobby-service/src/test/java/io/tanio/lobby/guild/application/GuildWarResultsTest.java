package io.tanio.lobby.guild.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The Elo change of a rated war (guild-battles.md §4, D165): K 32, zero-sum. */
class GuildWarResultsTest {

    @Test
    void theFavouriteWinsLittleAndLosesMuch() {
        assertThat(GuildWarResults.eloChange(1000, 1000, 1)).isEqualTo(16);
        assertThat(GuildWarResults.eloChange(1000, 1000, 0)).isEqualTo(-16);
        assertThat(GuildWarResults.eloChange(1000, 1000, 0.5)).isZero();
        assertThat(GuildWarResults.eloChange(1000, 1016, 1)).isEqualTo(17);
        assertThat(GuildWarResults.eloChange(1400, 1000, 1)).as("expected 0.91").isEqualTo(3);
        assertThat(GuildWarResults.eloChange(1400, 1000, 0)).isEqualTo(-29);
        assertThat(GuildWarResults.eloChange(1000, 1400, 0.5)).as("a draw is a gain for the weaker one").isEqualTo(13);
    }
}
