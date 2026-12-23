package io.tanio.lobby.contest.domain;

import io.tanio.lobby.guild.domain.StatPolicy;
import java.time.Instant;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A guild contest (guild-battles.md §5, D184). Its state is all here and in its entries and prize rows; every step of the engine
 * locks this row and checks the status first, so after a restart nothing runs twice.
 */
@Entity
@Table(name = "contest")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Contest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Enumerated(EnumType.STRING)
    private ContestType type;
    /** S3 for the contest of season 3, else null. */
    private String seasonKey;
    /** {"en": "...", "ko": "..."} */
    @Column(columnDefinition = "json")
    private String name;
    @Column(columnDefinition = "json")
    private String rules;
    /** {@link ContestPrizes} */
    @Column(columnDefinition = "json")
    private String prizes;
    @Enumerated(EnumType.STRING)
    private StatPolicy statPolicy;
    private int minGuildLevel;
    private Integer maxGuilds;
    private Instant registrationOpensAt;
    private Instant registrationClosesAt;
    private Instant startsAt;
    private Instant endsAt;
    @Enumerated(EnumType.STRING)
    private ContestStatus status;
    private Long createdBy;
    private Instant createdAt;
    /** Players see the contest from then on; null for a draft, also a cancelled one that nobody saw. */
    private Instant publishedAt;

    /** The contest of a season (§5.1), made by the lobby: RUNNING from the start, by the whole season. */
    public static Contest season(String seasonKey, String name, String prizes, Instant startsAt, Instant endsAt, Instant now) {
        Contest c = new Contest();
        c.type = ContestType.SEASON;
        c.seasonKey = seasonKey;
        c.name = name;
        c.rules = "{}";
        c.prizes = prizes;
        c.statPolicy = StatPolicy.NORMAL;
        c.minGuildLevel = 1;
        c.startsAt = startsAt;
        c.endsAt = endsAt;
        c.status = ContestStatus.RUNNING;
        c.createdAt = now;
        c.publishedAt = now;
        return c;
    }

    /** An admin changes the name or the prizes; null keeps it. */
    public void changed(String newName, String newPrizes) {
        if (newName != null) {
            name = newName;
        }
        if (newPrizes != null) {
            prizes = newPrizes;
        }
    }

    public void closing() {
        status = ContestStatus.CLOSING;
    }

    public void finished() {
        status = ContestStatus.FINISHED;
    }

    public boolean isPublished() {
        return publishedAt != null;
    }

    public void cancelled() {
        status = ContestStatus.CANCELLED;
    }
}
