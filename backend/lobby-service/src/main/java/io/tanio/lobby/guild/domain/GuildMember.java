package io.tanio.lobby.guild.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** A player in a guild. The primary key is the account: one guild per player (guild.md §1). */
@Entity
@Table(name = "guild_member")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildMember extends AssignedIdEntity<Long> {

    @Id
    private Long accountId;
    private long guildId;
    @Enumerated(EnumType.STRING)
    private GuildRole role;
    /** Who served longest gets the lead after a deleted or inactive leader. */
    private Instant joinedAt;

    public static GuildMember of(long accountId, long guildId, GuildRole role, Instant at) {
        GuildMember m = new GuildMember();
        m.accountId = accountId;
        m.guildId = guildId;
        m.role = role;
        m.joinedAt = at;
        return m;
    }

    public void setRole(GuildRole role) {
        this.role = role;
    }

    @Override
    public Long getId() {
        return accountId;
    }
}
