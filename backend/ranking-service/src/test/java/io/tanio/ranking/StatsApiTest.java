package io.tanio.ranking;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.test.Answer;
import org.junit.jupiter.api.Test;

/** GET /me/stats and /players/{id}/stats (ranking.md §4). */
class StatsApiTest extends ApiTest {

    @Test
    void statsPerModeAndInTotal() throws Exception {
        long a = newAccount();
        played(life(a, minutesAgo(30)).score(500L).kills(2).activeSeconds(240).build(),
                life(a, minutesAgo(20)).score(900L).kills(1).activeSeconds(60).endReason("LEFT").build(),
                life(a, minutesAgo(10)).mode("TEAMS2").score(300L).kills(4).activeSeconds(100).build());

        Answer mine = get(a, "/me/stats");
        assertThat(mine.getStatus()).isEqualTo(200);
        assertThat(mine.at("total.games").asLong()).isEqualTo(3);
        assertThat(mine.at("total.kills").asLong()).isEqualTo(7);
        assertThat(mine.at("total.deaths").asLong()).as("only KILLED is a death").isEqualTo(2);
        assertThat(mine.at("total.bestScore").asLong()).isEqualTo(900);
        assertThat(mine.at("total.playSeconds").asLong()).isEqualTo(400);
        assertThat(mine.at("modes")).hasSize(2);
        assertThat(mine.text("modes.0.mode")).isEqualTo("FFA");
        assertThat(mine.at("modes.0.games").asLong()).isEqualTo(2);
        assertThat(mine.at("modes.0.deaths").asLong()).isEqualTo(1);

        assertThat(get(newAccount(), "/players/{id}/stats", a).getBody()).as("the same for others").isEqualTo(mine.getBody());
        Answer nothing = get(newAccount(), "/me/stats");
        assertThat(nothing.at("total.games").asLong()).isZero();
        assertThat(nothing.at("modes")).isEmpty();
    }

    @Test
    void aDeletedPlayerHasNoStatsButABannedOneHas() throws Exception {
        long banned = newAccount();
        long deleted = newAccount();
        events(card(banned, "B", 10, "BANNED", 2, minutesAgo(1)), card(deleted, "~" + deleted, 10, "DELETED", 2, minutesAgo(1)));
        assertThat(get(1, "/players/{id}/stats", banned).getStatus()).isEqualTo(200);
        assertThat(get(1, "/players/{id}/stats", deleted).errorCode()).isEqualTo("PLAYER_NOT_FOUND");
    }
}
