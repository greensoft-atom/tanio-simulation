package io.tanio.lobby.guild.domain;

import io.tanio.game.data.RuleSet;
import java.time.Duration;
import java.time.Instant;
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
 * One guild challenges another (guild-battles.md §4, D175, D183): a friendly match. One for now is OPEN 10 minutes and started
 * with squad.accept. One at a time is OPEN until the other guild agrees (AGREED), at most 24 h and never past its time; it is
 * started from 5 minutes before its time to 10 minutes after it.
 */
@Entity
@Table(name = "guild_challenge")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildChallenge {

    /** A challenge at a time may be started this long before its time... */
    public static final Duration PLAY_BEFORE = Duration.ofMinutes(5);
    /** ...and until this long after it; then it is EXPIRED. */
    public static final Duration PLAY_AFTER = Duration.ofMinutes(10);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long fromGuildId;
    private long toGuildId;
    private int playersPerSide;
    @Enumerated(EnumType.STRING)
    private RuleSet ruleSet;
    @Enumerated(EnumType.STRING)
    private StatPolicy statPolicy;
    /** Null: now. */
    private Instant startsAt;
    @Enumerated(EnumType.STRING)
    private GuildChallengeStatus status;
    private long createdBy;
    private Long guildMatchId;
    private Instant createdAt;
    /** OPEN: the last moment to answer; AGREED: the last moment to start it. */
    private Instant expiresAt;
    /** When both guilds got notify GUILD_CHALLENGE_SOON; null before. */
    private Instant remindedAt;

    /** @param startsAt null for now */
    public static GuildChallenge open(long fromGuildId, long toGuildId, int playersPerSide, RuleSet ruleSet, StatPolicy statPolicy,
            Instant startsAt, long createdBy, Instant now, Instant expiresAt) {
        GuildChallenge c = new GuildChallenge();
        c.fromGuildId = fromGuildId;
        c.toGuildId = toGuildId;
        c.playersPerSide = playersPerSide;
        c.ruleSet = ruleSet;
        c.statPolicy = statPolicy;
        c.startsAt = startsAt;
        c.status = GuildChallengeStatus.OPEN;
        c.createdBy = createdBy;
        c.createdAt = now;
        c.expiresAt = expiresAt;
        return c;
    }

    public boolean isScheduled() {
        return startsAt != null;
    }

    /** OPEN and not run out: the other guild may answer it. */
    public boolean isOpen(Instant now) {
        return status == GuildChallengeStatus.OPEN && now.isBefore(expiresAt);
    }

    /** OPEN or AGREED and not run out: it counts for the limits and is in the lists. */
    public boolean isPending(Instant now) {
        return (status == GuildChallengeStatus.OPEN || status == GuildChallengeStatus.AGREED) && now.isBefore(expiresAt);
    }

    /** May be started with squad.accept now: one for now while OPEN, one at a time while AGREED and in its window. */
    public boolean isPlayable(Instant now) {
        if (!isScheduled()) {
            return isOpen(now);
        }
        return status == GuildChallengeStatus.AGREED && !now.isBefore(startsAt.minus(PLAY_BEFORE)) && now.isBefore(expiresAt);
    }

    /** AGREED and before its time: either guild may still call it off. */
    public boolean isAgreedAndAhead(Instant now) {
        return status == GuildChallengeStatus.AGREED && now.isBefore(startsAt);
    }

    /** The other guild agrees to the time: it may be started until 10 minutes after it. */
    public void agreed() {
        this.status = GuildChallengeStatus.AGREED;
        this.expiresAt = startsAt.plus(PLAY_AFTER);
    }

    public void reminded(Instant now) {
        this.remindedAt = now;
    }

    public void accepted(long guildMatchId) {
        this.status = GuildChallengeStatus.ACCEPTED;
        this.guildMatchId = guildMatchId;
    }

    /** The room couldn't open: the challenge may be started again while it may be played (OPEN, or AGREED at a time). */
    public void reopened() {
        this.status = isScheduled() ? GuildChallengeStatus.AGREED : GuildChallengeStatus.OPEN;
        this.guildMatchId = null;
    }

    public void ended(GuildChallengeStatus status) {
        this.status = status;
    }
}
