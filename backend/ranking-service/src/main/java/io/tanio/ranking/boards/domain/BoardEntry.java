package io.tanio.ranking.boards.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.io.Serializable;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One player on one board, in one mode and period (ranking.md §5). Written only with the sums and maximums of the repository. */
@Entity
@Table(name = "leaderboard_entry")
@IdClass(BoardEntry.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BoardEntry extends AssignedIdEntity<BoardEntry.Key> {

    @Id
    private String board;
    @Id
    private String mode;
    @Id
    private String periodKey;
    @Id
    private Long subjectId;
    private long value;
    private Instant reachedAt;

    @Override
    public Key getId() {
        return new Key(board, mode, periodKey, subjectId);
    }

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private String board;
        private String mode;
        private String periodKey;
        private Long subjectId;
    }
}
