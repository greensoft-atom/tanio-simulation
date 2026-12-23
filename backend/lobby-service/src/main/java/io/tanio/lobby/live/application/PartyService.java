package io.tanio.lobby.live.application;

import com.fasterxml.jackson.databind.JsonNode;
import io.tanio.common.error.ApiException;
import io.tanio.lobby.guild.application.GuildDirectory;
import io.tanio.lobby.play.application.PartyNotReady;
import io.tanio.lobby.play.application.PlayAnswer;
import io.tanio.lobby.play.application.PlayService;
import io.tanio.lobby.social.application.CardInfo;
import io.tanio.lobby.social.application.CardService;
import io.tanio.lobby.social.application.FriendService;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * The party messages of the lobby socket (lobby.md §10, D141): invite, accept, decline, leave, kick, promote and play. The party
 * itself is in {@link PartyBook}; here are the checks that need the friends and the sockets, and the pushes.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PartyService {

    private final PartyBook book;
    private final Sockets sockets;
    private final PresenceBook presence;
    private final CardService cards;
    private final FriendService friends;
    private final GuildDirectory guilds;
    private final PlayService play;
    private final Clock clock;

    /** One message of type party.*; errors go back as error frames. */
    void handle(LiveSocket socket, Long rid, String type, JsonNode data) {
        long me = socket.getAccountId();
        try {
            switch (type) {
                case "party.invite":
                    invite(socket, rid, me, accountId(data));
                    return;
                case "party.accept":
                    long inviteId = id(data, "inviteId");
                    Set<Long> blocked = friends.blockedEitherWay(me);
                    push(book.accept(me, inviteId, sockets::isOnline, blocked::contains, clock.instant()));
                    break;
                case "party.decline":
                    book.decline(me, id(data, "inviteId"));
                    break;
                case "party.leave":
                    push(book.leave(me));
                    break;
                case "party.kick":
                    push(book.kick(me, accountId(data)));
                    break;
                case "party.promote":
                    push(book.promote(me, accountId(data)));
                    break;
                case "party.play":
                    play(me, data.path("mode").asText(""));
                    break;
                default:
                    throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Unknown message type " + type);
            }
            sockets.ok(socket, rid, null);
        } catch (PartyNotReady e) {
            sockets.error(socket, rid, e.getCode(), e.getMessage(), e.getAccountIds());
        } catch (ApiException e) {
            sockets.error(socket, rid, e.getCode(), e.getMessage());
        }
    }

    /** A block between two members (FriendNews.Blocked, after the commit). */
    public void blocked(long by, long blocked) {
        push(book.blocked(by, blocked));
    }

    /** For admins: every party with the cards of its members. */
    public List<PartyInfo> list() {
        List<PartyInfo> result = new ArrayList<>();
        for (PartyBook.Snapshot party : book.all()) {
            result.add(info(party));
        }
        return result;
    }

    public boolean exists(long partyId) {
        return book.exists(partyId);
    }

    /** For admins: every member gets party.gone with BROKEN. @return false if there is no such party */
    public boolean breakUp(long partyId) {
        PartyBook.Outcome outcome = book.breakUp(partyId);
        if (outcome == null) {
            return false;
        }
        push(outcome);
        return true;
    }

    /** For hello: the party of the account, if it still exists (a socket gone for less than 60 s keeps it). */
    PartyInfo of(long accountId) {
        PartyBook.Snapshot party = book.of(accountId);
        return party == null ? null : info(party);
    }

    void socketOpened(long accountId) {
        book.socketOpened(accountId);
    }

    void socketClosed(long accountId, Instant now) {
        book.socketClosed(accountId, now);
    }

    void tick(Instant now) {
        push(book.tick(now, sockets::isOnline));
    }

    /**
     * To a friend or a guild mate with a socket and without a block with any member (a block ends only the friendship of the two, and
     * may be older than the party; guild mates may have one). The invite is pushed with the inviter's card and the members.
     */
    private void invite(LiveSocket socket, Long rid, long me, long to) {
        if (to == me || !sockets.isOnline(to) || !presence.isFriend(me, to) && !guilds.sameGuild(me, to)) {
            throw PartyBook.notPossible();
        }
        Set<Long> blocked = friends.blockedEitherWay(to);
        PartyBook.Invite invite = book.invite(me, to, blocked::contains, clock.instant());
        PartyBook.Snapshot party = book.of(me);
        List<Long> members = party == null ? Collections.singletonList(me) : party.getMembers();
        Map<Long, CardInfo> found = cards.visible(members);
        List<CardInfo> memberCards = new ArrayList<>();
        for (Long member : members) {
            memberCards.add(card(found, member));
        }
        sockets.push(to, "party.invited", new Invited(invite.id, card(found, me), memberCards, invite.expiresAt));
        sockets.ok(socket, rid, Collections.singletonMap("inviteId", invite.id));
    }

    /**
     * party.play by the leader: every member gets match.found with its own ticket, or nobody plays. A member who leaves (or joins)
     * while the lobby looks for seats makes the party not ready.
     */
    private void play(long me, String mode) {
        PartyBook.Snapshot party = book.ledBy(me);
        Map<Long, Integer> versions = new HashMap<>();
        for (Long member : party.getMembers()) {
            LiveSocket socket = sockets.byAccount(member);
            if (socket != null) {
                versions.put(member, socket.getGameDataVersion());
            }
        }
        List<Long> order = new ArrayList<>(party.getMembers());
        order.remove(Long.valueOf(me));
        order.add(0, me);
        Map<Long, PlayAnswer> answers = play.playParty(order, mode, versions, () -> {
            PartyBook.Snapshot now = book.of(me);
            return now == null || now.getPartyId() != party.getPartyId() ? Collections.<Long>emptyList() : now.getMembers();
        });
        for (Map.Entry<Long, PlayAnswer> answer : answers.entrySet()) {
            sockets.push(answer.getKey(), "match.found", answer.getValue());
        }
        log.info("Party {}: {} players placed by {}", party.getPartyId(), answers.size(), me);
    }

    /**
     * After the lock of the book: party.gone to who left, then party to every member of a changed party. In this order, so a player
     * who moved from one party to another sees the new one last.
     */
    private void push(PartyBook.Outcome outcome) {
        for (PartyBook.Gone gone : outcome.gone) {
            Map<String, Object> data = new HashMap<>();
            data.put("partyId", gone.getPartyId());
            data.put("reason", gone.getReason());
            sockets.push(gone.getAccountId(), "party.gone", data);
        }
        for (PartyBook.Snapshot party : outcome.changed.values()) {
            sockets.push(party.getMembers(), "party", info(party));
        }
    }

    /** The members with their cards and presence, as the friends in hello. */
    private PartyInfo info(PartyBook.Snapshot party) {
        Map<Long, CardInfo> found = cards.visible(party.getMembers());
        Instant now = clock.instant();
        List<Member> members = new ArrayList<>();
        for (Long member : party.getMembers()) {
            members.add(new Member(card(found, member), presence.of(member, now)));
        }
        return new PartyInfo(party.getPartyId(), party.getLeader(), members, party.getCreatedAt());
    }

    private static CardInfo card(Map<Long, CardInfo> found, long accountId) {
        CardInfo card = found.get(accountId);
        return card != null ? card : CardInfo.unknown(accountId);
    }

    private static long accountId(JsonNode data) {
        return id(data, "accountId");
    }

    private static long id(JsonNode data, String field) {
        JsonNode value = data.path(field);
        if (!value.canConvertToLong() || value.asLong() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", field + ": a number above 0");
        }
        return value.asLong();
    }

    /** party {partyId, leader, members [{card, presence}], createdAt}: the members in the order they joined. */
    @Value
    public static class PartyInfo {
        long partyId;
        long leader;
        List<Member> members;
        Instant createdAt;
    }

    @Value
    public static class Member {
        CardInfo card;
        PresenceInfo presence;
    }

    /** party.invited: valid until expiresAt (60 s). */
    @Value
    static class Invited {
        long inviteId;
        CardInfo from;
        List<CardInfo> members;
        Instant expiresAt;
    }
}
