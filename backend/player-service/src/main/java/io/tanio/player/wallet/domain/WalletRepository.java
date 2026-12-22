package io.tanio.player.wallet.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WalletRepository extends JpaRepository<Wallet, Wallet.Key> {

    List<Wallet> findByAccountId(Long accountId);

    @Query("select coalesce(max(w.accountId), 0) from Wallet w")
    long maxAccountId();

    /**
     * Wallets of these players whose balance isn't the balance_after of their newest history row. Only rows that are newer
     * than "since" count: older ones may be deleted, so the newest remaining row may not be the newest one.
     * The inner query finds the newest row with the index (account_id, id) and stops there.
     */
    @Query(nativeQuery = true, value = "SELECT w.account_id AS accountId, w.currency AS currency, w.balance AS balance,"
            + " t.id AS txId, t.balance_after AS balanceAfter"
            + " FROM (SELECT account_id, currency, balance, (SELECT x.id FROM wallet_tx x WHERE x.account_id = wallet.account_id"
            + "   AND x.currency = wallet.currency ORDER BY x.id DESC LIMIT 1) AS last_tx_id"
            + "   FROM wallet WHERE account_id BETWEEN :first AND :last) w"
            + " JOIN wallet_tx t ON t.id = w.last_tx_id"
            + " WHERE t.created_at > :since AND t.balance_after <> w.balance")
    List<WrongBalance> wrongBalances(@Param("first") long first, @Param("last") long last, @Param("since") Instant since);

    /** A row of {@link #wrongBalances}. */
    interface WrongBalance {
        Long getAccountId();

        String getCurrency();

        Long getBalance();

        Long getTxId();

        Long getBalanceAfter();
    }
}
