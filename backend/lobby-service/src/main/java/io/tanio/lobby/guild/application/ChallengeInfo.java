package io.tanio.lobby.guild.application;

import io.tanio.game.data.RuleSet;
import io.tanio.lobby.guild.domain.GuildChallenge;
import io.tanio.lobby.guild.domain.GuildChallengeStatus;
import io.tanio.lobby.guild.domain.StatPolicy;
import java.time.Instant;
import lombok.Value;

/**
 * A guild challenge (guild-battles.md §4, D183): who challenged whom, the size of the sides, the rules, the time if it has one,
 * and until when it may be answered (OPEN) or started (AGREED).
 */
@Value
public class ChallengeInfo {
    long challengeId;
    GuildBadge from;
    GuildBadge to;
    int playersPerSide;
    RuleSet ruleSet;
    StatPolicy statPolicy;
    /** Null: for now. */
    Instant startsAt;
    GuildChallengeStatus status;
    long createdBy;
    /** Only when ACCEPTED. */
    Long guildMatchId;
    Instant createdAt;
    Instant expiresAt;

    static ChallengeInfo of(GuildChallenge c, GuildBadge from, GuildBadge to) {
        return new ChallengeInfo(c.getId(), from, to, c.getPlayersPerSide(), c.getRuleSet(), c.getStatPolicy(), c.getStartsAt(),
                c.getStatus(), c.getCreatedBy(), c.getGuildMatchId(), c.getCreatedAt(), c.getExpiresAt());
    }
}
