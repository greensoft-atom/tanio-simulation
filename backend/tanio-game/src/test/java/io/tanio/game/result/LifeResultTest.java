package io.tanio.game.result;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class LifeResultTest {

    private static final Instant NOW = Instant.parse("2026-12-22T10:00:00Z");
    /** As in the services: ISO times, unknown fields of newer versions ignored. */
    private static final ObjectMapper JSON = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

    static LifeResult.LifeResultBuilder result() {
        return LifeResult.builder()
                .lifeId(UUID.fromString("0190f3c4-5b6e-7c3a-9d2e-1f4a5b6c7d8e"))
                .accountId(42L)
                .mode("FFA")
                .node(1)
                .roomId("1-17")
                .startedAt(NOW.minusSeconds(250))
                .endedAt(NOW.minusSeconds(5))
                .score(5040L)
                .earned(4880L)
                .maxLevel(30)
                .kills(3)
                .botKills(1)
                .shapes(125)
                .gems(4)
                .activeSeconds(245)
                .endReason(EndReason.KILLED.name())
                .killerAccountId(77L);
    }

    @Test
    void aGoodResultHasNoProblem() {
        assertThat(result().build().problem(NOW)).isNull();
        assertThat(result().killerAccountId(null).endReason("LEFT").build().problem(NOW)).isNull();
        assertThat(result().endedAt(NOW.plusSeconds(59)).build().problem(NOW)).as("clocks differ a bit").isNull();
    }

    @Test
    void theRulesOfRanking() {
        assertThat(result().score(null).build().problem(NOW)).isEqualTo("no score");
        assertThat(result().lifeId(null).build().problem(NOW)).isEqualTo("no lifeId");
        assertThat(result().accountId(0L).build().problem(NOW)).isEqualTo("an id isn't above 0");
        assertThat(result().killerAccountId(-1L).build().problem(NOW)).isEqualTo("an id isn't above 0");
        assertThat(result().kills(-1).build().problem(NOW)).isEqualTo("a number is negative");
        assertThat(result().endedAt(NOW.minusSeconds(300)).build().problem(NOW)).isEqualTo("endedAt is before startedAt");
        assertThat(result().endedAt(NOW.plusSeconds(61)).build().problem(NOW)).isEqualTo("endedAt is in the future");
        assertThat(result().startedAt(NOW.minus(Duration.ofDays(36))).endedAt(NOW.minus(Duration.ofDays(35)).minusSeconds(1))
                .build().problem(NOW)).isEqualTo("older than 35 days");
        assertThat(result().mode("SOCCER").build().problem(NOW)).isEqualTo("unknown mode SOCCER");
        assertThat(result().endReason("EXPLODED").build().problem(NOW)).isEqualTo("unknown endReason EXPLODED");
        assertThat(result().itemsUsed(Collections.singletonMap("MINE", 2)).build().problem(NOW)).isNull();
        assertThat(result().itemsUsed(Collections.singletonMap("MINE", 0)).build().problem(NOW))
                .isEqualTo("itemsUsed: a code of 1 to 40 characters and 1 to 255 uses");
        assertThat(result().itemsUsed(Collections.singletonMap("", 1)).build().problem(NOW))
                .isEqualTo("itemsUsed: a code of 1 to 40 characters and 1 to 255 uses");
        assertThat(result().guildId(7L).build().problem(NOW)).isNull();
        assertThat(result().guildId(0L).build().problem(NOW)).isEqualTo("guildId: above 0, or none");
    }

    static MatchPart.MatchPartBuilder match() {
        return MatchPart.builder()
                .matchId(UUID.fromString("0190f3c4-0000-7c3a-9d2e-1f4a5b6c7d8e"))
                .startedAt(NOW.minusSeconds(900))
                .endedAt(NOW.minusSeconds(5))
                .endReason(MatchEnd.TIME.name())
                .winner(2)
                .counted(true)
                .team(2)
                .kills(7)
                .score(18000L)
                .seconds(840)
                .qualified(true)
                .won(true)
                .players(6);
    }

    /** A final life of a match (D171): the match part comes with MATCH_END, and only then. */
    @Test
    void theRulesOfAFinalLife() {
        LifeResult.LifeResultBuilder last = result().mode("DOMINATION").endReason(EndReason.MATCH_END.name()).killerAccountId(null);
        assertThat(last.match(match().build()).build().problem(NOW)).isNull();
        assertThat(last.match(match().winner(0).won(null).endReason("DRAIN").qualified(false).build()).build().problem(NOW)).isNull();
        assertThat(last.match(match().team(1).won(false).build()).build().problem(NOW)).isNull();

        assertThat(last.match(null).build().problem(NOW)).isEqualTo("a match part with endReason MATCH_END, and only then");
        assertThat(result().match(match().build()).build().problem(NOW)).isEqualTo("a match part with endReason MATCH_END, and only then");
        assertThat(last.match(match().seconds(null).build()).build().problem(NOW)).isEqualTo("match: no seconds");
        assertThat(last.match(match().endReason("BORED").build()).build().problem(NOW)).isEqualTo("match: unknown endReason BORED");
        assertThat(last.match(match().counted(false).build()).build().problem(NOW))
                .isEqualTo("match: qualified, but the match didn't count");
        assertThat(last.match(match().team(1).build()).build().problem(NOW))
                .isEqualTo("match: won must be null without a winner, else whether team is the winner");
        assertThat(last.match(match().winner(0).build()).build().problem(NOW))
                .isEqualTo("match: won must be null without a winner, else whether team is the winner");
        assertThat(last.match(match().team(5).build()).build().problem(NOW)).isEqualTo("match: winner 0 to 4, team 1 to 4");
        assertThat(last.match(match().players(null).build()).build().problem(NOW)).as("from a game-server before step 4f").isNull();
        assertThat(last.match(match().players(0).build()).build().problem(NOW)).isEqualTo("match: players 1 to 255");

        LifeResult.LifeResultBuilder clash = result().mode("GUILD_CLASH").endReason(EndReason.MATCH_END.name()).killerAccountId(null);
        MatchPart.MatchPartBuilder placed = match().guildMatchId(90L).place(1).teamScore(100);
        assertThat(clash.match(placed.build()).build().problem(NOW)).isNull();
        assertThat(clash.match(placed.team(1).won(false).place(2).teamScore(40).build()).build().problem(NOW)).isNull();
        assertThat(clash.match(placed.winner(0).won(null).place(1).build()).build().problem(NOW)).as("a draw: two firsts").isNull();
        String together = "match: place and teamScore together: place 1 to 4, teamScore not negative";
        assertThat(clash.match(placed.teamScore(null).build()).build().problem(NOW)).isEqualTo(together);
        assertThat(clash.match(placed.teamScore(0).place(5).build()).build().problem(NOW)).isEqualTo(together);
        assertThat(clash.match(placed.place(2).teamScore(-1).build()).build().problem(NOW)).isEqualTo(together);
        assertThat(clash.match(match().guildMatchId(90L).place(2).teamScore(3).build()).build().problem(NOW))
                .isEqualTo("match: place 1 is the winner's");
        assertThat(clash.match(match().team(1).won(false).guildMatchId(90L).place(1).teamScore(3).build()).build().problem(NOW))
                .isEqualTo("match: place 1 is the winner's");
        assertThat(clash.match(match().place(1).teamScore(3).build()).build().problem(NOW)).isEqualTo("match: place only in a guild match");
    }

    @Test
    void aResultIsOneLineOfJson() throws IOException {
        LifeResult result = result().build();

        String line = JSON.writeValueAsString(result);

        assertThat(line).doesNotContain("\n")
                .contains("\"lifeId\":\"0190f3c4-5b6e-7c3a-9d2e-1f4a5b6c7d8e\"")
                .contains("\"startedAt\":\"2026-12-22T09:55:50Z\"")
                .contains("\"endReason\":\"KILLED\"");
        assertThat(JSON.readValue(line, LifeResult.class)).isEqualTo(result);
    }

    @Test
    void aMissingFieldIsReadAndThenRefused() throws IOException {
        String line = JSON.writeValueAsString(result().build()).replace("\"score\":5040,", "").replace("}", ",\"itemsUsed\":{}}");

        LifeResult read = JSON.readValue(line, LifeResult.class);

        assertThat(read.getScore()).isNull();
        assertThat(read.problem(NOW)).isEqualTo("no score");
    }
}
