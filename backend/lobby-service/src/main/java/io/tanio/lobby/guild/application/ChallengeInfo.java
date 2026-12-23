package io.tanio.lobby.guild.application;

import io.tanio.lobby.guild.domain.GuildChallenge;
import io.tanio.lobby.guild.domain.GuildChallengeStatus;
import java.time.Instant;
import lombok.Value;

/** A guild challenge (guild-battles.md §4): who challenged whom, the size of the sides, and until when it may be accepted. */
@Value
public class ChallengeInfo {
    long challengeId;
    GuildBadge from;
    GuildBadge to;
    int playersPerSide;
    GuildChallengeStatus status;
    long createdBy;
    /** Only when ACCEPTED. */
    Long guildMatchId;
    Instant createdAt;
    Instant expiresAt;

    static ChallengeInfo of(GuildChallenge c, GuildBadge from, GuildBadge to) {
        return new ChallengeInfo(c.getId(), from, to, c.getPlayersPerSide(), c.getStatus(), c.getCreatedBy(), c.getGuildMatchId(),
                c.getCreatedAt(), c.getExpiresAt());
    }
}
