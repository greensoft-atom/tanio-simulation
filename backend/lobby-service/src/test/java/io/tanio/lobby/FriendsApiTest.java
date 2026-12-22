package io.tanio.lobby;

import static org.assertj.core.api.Assertions.assertThat;

import io.tanio.test.Answer;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Friends, requests, blocks, cards and search (lobby.md §8, D139). */
class FriendsApiTest extends ApiTest {

    @Test
    void aRequestByNameIsAcceptedAndBothAreFriends() throws Exception {
        long a = player();
        long b = player();
        Answer sent = request(a, "{'nickname': 'P" + b + "', 'tag': 42}");
        assertThat(sent.getStatus()).isEqualTo(200);
        assertThat(sent.text("result")).isEqualTo("SENT");
        assertThat(sent.text("request.card.name")).isEqualTo("P" + b + "#0042");
        assertThat(request(a, "{'accountId': " + b + "}").text("request.id")).as("sent twice: the same request")
                .isEqualTo(sent.text("request.id"));

        Answer incoming = get(b, "/social/friend-requests");
        assertThat(incoming.at("incoming").size()).isEqualTo(1);
        assertThat(incoming.text("incoming.0.card.name")).isEqualTo("P" + a + "#0042");
        assertThat(get(a, "/social/friend-requests").at("outgoing").size()).isEqualTo(1);

        Answer accepted = post(b, "/social/friend-requests/{id}/accept", null, sent.text("request.id"));
        assertThat(accepted.getStatus()).isEqualTo(200);
        assertThat(accepted.text("accountId")).isEqualTo(String.valueOf(a));
        assertThat(friendIds(a)).containsExactly(b);
        assertThat(friendIds(b)).containsExactly(a);
        assertThat(get(b, "/social/friend-requests").at("incoming").size()).isZero();
        assertThat(request(a, "{'accountId': " + b + "}").errorCode()).isEqualTo("FRIEND_ALREADY");
        assertThat(post(b, "/social/friend-requests/{id}/accept", null, sent.text("request.id")).errorCode())
                .isEqualTo("FRIEND_REQUEST_NOT_FOUND");
    }

    @Test
    void twoCrossingRequestsMakeOneFriendship() throws Exception {
        long a = player();
        long b = player();
        assertThat(request(a, "{'accountId': " + b + "}").text("result")).isEqualTo("SENT");
        Answer back = request(b, "{'accountId': " + a + "}");
        assertThat(back.text("result")).isEqualTo("FRIENDS");
        assertThat(back.text("friend.accountId")).isEqualTo(String.valueOf(a));
        assertThat(count("friend_request WHERE from_account_id IN (?, ?)", a, b)).isZero();

        long c = player();
        long d = player();
        List<Answer> both = parallel(2, i -> () -> request(i == 0 ? c : d, "{'accountId': " + (i == 0 ? d : c) + "}"));
        assertThat(both).extracting(Answer::getStatus).containsOnly(200);
        assertThat(both).extracting(answer -> answer.text("result")).containsExactlyInAnyOrder("SENT", "FRIENDS");
        assertThat(count("friendship WHERE account_id IN (?, ?)", c, d)).isEqualTo(2);
        assertThat(count("friend_request WHERE from_account_id IN (?, ?)", c, d)).isZero();
    }

    @Test
    void refusals() throws Exception {
        long a = player();
        long b = player();
        assertThat(request(a, "{'accountId': " + a + "}").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(request(a, "{'nickname': 'P" + a + "', 'tag': 42}").errorCode()).as("myself by name").isEqualTo("VALIDATION_FAILED");
        assertThat(request(a, "{'nickname': 'P" + b + "'}").errorCode()).as("a tag is missing").isEqualTo("VALIDATION_FAILED");
        assertThat(request(a, "{'nickname': 'Nobody" + a + "', 'tag': 1}").errorCode()).isEqualTo("PLAYER_NOT_FOUND");
        assertThat(request(a, "{'accountId': 987654321}").errorCode()).isEqualTo("PLAYER_NOT_FOUND");

        assertThat(put(b, "/social/blocks/" + a, null).getStatus()).isEqualTo(204);
        Answer blocked = request(a, "{'nickname': 'P" + b + "', 'tag': 42}");
        assertThat(blocked.getStatus()).isEqualTo(409);
        assertThat(blocked.errorCode()).as("the same code as for a full list: the block stays unknown").isEqualTo("FRIEND_NOT_POSSIBLE");
        assertThat(request(b, "{'accountId': " + a + "}").errorCode()).isEqualTo("FRIEND_NOT_POSSIBLE");

        long full = player();
        friendsOf(full, 200);
        assertThat(request(a, "{'accountId': " + full + "}").errorCode()).isEqualTo("FRIEND_NOT_POSSIBLE");
        assertThat(request(full, "{'accountId': " + a + "}").errorCode()).isEqualTo("FRIEND_LIMIT");

        long busy = player();
        for (int i = 0; i < 50; i++) {
            db.update("INSERT INTO friend_request (from_account_id, to_account_id, created_at) VALUES (?, ?, NOW(3))", busy, 900_000 + i);
        }
        assertThat(request(busy, "{'accountId': " + a + "}").errorCode()).isEqualTo("FRIEND_LIMIT");
        clock.goForward(Duration.ofDays(31));
        assertThat(request(busy, "{'accountId': " + a + "}").text("result")).as("after 30 days the old requests are gone")
                .isEqualTo("SENT");
    }

    @Test
    void theLimitsHoldForCrossingRequestsAndComeBeforeTheBlock() throws Exception {
        long a = player();
        long b = player();
        String id = request(b, "{'accountId': " + a + "}").text("request.id");
        friendsOf(a, 200);
        assertThat(request(a, "{'accountId': " + b + "}").errorCode()).as("b asked first, but a is full").isEqualTo("FRIEND_LIMIT");
        assertThat(post(a, "/social/friend-requests/{id}/accept", null, id).errorCode()).isEqualTo("FRIEND_LIMIT");

        long c = player();
        long d = player();
        request(d, "{'accountId': " + c + "}");
        friendsOf(d, 200);
        assertThat(request(c, "{'accountId': " + d + "}").errorCode()).isEqualTo("FRIEND_NOT_POSSIBLE");
        assertThat(friendIds(c)).isEmpty();

        long busy = player();
        long blocker = player();
        put(blocker, "/social/blocks/" + busy, null);
        for (int i = 0; i < 50; i++) {
            db.update("INSERT INTO friend_request (from_account_id, to_account_id, created_at) VALUES (?, ?, NOW(3))", busy, 910_000 + i);
        }
        assertThat(request(busy, "{'accountId': " + blocker + "}").errorCode()).as("the same answer as without the block")
                .isEqualTo("FRIEND_LIMIT");
    }

    @Test
    void aRequestOfAPlayerBannedMeanwhileCanNotBeAccepted() throws Exception {
        long a = player();
        long b = player();
        String id = request(b, "{'accountId': " + a + "}").text("request.id");
        assertDone(events(card(b, "P" + b, 42, "BANNED", 2)));
        assertThat(post(a, "/social/friend-requests/{id}/accept", null, id).errorCode()).isEqualTo("FRIEND_REQUEST_NOT_FOUND");
        assertThat(friendIds(a)).isEmpty();
    }

    @Test
    void declineCancelRemove() throws Exception {
        long a = player();
        long b = player();
        String id = request(a, "{'accountId': " + b + "}").text("request.id");
        assertThat(post(a, "/social/friend-requests/{id}/decline", null, id).errorCode()).as("only the receiver declines")
                .isEqualTo("FRIEND_REQUEST_NOT_FOUND");
        assertThat(post(b, "/social/friend-requests/{id}/decline", null, id).getStatus()).isEqualTo(204);
        assertThat(get(a, "/social/friend-requests").at("outgoing").size()).isZero();

        String again = request(a, "{'accountId': " + b + "}").text("request.id");
        assertThat(delete(b, "/social/friend-requests/{id}", again).errorCode()).as("only the sender cancels")
                .isEqualTo("FRIEND_REQUEST_NOT_FOUND");
        assertThat(delete(a, "/social/friend-requests/{id}", again).getStatus()).isEqualTo(204);
        assertThat(get(b, "/social/friend-requests").at("incoming").size()).isZero();

        request(a, "{'accountId': " + b + "}");
        request(b, "{'accountId': " + a + "}");
        assertThat(delete(b, "/social/friends/{id}", a).getStatus()).isEqualTo(204);
        assertThat(friendIds(a)).isEmpty();
        assertThat(delete(b, "/social/friends/{id}", a).getStatus()).as("idempotent").isEqualTo(204);
    }

    @Test
    void aBlockEndsTheFriendshipAndTheRequests() throws Exception {
        long a = player();
        long b = player();
        long c = player();
        request(a, "{'accountId': " + b + "}");
        request(b, "{'accountId': " + a + "}");
        request(c, "{'accountId': " + a + "}");
        assertThat(put(a, "/social/blocks/" + b, null).getStatus()).isEqualTo(204);
        assertThat(put(a, "/social/blocks/" + c, null).getStatus()).isEqualTo(204);
        assertThat(put(a, "/social/blocks/" + c, null).getStatus()).as("idempotent").isEqualTo(204);
        assertThat(friendIds(a)).isEmpty();
        assertThat(get(a, "/social/friend-requests").at("incoming").size()).isZero();
        Answer blocks = get(a, "/social/blocks");
        assertThat(blocks.getBody()).hasSize(2);
        assertThat(blocks.text("0.accountId")).as("newest first").isEqualTo(String.valueOf(c));

        assertThat(delete(a, "/social/blocks/" + b).getStatus()).isEqualTo(204);
        assertThat(delete(a, "/social/blocks/" + b).getStatus()).as("idempotent").isEqualTo(204);
        assertThat(request(b, "{'accountId': " + a + "}").text("result")).isEqualTo("SENT");
        assertThat(put(a, "/social/blocks/" + a, null).errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(put(a, "/social/blocks/987654321", null).errorCode()).isEqualTo("PLAYER_NOT_FOUND");

        long many = player();
        for (int i = 0; i < 500; i++) {
            db.update("INSERT INTO block (account_id, blocked_account_id, created_at) VALUES (?, ?, NOW(3))", many, 800_000 + i);
        }
        assertThat(put(many, "/social/blocks/" + a, null).errorCode()).isEqualTo("BLOCK_LIMIT");
    }

    @Test
    void cardsComeFromProfileChangedAndHiddenOnesAreNeverShown() throws Exception {
        long a = player();
        long b = player();
        request(a, "{'accountId': " + b + "}");
        request(b, "{'accountId': " + a + "}");
        assertDone(events(card(b, "Renamed" + b, 7, "ACTIVE", 3)));
        assertDone(events(card(b, "Old" + b, 7, "ACTIVE", 2)));
        assertThat(get(a, "/social/friends").text("0.name")).as("an older version is ignored").isEqualTo("Renamed" + b + "#0007");

        assertDone(events(card(b, "Renamed" + b, 7, "BANNED", 4)));
        assertThat(get(a, "/social/friends").getBody()).as("banned: still a friend, but not shown").isEmpty();
        assertThat(friendIds(a)).containsExactly(b);
        assertThat(search(a, "Renamed" + b + "#0007").getBody()).isEmpty();

        long fresh = newAccount();
        assertThat(request(a, "{'accountId': " + fresh + "}").errorCode()).as("no card yet").isEqualTo("PLAYER_NOT_FOUND");
        assertThat(request(fresh, "{'accountId': " + a + "}").text("result")).as("its own card may still be on the way")
                .isEqualTo("SENT");
        assertThat(get(a, "/social/friend-requests").at("incoming").size()).as("shown when the card has arrived").isZero();
        assertDone(events(card(fresh, "Fresh" + fresh, 1, "ACTIVE", 1)));
        assertThat(get(a, "/social/friend-requests").text("incoming.0.card.name")).isEqualTo("Fresh" + fresh + "#0001");
    }

    @Test
    void aDeletedAccountLeavesAllLists() throws Exception {
        long a = player();
        long b = player();
        long c = player();
        request(a, "{'accountId': " + b + "}");
        request(b, "{'accountId': " + a + "}");
        request(a, "{'accountId': " + c + "}");
        put(c, "/social/blocks/" + a, null);
        assertDone(events(status(a, "DELETED")));
        assertThat(count("friendship WHERE account_id = ? OR friend_id = ?", a, a)).isZero();
        assertThat(count("friend_request WHERE from_account_id = ? OR to_account_id = ?", a, a)).isZero();
        assertThat(count("block WHERE account_id = ? OR blocked_account_id = ?", a, a)).isZero();
    }

    @Test
    void searchByPrefixOrFullName() throws Exception {
        long me = player();
        long x = player();
        long y = player();
        long blocker = player();
        String prefix = "Zq" + me;
        assertDone(events(card(x, prefix + "b", 1, "ACTIVE", 2), card(y, prefix + "a", 2, "ACTIVE", 2),
                card(blocker, prefix + "c", 3, "ACTIVE", 2)));
        put(blocker, "/social/blocks/" + me, null);

        Answer found = search(me, prefix);
        assertThat(found.getBody()).hasSize(3);
        assertThat(found.text("0.name")).as("by name").isEqualTo(prefix + "a#0002");
        assertThat(found.text("2.name")).as("a blocker is found too: hiding it would show the block").isEqualTo(prefix + "c#0003");
        assertThat(search(me, prefix + "b#0001").getBody()).hasSize(1);
        assertThat(search(me, prefix + "b#0002").getBody()).isEmpty();
        assertThat(search(me, "P" + me + "#0042").getBody()).as("never the one who searches").isEmpty();
        assertThat(search(me, "Zq").errorCode()).isEqualTo("VALIDATION_FAILED");
        assertThat(search(me, "%%%").getBody()).as("% is a normal character").isEmpty();
    }

    private Answer request(long account, String body) throws Exception {
        return post(account, "/social/friend-requests", body);
    }

    private Answer search(long account, String query) throws Exception {
        return get(account, "/social/players/search?q={q}", query);
    }

    private List<Long> friendIds(long account) {
        return db.queryForList("SELECT friend_id FROM friendship WHERE account_id = ?", Long.class, account);
    }

    /** Friendships with accounts that have no card. */
    private void friendsOf(long account, int count) {
        for (int i = 0; i < count; i++) {
            db.update("INSERT INTO friendship (account_id, friend_id, created_at) VALUES (?, ?, NOW(3)), (?, ?, NOW(3))",
                    account, 700_000 + account * 1000 + i, 700_000 + account * 1000 + i, account);
        }
    }
}
