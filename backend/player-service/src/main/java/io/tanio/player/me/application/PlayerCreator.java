package io.tanio.player.me.application;

import io.tanio.common.data.Transactions;
import io.tanio.player.liveops.application.LoginCalendarService;
import io.tanio.player.profile.application.ProfileService;
import io.tanio.player.shop.application.LoadoutService;
import io.tanio.player.wallet.application.WalletService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/**
 * Creates the player at the event AccountRegistered or at the first request, whichever comes first (D73).
 * All rows of a new player are one transaction.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class PlayerCreator {

    private static final int ATTEMPTS = 5;

    private final ProfileService profiles;
    private final WalletService wallets;
    private final LoadoutService loadouts;
    private final LoginCalendarService calendars;
    private final Transactions transactions;

    /**
     * Two first requests can arrive at the same moment, or the random name can be in use. In both cases the
     * database refuses the insert, and the next round looks again.
     */
    void createIfMissing(Long accountId) {
        DataIntegrityViolationException reason = null;
        for (int i = 0; i < ATTEMPTS; i++) {
            if (profiles.exists(accountId)) {
                return;
            }
            try {
                // A separate transaction, also inside the one of an event: after a refused insert it can't be used any more.
                transactions.runSeparately(() -> {
                    profiles.create(accountId);
                    wallets.open(accountId);
                    loadouts.createStandard(accountId);
                    calendars.start(accountId);
                });
                return;
            } catch (DataIntegrityViolationException e) {
                reason = e;
                log.info("Player {} wasn't created, trying again: {}", accountId, e.getMostSpecificCause().getMessage());
            }
        }
        throw new IllegalStateException("Could not create player " + accountId, reason);
    }
}
