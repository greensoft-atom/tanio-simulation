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

/** One side of a guild match: its team in the room (1 Blue, 2 Red, ...), its guild, and what the match gave it. */
@Entity
@Table(name = "guild_match_side")
@IdClass(GuildMatchSide.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildMatchSide {

    @Id
    private Long guildMatchId;
    @Id
    private Integer team;
    private long guildId;
    /** Kills in a war; in a Guild Clash the side's points. */
    private int score;
    /** 1 the winner, 2 the loser; both 1 for a draw; 1–4 in a Guild Clash (shared places); null until the end. */
    private Integer place;
    /** At the start; for a rated war the rating when the result came. */
    private Integer ratingBefore;
    /** Only after a rated war. */
    private Integer ratingAfter;
    private long treasuryReward;

    public static GuildMatchSide of(long guildMatchId, int team, long guildId, int rating) {
        GuildMatchSide s = new GuildMatchSide();
        s.guildMatchId = guildMatchId;
        s.team = team;
        s.guildId = guildId;
        s.ratingBefore = rating;
        return s;
    }

    public void ended(int score, int place) {
        this.score = score;
        this.place = place;
    }

    /** The rating of the guild when the result came, and after it. */
    public void rated(int ratingBefore, int ratingAfter) {
        this.ratingBefore = ratingBefore;
        this.ratingAfter = ratingAfter;
    }

    public void paid(long blue) {
        this.treasuryReward = blue;
    }

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long guildMatchId;
        private Integer team;
    }
}
