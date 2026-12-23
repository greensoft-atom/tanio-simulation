package io.tanio.lobby.contest.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.io.Serializable;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A player on a guild's roster of a tournament (D186): one roster per player and tournament (the primary key). */
@Entity
@Table(name = "contest_roster")
@IdClass(ContestRoster.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContestRoster extends AssignedIdEntity<ContestRoster.Key> {

    @Id
    private Long contestId;
    @Id
    private Long accountId;
    private long guildId;
    /** After the first playersPerSide of the list; any of them may play. */
    private boolean substitute;

    public static ContestRoster of(long contestId, long accountId, long guildId, boolean substitute) {
        ContestRoster r = new ContestRoster();
        r.contestId = contestId;
        r.accountId = accountId;
        r.guildId = guildId;
        r.substitute = substitute;
        return r;
    }

    public void setSubstitute(boolean substitute) {
        this.substitute = substitute;
    }

    @Override
    public Key getId() {
        return new Key(contestId, accountId);
    }

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long contestId;
        private Long accountId;
    }
}
