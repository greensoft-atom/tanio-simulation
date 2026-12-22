package io.tanio.player.wallet.application;

import io.tanio.common.data.NightlyCheck;
import io.tanio.common.data.PurgeRules;
import io.tanio.player.wallet.domain.WalletRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Every balance must be the balance_after of its newest history row (docs/backend/database.md, section 11). Both are
 * written together, so a difference means a change by hand in the database or a mistake in the code.
 */
@Component
@RequiredArgsConstructor
class WalletCheck implements NightlyCheck {

    /** Short steps, so the check never holds the database for long. */
    private static final int PLAYERS_PER_STEP = 1_000;

    private final WalletRepository wallets;
    private final PurgeRules purge;
    private final Clock clock;

    @Override
    public String name() {
        return "wallets";
    }

    @Override
    public List<String> problems() {
        List<String> problems = new ArrayList<>();
        Instant since = reliableSince();
        long last = wallets.maxAccountId();
        for (long first = 1; first <= last; first += PLAYERS_PER_STEP) {
            wallets.wrongBalances(first, first + PLAYERS_PER_STEP - 1, since).forEach(w -> problems.add("player " + w.getAccountId()
                    + ", " + w.getCurrency() + ": the balance is " + w.getBalance() + ", the history (wallet_tx " + w.getTxId()
                    + ") says " + w.getBalanceAfter()));
        }
        return problems;
    }

    /**
     * The purge deletes the oldest history rows. A newest row that is younger than the shortest time they're kept is
     * surely the newest one. One day less, because the purge itself runs at night too.
     */
    private Instant reliableSince() {
        int days = purge.shortestDays("wallet_tx");
        return days == 0 ? Instant.EPOCH : clock.instant().minus(Duration.ofDays(days - 1L));
    }
}
