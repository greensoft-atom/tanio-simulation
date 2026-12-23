package io.tanio.lobby.guild.domain;

import java.time.Instant;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * One change of a guild's treasury (guild.md §3): the ledger. The sum of a guild's rows is its balance, which the nightly check
 * compares. The unique key (guild, reason, reference) books a match, a payout or a correction once.
 */
@Entity
@Table(name = "guild_treasury_tx")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GuildTreasuryTx {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private long guildId;
    private long delta;
    private long balanceAfter;
    @Enumerated(EnumType.STRING)
    private TreasuryReason reason;
    private String refId;
    private Instant createdAt;

    public static GuildTreasuryTx of(Guild guild, long delta, TreasuryReason reason, String refId, Instant now) {
        GuildTreasuryTx tx = new GuildTreasuryTx();
        tx.guildId = guild.getId();
        tx.delta = delta;
        tx.balanceAfter = guild.getTreasuryBlue();
        tx.reason = reason;
        tx.refId = refId;
        tx.createdAt = now;
        return tx;
    }
}
