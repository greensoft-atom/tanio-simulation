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

    /** A points event (§5.2) that an admin makes: a draft until it is published. */
    public static Contest points(String name, String rules, String prizes, int minGuildLevel, Instant startsAt, Instant endsAt,
            long createdBy, Instant now) {
        Contest c = new Contest();
        c.type = ContestType.POINTS;
        c.name = name;
        c.rules = rules;
        c.prizes = prizes;
        c.statPolicy = StatPolicy.NORMAL;
        c.minGuildLevel = minGuildLevel;
        c.startsAt = startsAt;
        c.endsAt = endsAt;
        c.status = ContestStatus.DRAFT;
        c.createdBy = createdBy;
        c.createdAt = now;
        return c;
    }

    /** A tournament (§5.3) that an admin makes: a draft until it is published; endsAt is planned by the size. */
    public static Contest tournament(String name, String rules, String prizes, StatPolicy statPolicy, int minGuildLevel, int maxGuilds,
            Instant registrationOpensAt, Instant registrationClosesAt, Instant startsAt, Instant endsAt, long createdBy, Instant now) {
        Contest c = new Contest();
        c.type = ContestType.TOURNAMENT;
        c.name = name;
        c.rules = rules;
        c.prizes = prizes;
        c.statPolicy = statPolicy;
        c.minGuildLevel = minGuildLevel;
        c.maxGuilds = maxGuilds;
        c.registrationOpensAt = registrationOpensAt;
        c.registrationClosesAt = registrationClosesAt;
        c.startsAt = startsAt;
        c.endsAt = endsAt;
        c.status = ContestStatus.DRAFT;
        c.createdBy = createdBy;
        c.createdAt = now;
        return c;
    }

    /** A draft tournament gets a new size, registration or stat policy; null keeps it. */
    public void changedTournament(StatPolicy newStatPolicy, Integer newMaxGuilds, Instant newOpensAt, Instant newClosesAt) {
        if (newStatPolicy != null) {
            statPolicy = newStatPolicy;
        }
        if (newMaxGuilds != null) {
            maxGuilds = newMaxGuilds;
        }
        if (newOpensAt != null) {
            registrationOpensAt = newOpensAt;
        }
        if (newClosesAt != null) {
            registrationClosesAt = newClosesAt;
        }
    }

    /** A tournament: guilds register from registrationOpensAt on; players see it. */
    public void registrationOpened(Instant now) {
        status = ContestStatus.REGISTRATION;
        publishedAt = now;
    }

    /** A tournament: the bracket is made; endsAt is planned by its size. */
    public void seated(Instant plannedEnd) {
        status = ContestStatus.RUNNING;
        endsAt = plannedEnd;
    }

    /** A draft gets new rules, a new level or a new window; null keeps it. */
    public void changedDraft(String newRules, Integer newMinGuildLevel, Instant newStartsAt, Instant newEndsAt) {
        if (newRules != null) {
            rules = newRules;
        }
        if (newMinGuildLevel != null) {
            minGuildLevel = newMinGuildLevel;
        }
        if (newStartsAt != null) {
            startsAt = newStartsAt;
        }
        if (newEndsAt != null) {
            endsAt = newEndsAt;
        }
    }

    /** A points event: it counts inside its window, from this start on (not before the publish); players see it. */
    public void published(Instant now, Instant countsFrom) {
        status = ContestStatus.RUNNING;
        publishedAt = now;
        startsAt = countsFrom;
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
