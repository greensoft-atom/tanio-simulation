package io.tanio.lobby.guild.domain;

import java.time.Duration;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * A player asks to join (guild.md §1). Open 7 days; reject and cancel close it, joining a guild deletes it, the purge deletes old
 * ones a day after they closed. {@code createdAt} is the time of the newest notice to the leaders.
 */
@Entity
@Table(name = "guild_join_request")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildJoinRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long guildId;
    private long accountId;
    private Instant createdAt;
    private Instant expiresAt;

    public static GuildJoinRequest of(long guildId, long accountId, Instant now, Instant expiresAt) {
        GuildJoinRequest r = new GuildJoinRequest();
        r.guildId = guildId;
        r.accountId = accountId;
        r.createdAt = now;
        r.expiresAt = expiresAt;
        return r;
    }

    public boolean isOpen(Instant now) {
        return now.isBefore(expiresAt);
    }

    /**
     * Asked again after it ran out or was closed: the same row, so the unique key (guild, account) never sees two.
     *
     * @return true if the leaders hear about it again: not within {@code quiet} of the last notice (join and cancel in a loop)
     */
    public boolean renew(Instant now, Instant newExpiresAt, Duration quiet) {
        expiresAt = newExpiresAt;
        if (createdAt.isAfter(now.minus(quiet))) {
            return false;
        }
        createdAt = now;
        return true;
    }

    /** Rejected or cancelled: no longer open. */
    public void close(Instant now) {
        if (expiresAt.isAfter(now)) {
            expiresAt = now;
        }
    }
}
