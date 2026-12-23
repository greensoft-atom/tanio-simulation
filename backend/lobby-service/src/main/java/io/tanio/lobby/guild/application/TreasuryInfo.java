package io.tanio.lobby.guild.application;

import io.tanio.common.web.PageResponse;
import io.tanio.lobby.guild.domain.GuildPayout;
import io.tanio.lobby.guild.domain.GuildTreasuryTx;
import io.tanio.lobby.guild.domain.TreasuryReason;
import java.time.Instant;
import lombok.Value;

/** The treasury of a guild with its ledger, newest first (GET /social/guild/treasury, guild.md §3): every member may see it. */
@Value
public class TreasuryInfo {

    long guildId;
    long blue;
    /** Income from matches on this game day, and the most that can come in a day. */
    long todayIncome;
    long dailyCap;
    PageResponse<Entry> history;

    @Value
    public static class Entry {
        long id;
        /** + income, − payout */
        long delta;
        long balanceAfter;
        TreasuryReason reason;
        /** MATCH: the match id; PAYOUT: the payout id; ADMIN: the audit id, only for admins */
        String refId;
        /** PAYOUT: who got it, and the phrase of the leader; else null */
        Long accountId;
        Integer phraseId;
        Instant createdAt;

        static Entry of(GuildTreasuryTx tx, GuildPayout payout, boolean admin) {
            String ref = tx.getReason() == TreasuryReason.ADMIN && !admin ? null : tx.getRefId();
            return new Entry(tx.getId(), tx.getDelta(), tx.getBalanceAfter(), tx.getReason(), ref,
                    payout == null ? null : payout.getAccountId(), payout == null ? null : payout.getPhraseId(), tx.getCreatedAt());
        }
    }
}
