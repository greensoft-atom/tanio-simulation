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

/** The account blocked the other one (lobby.md §8): no friendship, requests, presence, chat or invites between them. */
@Entity
@Table(name = "block")
@IdClass(Block.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Block extends AssignedIdEntity<Block.Key> {

    @Id
    private Long accountId;
    @Id
    private Long blockedAccountId;
    private Instant createdAt;

    public static Block of(long accountId, long blockedAccountId, Instant at) {
        Block block = new Block();
        block.accountId = accountId;
        block.blockedAccountId = blockedAccountId;
        block.createdAt = at;
        return block;
    }

    @Override
    public Key getId() {
        return new Key(accountId, blockedAccountId);
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private Long accountId;
        private Long blockedAccountId;
    }
}
