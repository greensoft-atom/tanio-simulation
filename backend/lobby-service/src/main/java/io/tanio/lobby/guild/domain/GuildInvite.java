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
 * The leader or a vice invites a player (guild.md §1). Open 7 days; decline and cancel close it, joining a guild deletes it, the
 * purge deletes old ones a day after they closed. {@code createdAt} is the time of the newest notice to the player.
 */
@Entity
@Table(name = "guild_invite")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildInvite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long guildId;
    private long accountId;
    private long invitedBy;
    private Instant createdAt;
    private Instant expiresAt;

    public static GuildInvite of(long guildId, long accountId, long invitedBy, Instant now, Instant expiresAt) {
        GuildInvite i = new GuildInvite();
        i.guildId = guildId;
        i.accountId = accountId;
        i.invitedBy = invitedBy;
        i.createdAt = now;
        i.expiresAt = expiresAt;
        return i;
    }

    public boolean isOpen(Instant now) {
        return now.isBefore(expiresAt);
    }

    /**
     * Invited again: the same row with a new time.
     *
     * @return true if the player hears about it again: not within {@code quiet} of the last notice
     */
    public boolean renew(long by, Instant now, Instant newExpiresAt, Duration quiet) {
        invitedBy = by;
        expiresAt = newExpiresAt;
        if (createdAt.isAfter(now.minus(quiet))) {
            return false;
        }
        createdAt = now;
        return true;
    }

    /** Declined or cancelled: no longer open. */
    public void close(Instant now) {
        if (expiresAt.isAfter(now)) {
            expiresAt = now;
        }
    }
}
