package io.tanio.lobby.contest.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.io.Serializable;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A guild in a contest. A season has rows only from its close: its placed guilds, with the season rating as points. */
@Entity
@Table(name = "contest_entry")
@IdClass(ContestEntry.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContestEntry extends AssignedIdEntity<ContestEntry.Key> {

    @Id
    private Long contestId;
    @Id
    private Long guildId;
    @Enumerated(EnumType.STRING)
    private ContestEntryStatus status;
    private Integer seed;
    private long points;
    private Integer finalPlace;
    private Instant registeredAt;

    /** A placed guild of a closing contest. */
    public static ContestEntry placed(long contestId, long guildId, long points, int place, Instant now) {
        ContestEntry e = new ContestEntry();
        e.contestId = contestId;
        e.guildId = guildId;
        e.status = ContestEntryStatus.ACTIVE;
        e.points = points;
        e.finalPlace = place;
        e.registeredAt = now;
        return e;
    }

    /** The registration of a guild for a tournament (D186); a guild after the first max_guilds waits. */
    public static ContestEntry registered(long contestId, long guildId, Instant now) {
        ContestEntry e = new ContestEntry();
        e.contestId = contestId;
        e.guildId = guildId;
        e.status = ContestEntryStatus.REGISTERED;
        e.registeredAt = now;
        return e;
    }

    public void checkedIn() {
        status = ContestEntryStatus.CHECKED_IN;
    }

    /** It took a place of the bracket with this seed (1 is the best). */
    public void seated(int seedNumber) {
        status = ContestEntryStatus.ACTIVE;
        seed = seedNumber;
    }

    public void out() {
        status = ContestEntryStatus.OUT;
    }

    /** The close of a points event: its place, or out (a guild that is gone). */
    public void closed(Integer place) {
        finalPlace = place;
        status = place == null ? ContestEntryStatus.OUT : ContestEntryStatus.ACTIVE;
    }

    @Override
    public Key getId() {
        return new Key(contestId, guildId);
    }

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long contestId;
        private Long guildId;
    }
}
