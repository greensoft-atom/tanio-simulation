package io.tanio.lobby.guild.domain;

import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Blue gems that the leader paid from the treasury to one member (guild.md §3). Its id is the reference on both sides. */
@Entity
@Table(name = "guild_payout")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildPayout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long guildId;
    private long accountId;
    private long amount;
    private long byAccountId;
    /** A predefined phrase instead of a free text (D22); null without one. */
    private Integer phraseId;
    private Instant createdAt;

    public static GuildPayout of(long guildId, long accountId, long amount, long byAccountId, Integer phraseId, Instant now) {
        GuildPayout p = new GuildPayout();
        p.guildId = guildId;
        p.accountId = accountId;
        p.amount = amount;
        p.byAccountId = byAccountId;
        p.phraseId = phraseId;
        p.createdAt = now;
        return p;
    }
}
