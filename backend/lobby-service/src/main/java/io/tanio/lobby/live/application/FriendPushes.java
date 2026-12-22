package io.tanio.lobby.live.application;

import io.tanio.lobby.social.application.CardInfo;
import io.tanio.lobby.social.application.CardService;
import io.tanio.lobby.social.application.FriendNews;
import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collections;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * The news of the module social, pushed to both sides after the commit (lobby.md §3, §8), and the watchers of presence kept up to
 * date. A change that was undone is never pushed.
 */
@Component
@RequiredArgsConstructor
class FriendPushes {

    private final Sockets sockets;
    private final PresenceBook presence;
    private final PartyService parties;
    private final CardService cards;
    private final Clock clock;

    @TransactionalEventListener
    public void requestSent(FriendNews.RequestSent news) {
        sockets.push(news.getTo(), "friend.request", news.getRequest());
    }

    @TransactionalEventListener
    public void requestGone(FriendNews.RequestGone news) {
        sockets.push(Arrays.asList(news.getFrom(), news.getTo()), "friend.request.gone", Collections.singletonMap("id", news.getRequestId()));
    }

    @TransactionalEventListener
    public void friendsMade(FriendNews.FriendsMade news) {
        presence.friendsMade(news.getA(), news.getB());
        Instant now = clock.instant();
        added(news.getA(), news.getB(), now);
        added(news.getB(), news.getA(), now);
    }

    @TransactionalEventListener
    public void friendsParted(FriendNews.FriendsParted news) {
        presence.friendsParted(news.getA(), news.getB());
        sockets.push(news.getA(), "friend.removed", Collections.singletonMap("accountId", news.getB()));
        sockets.push(news.getB(), "friend.removed", Collections.singletonMap("accountId", news.getA()));
    }

    /** A block between two members of a party: one of them leaves it (lobby.md §10). The friendship's end came as FriendsParted. */
    @TransactionalEventListener
    public void blocked(FriendNews.Blocked news) {
        parties.blocked(news.getBy(), news.getBlocked());
    }

    /** The new friend's card and presence; nothing while its card isn't visible (it shows up with the friend list later). */
    private void added(long to, long friend, Instant now) {
        cards.visible(friend).ifPresent(card -> sockets.push(to, "friend.added", new Added(card, presence.of(friend, now))));
    }

    @Value
    static class Added {
        CardInfo card;
        PresenceInfo presence;
    }
}
