package io.tanio.lobby.guild.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuildTreasuryTxRepository extends JpaRepository<GuildTreasuryTx, Long> {

    /** Newest first, with the index (guild_id, id). */
    List<GuildTreasuryTx> findByGuildIdAndIdLessThanOrderByIdDesc(long guildId, long beforeId, Pageable rows);

    boolean existsByGuildIdAndReasonAndRefId(long guildId, TreasuryReason reason, String refId);

    /**
     * For the nightly check: guilds whose balance isn't the balance_after of their newest ledger row. Only rows newer than "since"
     * count, as older ones may be purged; a guild made since then without any row must have 0. The inner query finds the newest row
     * with the index (guild_id, id) and stops there.
     */
    @Query(nativeQuery = true, value = "SELECT g.id AS guildId, g.treasury_blue AS balance, t.id AS txId, t.balance_after AS balanceAfter"
            + " FROM (SELECT id, treasury_blue, created_at, (SELECT x.id FROM guild_treasury_tx x WHERE x.guild_id = guild.id"
            + "   ORDER BY x.id DESC LIMIT 1) AS last_tx_id FROM guild) g"
            + " LEFT JOIN guild_treasury_tx t ON t.id = g.last_tx_id"
            + " WHERE (t.id IS NULL AND g.treasury_blue <> 0 AND g.created_at > :since)"
            + " OR (t.created_at > :since AND t.balance_after <> g.treasury_blue) ORDER BY g.id LIMIT 20")
    List<WrongBalance> wrongBalances(@Param("since") Instant since);

    /** A row of {@link #wrongBalances}; without a ledger row txId and balanceAfter are null. */
    interface WrongBalance {
        Long getGuildId();

        Long getBalance();

        Long getTxId();

        Long getBalanceAfter();
    }
}
