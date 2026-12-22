package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.data.NightlyCheck;
import io.tanio.player.progression.application.BattleRewards;
import io.tanio.test.Answer;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/**
 * Equipment used in battle leaves the inventory (economy-and-shop.md §4.1, D143): once per life and item, never below 0, the
 * missing ones noted; an admin sees every take, and the nightly check names players with many missing items.
 */
class BattleUsesTest extends ApiTest {

    private static final long LEVEL_UP = 140;
    private static final long MINE = 141;
    private static final long CAMO_NET = 142;
    private static final long SCOPE = 143;

    @Autowired
    private List<NightlyCheck> checks;

    @Test
    void theUsesOfALifeLeaveTheInventoryOnce() throws Exception {
        long account = newPlayer(1, 0, 0);
        own(account, MINE, 5);
        own(account, SCOPE, 1);
        UUID life = UUID.randomUUID();
        String event = life(account, life, "{'MINE': 2, 'SCOPE': 1}", clock.instant());

        assertThat(events(event).getBody().get("done")).hasSize(1);
        assertThat(owned(account, MINE)).isEqualTo(3);
        assertThat(owned(account, SCOPE)).as("the row stays with 0").isZero();
        assertThat(count("inventory_tx WHERE account_id = ? AND reason = 'BATTLE_USE' AND ref_id = ? AND missing = 0", account, life.toString()))
                .isEqualTo(2);

        events(event);
        assertThat(owned(account, MINE)).as("the inbox knows the life").isEqualTo(3);
        db.update("DELETE FROM processed_event WHERE event_id = ?", life.toString());
        events(event);
        assertThat(owned(account, MINE)).as("the inbox forgot it, inventory_tx still knows it").isEqualTo(3);
        assertThat(count("inventory_tx WHERE account_id = ?", account)).isEqualTo(2);
    }

    @Test
    void moreUsesThanOwnedTakeWhatIsThereAndNoteTheRest() throws Exception {
        long account = newPlayer(1, 0, 0);
        own(account, MINE, 1);
        events(life(account, UUID.randomUUID(), "{'MINE': 3, 'CAMO_NET': 1}", clock.instant()));

        assertThat(owned(account, MINE)).isZero();
        assertThat(count("inventory_tx WHERE account_id = ? AND item_def_id = ? AND delta = -1 AND missing = 2 AND quantity_after = 0",
                account, MINE)).isEqualTo(1);
        assertThat(count("inventory_tx WHERE account_id = ? AND item_def_id = ? AND delta = 0 AND missing = 1", account, CAMO_NET))
                .isEqualTo(1);
        assertThat(count("inventory WHERE account_id = ? AND item_def_id = ?", account, CAMO_NET)).as("no row for a never owned item")
                .isZero();
    }

    @Test
    void aBannedAccountAndAnOldLifeLoseTheirUsesToo() throws Exception {
        long banned = newPlayer(1, 0, 0);
        own(banned, LEVEL_UP, 3);
        db.update("UPDATE player SET status = 'BANNED' WHERE account_id = ?", banned);
        events(life(banned, UUID.randomUUID(), "{'LEVEL_UP': 1}", clock.instant()));
        assertThat(owned(banned, LEVEL_UP)).isEqualTo(2);
        assertThat(player("exp", banned)).as("no reward").isZero();

        long old = newPlayer(1, 0, 0);
        own(old, LEVEL_UP, 3);
        events(life(old, UUID.randomUUID(), "{'LEVEL_UP': 2}", clock.instant().minus(BattleRewards.MAX_AGE).minus(Duration.ofDays(5))));
        assertThat(owned(old, LEVEL_UP)).isEqualTo(1);
        assertThat(player("exp", old)).as("no reward").isZero();
    }

    @Test
    void codesThatArentEquipmentAreSkipped() throws Exception {
        long account = newPlayer(1, 0, 0);
        own(account, MINE, 2);
        own(account, 62, 1); // SKIN_Blue
        assertThat(events(life(account, UUID.randomUUID(), "{'ROCKET': 1, 'SKIN_Blue': 1, 'MINE': 1}", clock.instant()))
                .getBody().get("done")).hasSize(1);
        assertThat(owned(account, MINE)).isEqualTo(1);
        assertThat(owned(account, 62)).isEqualTo(1);
        assertThat(count("inventory_tx WHERE account_id = ?", account)).isEqualTo(1);
    }

    @Test
    void aLifeWithoutUsesTakesNothing() throws Exception {
        long account = newPlayer(1, 0, 0);
        own(account, MINE, 2);
        events(life(account, UUID.randomUUID(), null, clock.instant()));
        assertThat(owned(account, MINE)).isEqualTo(2);
        assertThat(count("inventory_tx WHERE account_id = ?", account)).isZero();
    }

    @Test
    void anAdminSeesEveryTakeNewestFirst() throws Exception {
        long account = newPlayer(1, 0, 0);
        own(account, MINE, 2);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        events(life(account, first, "{'MINE': 1}", clock.instant()));
        events(life(account, second, "{'MINE': 4}", clock.instant()));

        Answer answer = get(ADMIN, "/admin/player/players/{id}/battle-uses", account);
        assertThat(answer.getStatus()).as(answer.getBody().toString()).isEqualTo(200);
        JsonNode rows = answer.at("items");
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).get("lifeId").asText()).isEqualTo(second.toString());
        assertThat(rows.get(0).get("itemCode").asText()).isEqualTo("MINE");
        assertThat(rows.get(0).get("used").asInt()).isEqualTo(4);
        assertThat(rows.get(0).get("taken").asInt()).isEqualTo(1);
        assertThat(rows.get(0).get("missing").asInt()).isEqualTo(3);
        assertThat(rows.get(0).get("quantityAfter").asInt()).isZero();
        assertThat(rows.get(1).get("lifeId").asText()).isEqualTo(first.toString());

        assertThat(get(account, "/admin/player/players/{id}/battle-uses", account).getStatus()).as("not for players").isEqualTo(403);
        assertThat(get(ADMIN, "/admin/player/players/{id}/battle-uses", 77_777_001).getStatus()).isEqualTo(404);
    }

    @Test
    void theNightlyCheckNamesPlayersWithManyMissingItems() throws Exception {
        long account = newPlayer(1, 0, 0);
        events(life(account, UUID.randomUUID(), "{'MINE': 5, 'SCOPE': 3, 'CAMO_NET': 1}", clock.instant()));
        assertThat(problems(account)).as("9, below the alert of 10").isEmpty();

        events(life(account, UUID.randomUUID(), "{'CAMO_NET': 1}", clock.instant()));
        assertThat(problems(account)).containsExactly("player " + account + ", 10 items used in battle without owning them in the last day:"
                + " GET /admin/player/players/" + account + "/battle-uses");

        db.update("UPDATE inventory_tx SET created_at = ? WHERE account_id = ?",
                Timestamp.from(clock.instant().minus(Duration.ofHours(25))), account);
        assertThat(problems(account)).as("older than a day").isEmpty();
    }

    // ---------------------------------------------------------------- helpers

    private void own(long account, long item, int quantity) {
        db.update("INSERT INTO inventory (account_id, item_def_id, quantity, acquired_at) VALUES (?, ?, ?, NOW(3))", account, item, quantity);
    }

    private int owned(long account, long item) {
        return db.queryForObject("SELECT quantity FROM inventory WHERE account_id = ? AND item_def_id = ?", Integer.class, account, item);
    }

    private List<String> problems(long account) {
        NightlyCheck check = checks.stream().filter(c -> c.name().equals("battle-uses")).findFirst().orElseThrow(IllegalStateException::new);
        return check.problems().stream().filter(p -> p.startsWith("player " + account + ",")).collect(Collectors.toList());
    }

    private Answer events(String... events) throws Exception {
        return send(MockMvcRequestBuilders.post("/internal/events").header("X-Internal-Token", "test-token"),
                "{'events': [" + String.join(",", events) + "]}");
    }

    /** @param itemsUsed JSON, or null for a life without uses */
    private static String life(long account, UUID lifeId, String itemsUsed, Instant endedAt) {
        return "{'eventId': '" + lifeId + "', 'type': 'ResultRecorded', 'aggregateId': " + account + ", 'occurredAt': '" + endedAt
                + "', 'payload': {'mode': 'FFA', 'endedAt': '" + endedAt + "', 'score': 0, 'earned': 0, 'activeSeconds': 0, 'kills': 0,"
                + " 'botKills': 0, 'shapes': 0, 'gems': 0, 'maxLevel': 5, 'endReason': 'KILLED'"
                + (itemsUsed == null ? "" : ", 'itemsUsed': " + itemsUsed) + "}}";
    }
}
