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

/** A starter of a guild match; {@code played}: it had a final life in the result (it came), with its kills and active seconds. */
@Entity
@Table(name = "guild_match_player")
@IdClass(GuildMatchPlayer.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildMatchPlayer {

    @Id
    private Long guildMatchId;
    @Id
    private Long accountId;
    private int team;
    private boolean played;
    private int kills;
    /** Active seconds in the match. */
    private long seconds;

    public static GuildMatchPlayer of(long guildMatchId, long accountId, int team) {
        GuildMatchPlayer p = new GuildMatchPlayer();
        p.guildMatchId = guildMatchId;
        p.accountId = accountId;
        p.team = team;
        return p;
    }

    public void played(int kills, long seconds) {
        this.played = true;
        this.kills = kills;
        this.seconds = seconds;
    }

    @Getter
    @EqualsAndHashCode
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Key implements Serializable {
        private static final long serialVersionUID = 1L;
        private Long guildMatchId;
        private Long accountId;
    }
}
