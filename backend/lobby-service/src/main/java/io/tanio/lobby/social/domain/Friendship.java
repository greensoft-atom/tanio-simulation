package io.tanio.lobby.social.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.io.Serializable;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One direction of a friendship: every friendship is two rows, A → B and B → A, written and deleted together (lobby.md §8). */
@Entity
@Table(name = "friendship")
@IdClass(Friendship.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Friendship extends AssignedIdEntity<Friendship.Key> {

    @Id
    private Long accountId;
    @Id
    private Long friendId;
    private Instant createdAt;

    static Friendship of(long accountId, long friendId, Instant at) {
        Friendship row = new Friendship();
        row.accountId = accountId;
        row.friendId = friendId;
        row.createdAt = at;
        return row;
    }

    /** Both rows of a new friendship. */
    public static Friendship[] between(long a, long b, Instant at) {
        return new Friendship[] {of(a, b, at), of(b, a, at)};
    }

    @Override
    public Key getId() {
        return new Key(accountId, friendId);
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Long accountId;
        private Long friendId;
    }
}
