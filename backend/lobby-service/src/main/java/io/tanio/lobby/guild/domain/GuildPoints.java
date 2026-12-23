package io.tanio.lobby.guild.domain;

import java.io.Serializable;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.IdClass;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** The guild points of one period (guild-battles.md §6, D182): a week (2026-W51) or a season (S3). Written by its repository. */
@Entity
@Table(name = "guild_points")
@IdClass(GuildPoints.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildPoints {

    @Id
    private Long guildId;
    @Id
    private String periodKey;
    private long points;
    /** Rated wars that didn't end by forfeit. */
    private int rankedWars;
    /** A season row: the rating after the guild's last rated war of the season; empty for a week. */
    private Integer rating;

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long guildId;
        private String periodKey;
    }
}
