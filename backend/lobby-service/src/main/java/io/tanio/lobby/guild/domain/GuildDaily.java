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

/** The treasury income of a guild on one game day (guild.md §3): at most guild.treasury-daily-cap. Written only by its repository. */
@Entity
@Table(name = "guild_daily")
@IdClass(GuildDaily.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildDaily {

    @Id
    private Long guildId;
    @Id
    private LocalDate gameDay;
    private long teamIncomeBlue;
    private int paidMatches;

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long guildId;
        private LocalDate gameDay;
    }
}
