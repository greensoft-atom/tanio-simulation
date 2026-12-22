package io.tanio.lobby.live.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.tanio.common.error.ApiException;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongPredicate;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** Parties in memory (lobby.md §10, D141): invites, the lead, leaving, blocks, members without a socket. */
class PartyBookTest {

    private static final Instant T0 = Instant.parse("2026-12-22T12:00:00Z");

    private final PartyBook book = new PartyBook();
    private final Set<Long> offline = new HashSet<>();
    private final LongPredicate online = account -> !offline.contains(account);
    /** No block with anybody. */
    private static final LongPredicate NOBODY = account -> false;

    @Test
    void theFirstAcceptedInviteMakesThePartyAndOnlyTheLeaderInvitesMore() {
        PartyBook.Outcome first = join(1, 2);
        assertThat(parties(first)).containsExactly("1:[1, 2]");
        assertThat(parties(join(1, 3))).containsExactly("1:[1, 2, 3]");
        assertRefused(() -> book.invite(2, 4, NOBODY, T0), "PARTY_NOT_LEADER");
        join(1, 4);
        assertRefused(() -> book.invite(1, 5, NOBODY, T0), "PARTY_FULL");
        assertRefused(() -> book.invite(5, 2, NOBODY, T0), "PARTY_INVITE_NOT_POSSIBLE");
        assertThat(book.of(3).getMembers()).containsExactly(1L, 2L, 3L, 4L);
    }

    @Test
    void anInviteRunsOutAfter60SecondsAndANewPartyNeedsTheInviterOnline() {
        PartyBook.Invite late = book.invite(1, 2, NOBODY, T0);
        assertRefused(() -> book.accept(2, late.id, online, NOBODY, T0.plusSeconds(60)), "PARTY_INVITE_GONE");

        PartyBook.Invite invite = book.invite(1, 2, NOBODY, T0);
        assertThat(book.invite(1, 2, NOBODY, T0.plusSeconds(30)).id).as("the same invite, renewed").isEqualTo(invite.id);
        offline.add(1L);
        assertRefused(() -> book.accept(2, invite.id, online, NOBODY, T0.plusSeconds(31)), "PARTY_INVITE_GONE");

        PartyBook.Invite declined = book.invite(1, 3, NOBODY, T0);
        book.decline(3, declined.id);
        assertRefused(() -> book.accept(3, declined.id, online, NOBODY, T0), "PARTY_INVITE_GONE");
        assertRefused(() -> book.decline(4, book.invite(1, 3, NOBODY, T0).id), "PARTY_INVITE_GONE");
    }

    @Test
    void theLeadPassesToTheOldestMemberAndOneMemberLeftEndsTheParty() {
        join(1, 2);
        join(1, 3);
        PartyBook.Outcome left = book.leave(1);
        assertThat(gone(left)).containsExactly("1:LEFT");
        assertThat(book.of(2).getLeader()).isEqualTo(2);
        assertThat(parties(left)).containsExactly("2:[2, 3]");

        PartyBook.Outcome ended = book.leave(3);
        assertThat(gone(ended)).containsExactly("3:LEFT", "2:ENDED");
        assertThat(ended.changed).isEmpty();
        assertThat(book.leave(3).gone).as("idempotent").isEmpty();
        assertThat(book.sizes()).containsExactly(0, 0, 0, 0);
    }

    @Test
    void kickPromoteAndBlocks() {
        join(1, 2);
        join(1, 3);
        assertRefused(() -> book.kick(2, 3), "PARTY_NOT_LEADER");
        assertRefused(() -> book.kick(1, 9), "VALIDATION_FAILED");
        assertThat(gone(book.kick(1, 3))).containsExactly("3:KICKED");
        assertThat(book.promote(1, 2).changed.get(book.of(1).getPartyId()).getLeader()).isEqualTo(2);

        assertThat(gone(book.blocked(2, 1))).as("the leader blocks: the other one is kicked").containsExactly("1:KICKED", "2:ENDED");

        join(1, 2);
        join(1, 3);
        assertThat(gone(book.blocked(3, 2))).as("a member blocks: it leaves").containsExactly("3:LEFT");
        assertThat(book.of(1).getMembers()).containsExactly(1L, 2L);
    }

    @Test
    void anotherAcceptedInviteLeavesTheOldParty() {
        PartyBook.Invite earlier = book.invite(4, 3, NOBODY, T0); // before 3 was in a party
        join(1, 2);
        join(1, 3);
        PartyBook.Outcome moved = book.accept(3, earlier.id, online, NOBODY, T0);
        assertThat(gone(moved)).containsExactly("3:LEFT");
        assertThat(book.of(1).getMembers()).containsExactly(1L, 2L);
        assertThat(book.of(4).getMembers()).containsExactly(4L, 3L);
    }

    @Test
    void aBlockOlderThanThePartyKeepsTheTwoApart() {
        LongPredicate blockedWith3 = account -> account == 3;
        PartyBook.Invite toFour = book.invite(1, 4, NOBODY, T0);
        join(1, 3);
        assertRefused(() -> book.invite(1, 2, account -> account == 3, T0), "PARTY_INVITE_NOT_POSSIBLE");
        assertRefused(() -> book.accept(4, toFour.id, online, blockedWith3, T0), "PARTY_INVITE_GONE");
        assertThat(book.of(1).getMembers()).containsExactly(1L, 3L);
        assertRefused(() -> book.invite(5, 6, account -> account == 5, T0), "PARTY_INVITE_NOT_POSSIBLE");
    }

    @Test
    void anInviteBelongsToThePartyOfItsSender() {
        join(1, 2);
        join(1, 3);
        PartyBook.Invite toFour = book.invite(1, 4, NOBODY, T0);
        book.leave(1);
        assertRefused(() -> book.accept(4, toFour.id, online, NOBODY, T0), "PARTY_INVITE_GONE");
        assertThat(book.of(1)).as("the sender isn't pulled into a new party").isNull();

        PartyBook.Invite toFive = book.invite(2, 5, NOBODY, T0); // 2 leads now
        book.leave(3);
        assertRefused(() -> book.accept(5, toFive.id, online, NOBODY, T0), "PARTY_INVITE_GONE");

        PartyBook.Invite toSix = book.invite(7, 6, NOBODY, T0);
        PartyBook.Invite toEight = book.invite(7, 8, NOBODY, T0);
        book.accept(6, toSix.id, online, NOBODY, T0);
        book.accept(8, toEight.id, online, NOBODY, T0);
        assertThat(book.of(7).getMembers()).as("invites of before the party belong to it").containsExactly(7L, 6L, 8L);

        PartyBook.Invite toNine = book.invite(10, 9, NOBODY, T0);
        join(11, 10); // the sender joins another party as a member
        assertRefused(() -> book.accept(9, toNine.id, online, NOBODY, T0), "PARTY_INVITE_GONE");
        assertThat(book.matesOf(10)).containsExactly(11L);
        assertThat(book.matesOf(9)).isEmpty();
    }

    @Test
    void aMemberWithoutASocketFor60SecondsLeaves() {
        join(1, 2);
        join(1, 3);
        offline.add(2L);
        book.socketClosed(2, T0);
        assertThat(book.tick(T0.plusSeconds(59), online).gone).isEmpty();
        assertThat(gone(book.tick(T0.plusSeconds(60), online))).containsExactly("2:OFFLINE");

        book.socketClosed(3, T0); // the late close of a replaced socket: the account is online
        assertThat(book.tick(T0.plusSeconds(61), online).gone).isEmpty();
        assertThat(book.sizes()).as("1 party, 2 members, no invites, nobody gone").containsExactly(1, 2, 0, 0);
    }

    @Test
    void anAdminBreaksAParty() {
        join(1, 2);
        join(1, 3);
        long id = book.of(1).getPartyId();
        assertThat(gone(book.breakUp(id))).containsExactly("1:BROKEN", "2:BROKEN", "3:BROKEN");
        assertThat(book.breakUp(id)).isNull();
        assertThat(book.sizes()).containsExactly(0, 0, 0, 0);
    }

    private PartyBook.Outcome join(long leader, long member) {
        return book.accept(member, book.invite(leader, member, NOBODY, T0).id, online, NOBODY, T0);
    }

    private static List<String> parties(PartyBook.Outcome outcome) {
        return outcome.changed.values().stream().map(p -> p.getLeader() + ":" + p.getMembers()).collect(Collectors.toList());
    }

    private static List<String> gone(PartyBook.Outcome outcome) {
        return outcome.gone.stream().map(g -> g.getAccountId() + ":" + g.getReason()).collect(Collectors.toList());
    }

    private static void assertRefused(Executable call, String code) {
        assertThatThrownBy(call::execute).isInstanceOf(ApiException.class).extracting(e -> ((ApiException) e).getCode()).isEqualTo(code);
    }
}
