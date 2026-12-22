package io.tanio.lobby.social.domain;

import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** An open friend request (lobby.md §8). Accept, decline and cancel delete it; after 30 days it counts as gone and is purged. */
@Entity
@Table(name = "friend_request")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FriendRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long fromAccountId;
    private long toAccountId;
    private Instant createdAt;

    public static FriendRequest of(long from, long to, Instant at) {
        FriendRequest request = new FriendRequest();
        request.fromAccountId = from;
        request.toAccountId = to;
        request.createdAt = at;
        return request;
    }

    /** @param since requests made before this are gone (30 days) */
    public boolean isOpen(Instant since) {
        return createdAt.isAfter(since);
    }

    /** Sent again after it had run out: the same row, so the unique key (from, to) never sees two. */
    public void renew(Instant at) {
        createdAt = at;
    }
}
