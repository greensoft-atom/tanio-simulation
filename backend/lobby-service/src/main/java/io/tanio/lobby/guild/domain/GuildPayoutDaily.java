package io.tanio.lobby.guild.domain;

import java.io.Serializable;
import java.time.LocalDate;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Blue gems that an account got from guild payouts on one game day, from all guilds (guild.md §3). Written only by its repository. */
@Entity
@Table(name = "guild_payout_daily")
@IdClass(GuildPayoutDaily.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildPayoutDaily {

    @Id
    private Long accountId;
    @Id
    private LocalDate gameDay;
    private long blue;

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long accountId;
        private LocalDate gameDay;
    }
}
