package io.tanio.lobby.contest.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.tanio.lobby.guild.domain.GuildTier;
import java.util.Collections;
import org.junit.jupiter.api.Test;

/** The prizes of a contest (guild-battles.md §5, §6, D184): the season's default, the format, and what is refused. */
class ContestPrizesTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void theSeasonDefaultAddsUpTheTierAndTheTopTen() {
        ContestPrizes prizes = ContestPrizes.seasonDefault();
        assertThat(prizes.blue(1, GuildTier.DIAMOND)).isEqualTo(15_000);
        assertThat(prizes.blue(3, GuildTier.BRONZE)).isEqualTo(5_300);
        assertThat(prizes.blue(10, GuildTier.SILVER)).isEqualTo(2_700);
        assertThat(prizes.blue(11, GuildTier.GOLD)).as("no place prize after the 10th").isEqualTo(1_500);
        assertThat(prizes.getBox()).isNull();
        assertThat(ContestPrizes.read(prizes.toJson(), ContestType.SEASON)).as("the saved form reads back the same").isEqualTo(prizes);
    }

    @Test
    void aBoxIsCheckedAndItsDaysAreKept() throws Exception {
        ContestPrizes prizes = read("{'places': [5000, 3000], 'box': {'blue': 50, 'items': [{'code': 'BOOST_XP', 'qty': 2}]},"
                + " 'boxDays': 3}", ContestType.POINTS);
        assertThat(prizes.blue(2, null)).isEqualTo(3_000);
        assertThat(prizes.blue(3, null)).isZero();
        assertThat(prizes.getBox().getBlue()).isEqualTo(50);
        assertThat(prizes.getBoxDays()).isEqualTo(3);
        assertThat(ContestPrizes.read(prizes.toJson(), ContestType.POINTS)).isEqualTo(prizes);
        assertThat(read("{}", ContestType.TOURNAMENT).getBoxDays()).isEqualTo(ContestPrizes.DEFAULT_BOX_DAYS);
        assertThat(read("{'box': null}", ContestType.POINTS).getBox()).isNull();
    }

    @Test
    void theTiedPlacesOfATournamentShareOnePrize() throws Exception {
        ContestPrizes.tournamentDefault().checkTournamentTies();
        read("{'places': [9, 8, 7, 7, 6, 6, 6, 6, 5]}", ContestType.TOURNAMENT).checkTournamentTies();
        assertThatThrownBy(() -> read("{'places': [9, 8, 7, 6]}", ContestType.TOURNAMENT).checkTournamentTies())
                .hasMessageContaining("the places 3–4 tie, so place 4 needs the prize of place 3 (7)");
        assertThatThrownBy(() -> read("{'places': [9, 8, 7, 7, 6, 6, 6, 5]}", ContestType.TOURNAMENT).checkTournamentTies())
                .hasMessageContaining("the places 5–8 tie, so place 8");
        assertThatThrownBy(() -> read("{'places': [9, 8, 7, 7, 6, 6, 6, 6, 5, 4]}", ContestType.TOURNAMENT).checkTournamentTies())
                .hasMessageContaining("the places 9–16 tie, so place 10");
    }

    @Test
    void anythingElseIsRefusedWithItsReason() {
        refused("[]", "an object");
        refused("{'place': [1]}", "'place' isn't known");
        refused("{'places': 5}", "a list");
        refused("{'places': [1.5]}", "a whole number");
        refused("{'places': [-1]}", "a whole number");
        refused("{'places': [1000001]}", "a whole number");
        refused("{'places': [18446744073709551616]}", "a whole number");
        refused("{'places': [" + String.join(",", Collections.nCopies(101, "1")) + "]}", "at most 100");
        refused("{'tiers': {'GOLD': 5}}", ContestType.POINTS, "only in a season");
        refused("{'tiers': {'IRON': 5}}", "no tier IRON");
        refused("{'tiers': [5]}", "an object of tiers");
        refused("{'box': {}}", "gives nothing");
        refused("{'box': {'blue': 2000000}}", "at most");
        refused("{'box': {'items': [{'code': 'BOOST_XP', 'qty': 1001}]}}", "at most");
        refused("{'box': {'blue': 5}, 'boxDays': 61}", "1 to 60");
        refused("{'box': {'blue': 5}, 'boxDays': 0}", "1 to 60");
        refused("{'box': {'blue': 5}, 'boxDays': 4294967297}", "1 to 60");
    }

    private static void refused(String prizes, String reason) {
        refused(prizes, ContestType.SEASON, reason);
    }

    private static void refused(String prizes, ContestType type, String reason) {
        assertThatThrownBy(() -> read(prizes, type)).as(prizes).isInstanceOf(IllegalArgumentException.class).hasMessageContaining(reason);
    }

    private static ContestPrizes read(String prizes, ContestType type) throws Exception {
        JsonNode json = JSON.readTree(prizes.replace('\'', '"'));
        return ContestPrizes.read(json, type);
    }
}
