package io.tanio.lobby.guild.domain;

import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * The match numbers of a guild (guild.md §2): matches with a qualified member, wins, the kills and the active seconds of those
 * members; the Elo rating of the rated Guild Wars (step 4g, D175). Written only by its repository.
 */
@Entity
@Table(name = "guild_stats")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildStats {

    @Id
    private Long guildId;
    private long matches;
    private long wins;
    private long kills;
    private long playSeconds;
    /** As stored; GuildRatings.effective gives the rating of a later season. */
    private int rating;
    /** The season of the last rated war; 0: none yet, which counts as season 1 (D182). */
    private int ratingSeason;
    /** Rated Guild Wars played (D175). */
    private int rankedWars;
}
