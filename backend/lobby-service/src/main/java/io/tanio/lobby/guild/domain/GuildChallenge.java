package io.tanio.lobby.guild.domain;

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

/** One guild challenges another (guild-battles.md §4, D175): a friendly match, open 10 minutes. */
@Entity
@Table(name = "guild_challenge")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildChallenge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long fromGuildId;
    private long toGuildId;
    private int playersPerSide;
    private String ruleSet;
    /** Null: now. Scheduled challenges come with the contests (Phase 5). */
    private Instant startsAt;
    @Enumerated(EnumType.STRING)
    private GuildChallengeStatus status;
    private long createdBy;
    private Long guildMatchId;
    private Instant createdAt;
    private Instant expiresAt;

    public static GuildChallenge open(long fromGuildId, long toGuildId, int playersPerSide, long createdBy, Instant now,
            Instant expiresAt) {
        GuildChallenge c = new GuildChallenge();
        c.fromGuildId = fromGuildId;
        c.toGuildId = toGuildId;
        c.playersPerSide = playersPerSide;
        c.ruleSet = GuildMatch.RULES_KILLS;
        c.status = GuildChallengeStatus.OPEN;
        c.createdBy = createdBy;
        c.createdAt = now;
        c.expiresAt = expiresAt;
        return c;
    }

    public boolean isOpen(Instant now) {
        return status == GuildChallengeStatus.OPEN && now.isBefore(expiresAt);
    }

    public void accepted(long guildMatchId) {
        this.status = GuildChallengeStatus.ACCEPTED;
        this.guildMatchId = guildMatchId;
    }

    /** The room couldn't open: the challenge may be accepted again while it is open. */
    public void reopened() {
        this.status = GuildChallengeStatus.OPEN;
        this.guildMatchId = null;
    }

    public void ended(GuildChallengeStatus status) {
        this.status = status;
    }
}
