package io.tanio.player;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.test.Answer;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Unlocking tank classes with the free choices. With gems: ShopApiTest. */
class TankClassApiTest extends ApiTest {

    @Test
    void theFirstChoice() throws Exception {
        long account = newPlayer(1, 0, 0);
        assertThat(get(account, "/me/tank-classes").getBody().toString()).isEqualTo("{\"freeChoices\":1,"
                + "\"unlocked\":[\"SimpleCanon\",\"DoubleCanon\",\"FlankCanon\",\"MachineGun\",\"Sniper\"],"
                + "\"available\":[\"TripleCanon\",\"TripleStraightCanon\",\"DoubleFlankCanon\",\"QuadCanon\",\"TripleBackCanon\",\"DualMachineGun\","
                + "\"Hunter\",\"Triplet\",\"Soultaker\",\"SuperSniper\"]}");
        assertThat(unlock(account, "Septa").errorCode()).isEqualTo("CLASS_PARENT_MISSING");
        assertThat(unlock(account, "Sniper").errorCode()).as("everybody has it").isEqualTo("CLASS_ALREADY_UNLOCKED");
        assertThat(unlock(account, "NoSuchClass").errorCode()).isEqualTo("CLASS_NOT_FOUND");
        assertThat(unlock(account, String.join("", Collections.nCopies(30, "Ü 1"))).errorCode()).isEqualTo("CLASS_NOT_FOUND");
        Answer answer = unlock(account, "TripleCanon");
        assertThat(answer.text("freeChoices")).isEqualTo("0");
        assertThat(answer.getBody().get("unlocked").toString()).contains("\"TripleCanon\"");
        assertThat(answer.getBody().get("available").toString()).contains("\"Septa\"").doesNotContain("\"TripleCanon\"");
        assertThat(unlock(account, "Septa").errorCode()).isEqualTo("CLASS_NO_CHOICE");
        assertThat(get(account, "/me").text("freeClassChoices")).isEqualTo("0");
        assertThat(db.queryForObject("SELECT source FROM player_tank_class WHERE account_id = ?", String.class, account)).isEqualTo("CHOICE");
    }

    @Test
    void oneChoiceIsUsedOnce() throws Exception {
        String[] wanted = {"TripleCanon", "QuadCanon", "Hunter", "Triplet", "Soultaker", "SuperSniper"};
        for (int round = 0; round < 10; round++) {
            long account = newPlayer(15, 0, 0);
            List<Answer> answers = parallel(6, i -> () -> unlock(account, wanted[i]));
            assertThat(answers.stream().filter(a -> a.getStatus() == 200)).hasSize(2);
            assertThat(answers.stream().filter(a -> a.errorCode().equals("CLASS_NO_CHOICE"))).hasSize(4);
        }
    }

    @Test
    void theSameKeyUsesOneChoice() throws Exception {
        long account = newPlayer(15, 0, 0);
        String key = UUID.randomUUID().toString();
        Answer first = post(account, "/me/tank-classes/Hunter/unlock", key, null);
        assertThat(post(account, "/me/tank-classes/Hunter/unlock", key, null)).isEqualTo(first);
        assertThat(first.text("freeChoices")).isEqualTo("1");
        assertThat(post(account, "/me/tank-classes/Triplet/unlock", key, null).errorCode()).isEqualTo("IDEMPOTENCY_KEY_REUSED");
    }

    private Answer unlock(long account, String classId) throws Exception {
        return post(account, "/me/tank-classes/{id}/unlock", UUID.randomUUID().toString(), null, classId);
    }
}
