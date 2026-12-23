package io.tanio.lobby.guild.domain;

import io.tanio.common.data.AssignedIdEntity;
import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** After leaving or being kicked, a player can't join another guild for 24 h (guild.md §1). */
@Entity
@Table(name = "guild_cooldown")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildCooldown extends AssignedIdEntity<Long> {

    @Id
    private Long accountId;
    private Instant untilAt;

    public static GuildCooldown of(long accountId, Instant until) {
        GuildCooldown c = new GuildCooldown();
        c.accountId = accountId;
        c.untilAt = until;
        return c;
    }

    public void extend(Instant until) {
        if (until.isAfter(untilAt)) {
            untilAt = until;
        }
    }

    @Override
    public Long getId() {
        return accountId;
    }
}
